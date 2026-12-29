package com.crow.mangax.tools.download

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

/**
 * 下载残留只读预览扫描器。
 *
 * 固定只检查 downloads 下的漫画书/章与小说书/卷两层，不遍历无关目录，也不调用会迁移目录的存储入口；
 * 扫描只读取目录项与文件元数据，不打开图片内容，任何删除或清理都留给用户后续操作。
 */
object DownloadResidualScanner {
    private const val DOWNLOADS = "downloads"
    private const val COMIC_ROOT = "comic_download"
    private const val NOVEL_ROOT = "novel_download"
    private const val PAGES_PART = "pages.json.part"
    private const val STALE_MS = 24L * 60L * 60L * 1000L

    // 页码临时文件只接受四位以上数字与 1~5 位短扩展名，避免把备份或恢复副本算进来。
    private val pagePart = Regex("""^[0-9]{4,}\.[A-Za-z0-9]{1,5}\.part$""", RegexOption.IGNORE_CASE)
    private val pageImage = Regex("""^[0-9]+\.(?:jpg|jpeg|png|webp|gif|bmp)$""", RegexOption.IGNORE_CASE)
    private val novelBookTemps = setOf("book.json.tmp", "info.json.tmp")
    private val novelVolumeTemps = setOf("volume.txt.tmp", "volume.json.tmp")
    private val volumeTransactions = setOf("volume.transaction", "volume.transaction.tmp")

    data class Report(
        val tempCount: Int = 0,
        val tempBytes: Long = 0L,
        val extraImageCount: Int = 0,
        val extraImageBytes: Long = 0L,
    )

    /** 从应用私有 filesDir 直接定位 downloads，不触发任何目录迁移。 */
    suspend fun scan(context: Context): Report = scan(context.filesDir, System.currentTimeMillis())

    internal suspend fun scan(
        filesDir: File,
        now: Long = System.currentTimeMillis(),
    ): Report {
        val canonicalBase = filesDir.canonicalFile
        val downloads = File(filesDir, DOWNLOADS)
        return scanRoots(downloads, canonicalBase.resolve(DOWNLOADS), now)
    }

    private suspend fun scanRoots(
        downloads: File,
        expectedDownloads: File,
        now: Long,
    ): Report {
        currentCoroutineContext().ensureActive()
        if (!isSafeDirectory(downloads, expectedDownloads)) return Report()
        val stats = Stats()
        scanComic(File(downloads, COMIC_ROOT), expectedDownloads.resolve(COMIC_ROOT), now, stats)
        scanNovel(File(downloads, NOVEL_ROOT), expectedDownloads.resolve(NOVEL_ROOT), now, stats)
        return stats.toReport()
    }

    private suspend fun scanComic(
        root: File,
        expectedRoot: File,
        now: Long,
        stats: Stats,
    ) {
        if (!isSafeDirectory(root, expectedRoot)) return
        for (book in listDirectory(root)) {
            currentCoroutineContext().ensureActive()
            if (!isSafeChildDirectory(book, expectedRoot)) continue
            val expectedBook = expectedRoot.resolve(book.name)
            for (chapter in listDirectory(book)) {
                currentCoroutineContext().ensureActive()
                if (!isSafeChildDirectory(chapter, expectedBook)) continue
                val expectedChapter = expectedBook.resolve(chapter.name)
                scanComicChapter(chapter, expectedChapter, now, stats)
            }
        }
    }

    private suspend fun scanComicChapter(
        chapter: File,
        expectedChapter: File,
        now: Long,
        stats: Stats,
    ) {
        // 清单缺失、损坏或为符号链接时返回 null，此时不把任何图片视为额外残留。
        val referenced = ComicDownloadStore.manifestPageNames(chapter)
        for (entry in listDirectory(chapter)) {
            currentCoroutineContext().ensureActive()
            val name = entry.name
            // 先按文件名与清单引用集合排除非候选，正常页无需查询类型、符号链接和修改时间。
            val temp = name.equals(PAGES_PART, ignoreCase = true) || pagePart.matches(name)
            val extra = !temp && referenced != null && name !in referenced && pageImage.matches(name)
            if (!temp && !extra) continue
            if (!isSafeChildFile(entry, expectedChapter) || !isStale(entry, now)) continue
            if (temp) stats.addTemp(entry) else stats.addExtraImage(entry)
        }
    }

    private suspend fun scanNovel(
        root: File,
        expectedRoot: File,
        now: Long,
        stats: Stats,
    ) {
        if (!isSafeDirectory(root, expectedRoot)) return
        for (book in listDirectory(root)) {
            currentCoroutineContext().ensureActive()
            if (!isSafeChildDirectory(book, expectedRoot)) continue
            val expectedBook = expectedRoot.resolve(book.name)
            for (entry in listDirectory(book)) {
                currentCoroutineContext().ensureActive()
                // 先按临时文件名称过滤，普通文件与备份无需查询类型、符号链接和修改时间。
                if (entry.name in novelBookTemps) {
                    if (isSafeChildFile(entry, expectedBook) && isStale(entry, now)) stats.addTemp(entry)
                    // 同名项若实际为目录，仍按卷目录继续检查，保持原有判定范围。
                    if (!entry.isDirectory) continue
                }
                if (!isSafeChildDirectory(entry, expectedBook)) continue
                val expectedVolume = expectedBook.resolve(entry.name)
                val volumeEntries = listDirectory(entry)
                // 事务或事务临时文件存在时整卷跳过，避免把正在恢复的卷当作可预览残留。
                if (volumeEntries.any { it.name in volumeTransactions }) continue
                for (file in volumeEntries) {
                    currentCoroutineContext().ensureActive()
                    // 先按临时文件名称过滤，非临时文件无需查询类型、符号链接和修改时间。
                    if (file.name !in novelVolumeTemps) continue
                    if (isSafeChildFile(file, expectedVolume) && isStale(file, now)) stats.addTemp(file)
                }
            }
        }
    }

    /** 缺失根返回 false；符号链接返回 false；存在但不是目录则视为 IO 异常向上抛出。 */
    private fun isSafeDirectory(
        dir: File,
        expected: File,
    ): Boolean {
        if (!dir.exists()) return false
        if (dir.canonicalFile != expected) return false
        if (!dir.isDirectory) throw IOException("无法读取目录: ${dir.path}")
        return true
    }

    private fun isSafeChildDirectory(
        entry: File,
        expectedParent: File,
    ): Boolean {
        if (!entry.isDirectory) return false
        return entry.canonicalFile == expectedParent.resolve(entry.name)
    }

    private fun isSafeChildFile(
        entry: File,
        expectedParent: File,
    ): Boolean {
        if (!entry.isFile) return false
        return entry.canonicalFile == expectedParent.resolve(entry.name)
    }

    private fun listDirectory(dir: File): Array<File> = dir.listFiles() ?: throw IOException("无法读取目录: ${dir.path}")

    private fun isStale(
        file: File,
        now: Long,
    ): Boolean {
        val modified = file.lastModified()
        if (modified <= 0L || modified > now) return false
        return now - modified > STALE_MS
    }

    private class Stats {
        private var tempCount = 0
        private var tempBytes = 0L
        private var extraImageCount = 0
        private var extraImageBytes = 0L

        fun addTemp(file: File) {
            tempCount++
            tempBytes += file.length()
        }

        fun addExtraImage(file: File) {
            extraImageCount++
            extraImageBytes += file.length()
        }

        fun toReport(): Report = Report(tempCount, tempBytes, extraImageCount, extraImageBytes)
    }
}
