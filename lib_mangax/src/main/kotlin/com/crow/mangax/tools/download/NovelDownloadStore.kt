package com.crow.mangax.tools.download

import android.content.Context
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 轻小说整卷正文的离线缓存。
 *
 * 一个卷对应服务端的一个正文文件（`volume.txt_addr`），客户端再把整个文件按
 * 每章的 `start_lines` / `end_lines` 切片渲染，所以缓存粒度就是"卷"而不是"章"。
 *
 * 目录为持久下载目录下的 `novel_download/<pathword>/<volumeId>/`，内含：
 * - `volume.txt`：原始正文，保持服务端换行，切片逻辑与在线路径完全一致；
 * - `volume.json`：卷信息（卷名、章节名与行区间），离线时不依赖网络重建章节列表。
 *
 * 下载根目录由 [DownloadStorage] 选择，与漫画下载保持一致。
 */
object NovelDownloadStore {
    private const val ROOT = "novel_download"
    private const val TEXT = "volume.txt"
    private const val META = "volume.json"
    private const val INFO = "info.json"

    /** 删除整本或末卷后，仅剩这些作品级元数据文件时一并清理空目录 */
    private val BOOK_META_FILES = setOf("book.json", "book.json.tmp", INFO, "$INFO.tmp")
    private const val TRANSACTION = "volume.transaction"

    /** 用户主动下载才会写这个标记：在线阅读顺手落盘的正文不算「已下载」 */
    private const val READ_ONLY = "reading-cache.marker"
    private const val DOWNLOADED = "downloaded.marker"
    private const val OLD_PAIR = "old-pair-v1"
    private const val NEW_PAIR = "new-pair-v1"

    private fun root(context: Context): File = DownloadStorage.root(context, ROOT)

    /** 在书架候选中筛出已主动下载整卷的轻小说（原始 pathword）；空候选不访问磁盘，整批只切换一次 IO。 */
    suspend fun downloadedBookKeys(
        context: Context,
        candidates: Set<String>,
    ): Set<String> =
        DownloadStoreScan.downloadedBookKeys(
            candidates = candidates,
            resolveRoot = { root(context) },
        ) { canonicalRoot, raw ->
            hasDownloadedVolume(canonicalRoot, raw)
        }

    internal suspend fun downloadedBookKeys(
        root: File,
        candidates: Set<String>,
    ): Set<String> =
        DownloadStoreScan.downloadedBookKeys(
            candidates = candidates,
            resolveRoot = { root },
        ) { canonicalRoot, raw ->
            hasDownloadedVolume(canonicalRoot, raw)
        }

    private suspend fun hasDownloadedVolume(
        root: File,
        raw: String,
    ): Boolean {
        val bookDir = DownloadStoreScan.verifiedChild(root, raw, ::sanitise) ?: return false
        if (!bookDir.isDirectory) return false
        return DownloadStoreScan.anyDownloadedEntry(bookDir.listFiles()) { volume ->
            isDownloadedVolumeReadOnly(bookDir, volume)
        }
    }

    private suspend fun isDownloadedVolumeReadOnly(
        bookDir: File,
        volume: File,
    ): Boolean {
        if (!volume.isDirectory) return false
        val canonicalVolume = DownloadStoreScan.canonicalOrNull(volume) ?: return false
        if (canonicalVolume != bookDir.resolve(volume.name)) return false
        // 未完成事务与旧版备份需恢复流程处理，只读筛选不猜测完整性。
        if (File(canonicalVolume, TRANSACTION).exists()) return false
        if (listOf(TEXT, META).any { File(canonicalVolume, "$it.bak").exists() }) return false
        if (!isRegularChild(canonicalVolume, DOWNLOADED)) return false
        val files = listOf(File(canonicalVolume, TEXT), File(canonicalVolume, META))
        val filesValid =
            DownloadStoreScan.allValidEntries(files) { file ->
                DownloadStoreScan.canonicalOrNull(file) == canonicalVolume.resolve(file.name)
            }
        if (!filesValid) {
            return false
        }
        // 复用既有双文件完整性规则，只看非空普通文件。
        return hasPair(canonicalVolume)
    }

    private fun isRegularChild(
        dir: File,
        name: String,
    ): Boolean {
        val file = File(dir, name)
        val canonical = DownloadStoreScan.canonicalOrNull(file) ?: return false
        return canonical == dir.resolve(name) && file.isFile
    }

    /** 作品信息独立于卷正文，补全旧下载时不需要重写正文。 */
    @Synchronized
    fun writeBookInfo(
        context: Context,
        pathword: String,
        name: String,
        cover: String?,
    ): Boolean =
        runCatching {
            if (name.isBlank()) return false
            val dir = File(root(context), sanitise(pathword))
            if (!dir.isDirectory && !dir.mkdirs()) return false
            val target = File(dir, "book.json")
            val previous = readBookInfo(dir)
            val info =
                kotlinx.serialization.json.buildJsonObject {
                    put("name", kotlinx.serialization.json.JsonPrimitive(name))
                    put("cover", kotlinx.serialization.json.JsonPrimitive(cover?.takeIf { it.isNotBlank() } ?: previous?.second.orEmpty()))
                }
            val temp = File(dir, "book.json.tmp")
            try {
                writeSynced(temp, info.toString())
                replace(temp, target)
            } finally {
                temp.delete()
            }
            true
        }.getOrDefault(false)

    private fun readBookInfo(
        dir: File,
        strict: Boolean = false,
    ): Pair<String?, String?>? {
        val file = File(dir, "book.json")
        val text = if (strict) readSummaryText(file) else runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        if (text == null) return null
        return runCatching {
            val info = mJson.parseToJsonElement(text).jsonObject
            info["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } to
                info["cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /** 读取作品级基础信息（书名、封面 URL），供离线详情与下载管理兜底展示。 */
    @Synchronized
    fun readBookInfo(
        context: Context,
        pathword: String,
    ): Pair<String?, String?>? = readBookInfo(File(root(context), sanitise(pathword)))

    /** 持久化整页作品详情 JSON，供断网或离线入口直接还原作者/简介/标签/封面。 */
    @Synchronized
    fun writeInfo(
        context: Context,
        pathword: String,
        infoJson: String,
    ): Boolean =
        runCatching {
            if (infoJson.isBlank()) return false
            val dir = File(root(context), sanitise(pathword))
            if (!dir.isDirectory && !dir.mkdirs()) return false
            val target = File(dir, INFO)
            val temp = File(dir, "$INFO.tmp")
            try {
                writeSynced(temp, infoJson)
                replace(temp, target)
            } finally {
                temp.delete()
            }
            true
        }.getOrDefault(false)

    /** 读取已缓存的作品详情 JSON；未缓存或读取失败时返回 null。 */
    @Synchronized
    fun readInfo(
        context: Context,
        pathword: String,
    ): String? {
        val file = File(File(root(context), sanitise(pathword)), INFO)
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** 只在点击缺少链接的旧历史时查找。只读作品详情，不遍历卷正文。 */
    fun findPathWordByUuid(
        context: Context,
        uuid: String,
    ): String? {
        if (uuid.isBlank()) return null
        for (dir in root(context).listFiles().orEmpty()) {
            if (!dir.isDirectory) continue
            val file = File(dir, INFO)
            if (!file.isFile) continue
            val book =
                runCatching {
                    mJson.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject["book"]?.jsonObject
                }.getOrNull() ?: continue
            val id = (book["uuid"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            if (id != uuid) continue
            val path = (book["path_word"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            if (!path.isNullOrBlank() && sanitise(path) == dir.name) return path
        }
        return null
    }

    /** 一个卷的缓存目录。 */
    fun volumeDir(
        context: Context,
        pathword: String,
        volumeId: String,
    ): File = File(File(root(context), sanitise(pathword)), sanitise(volumeId))

    fun textFile(
        context: Context,
        pathword: String,
        volumeId: String,
    ): File = File(volumeDir(context, pathword, volumeId), TEXT)

    fun metaFile(
        context: Context,
        pathword: String,
        volumeId: String,
    ): File = File(volumeDir(context, pathword, volumeId), META)

    /** 该卷是否已有可离线阅读的正文。 */
    @Synchronized
    fun isDownloaded(
        context: Context,
        pathword: String,
        volumeId: String,
    ): Boolean = isDownloadedDir(volumeDir(context, pathword, volumeId))

    // 只认「用户主动下载」：阅读器在线阅读也会落盘正文，那种不该显示成已下载
    private fun isDownloadedDir(dir: File): Boolean = recover(dir) && hasPair(dir) && File(dir, DOWNLOADED).isFile

    /** 磁盘上是否有可离线阅读的正文（含在线阅读顺手落盘的那份）。 */
    @Synchronized
    fun hasCachedText(
        context: Context,
        pathword: String,
        volumeId: String,
    ): Boolean = hasCachedTextDir(volumeDir(context, pathword, volumeId))

    private fun hasCachedTextDir(dir: File): Boolean = recover(dir) && hasPair(dir)

    /** 读取已缓存的正文；未缓存时返回 null。 */
    @Synchronized
    fun readText(
        context: Context,
        pathword: String,
        volumeId: String,
    ): String? {
        if (!hasCachedText(context, pathword, volumeId)) return null
        val file = textFile(context, pathword, volumeId)
        return runCatching { file.readText() }.getOrNull()?.also {
            val marker = File(file.parentFile, READ_ONLY)
            if (marker.isFile) marker.setLastModified(System.currentTimeMillis())
        }
    }

    /** 读取已缓存的卷信息（章节名与行区间），供下载页展示与离线重建章节列表。 */
    @Synchronized
    fun readMeta(
        context: Context,
        pathword: String,
        volumeId: String,
    ): String? = readVolumeMeta(volumeDir(context, pathword, volumeId))

    private fun readVolumeMeta(dir: File): String? {
        if (!hasCachedTextDir(dir)) return null
        val file = File(dir, META)
        return runCatching { file.readText() }.getOrNull()
    }

    /** 标记发布后才替换正式文件；进程中断后由下一次访问回滚未提交卷。 */
    @Synchronized
    fun save(
        context: Context,
        pathword: String,
        volumeId: String,
        text: String,
        meta: String,
        /** true = 用户主动下载（写下载标记）；false = 在线阅读顺手落盘 */
        markDownloaded: Boolean = false,
    ): Boolean {
        if (text.isEmpty() || meta.isEmpty()) return false
        val dir = volumeDir(context, pathword, volumeId)
        if (!recover(dir)) return false
        val marker = File(dir, TRANSACTION)
        try {
            if (!dir.isDirectory && !dir.mkdirs()) return false
            val hadPair = hasPair(dir)
            writeSynced(File(dir, "$TEXT.tmp"), text)
            writeSynced(File(dir, "$META.tmp"), meta)
            if (hadPair) {
                copySynced(File(dir, TEXT), File(dir, "$TEXT.rollback"))
                copySynced(File(dir, META), File(dir, "$META.rollback"))
            }
            // 完整事务标记落盘后才能替换正式文件。
            val markerTmp = File(dir, "$TRANSACTION.tmp")
            writeSynced(markerTmp, if (hadPair) OLD_PAIR else NEW_PAIR)
            replace(markerTmp, marker)
            replace(File(dir, "$TEXT.tmp"), File(dir, TEXT))
            replace(File(dir, "$META.tmp"), File(dir, META))
            // 移除事务标记后，后续清理失败也不应撤销这次写入。
            remove(marker)
        } catch (_: Exception) {
            recover(dir)
            return false
        }
        recover(dir)
        val temporary = File(dir, READ_ONLY)
        val downloaded = File(dir, DOWNLOADED)
        if (markDownloaded) {
            // 即使标记写入失败，也不能再把这份主动下载当成临时缓存。
            if (temporary.exists() && !temporary.delete()) return false
            return runCatching { downloaded.writeText("1", Charsets.UTF_8) }.isSuccess
        }
        if (!downloaded.exists()) runCatching { temporary.writeText("1", Charsets.UTF_8) }
        return true
    }

    fun pruneReadCache(context: Context) {
        val root = root(context)
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        for (book in root.listFiles().orEmpty()) {
            if (!book.isDirectory || book.canonicalFile.parentFile != root.canonicalFile) continue
            for (volume in book.listFiles().orEmpty()) {
                if (!DownloadNetwork.autoClean.value) return
                if (volume.isDirectory && volume.canonicalFile.parentFile == book.canonicalFile) pruneExpired(volume, cutoff)
            }
        }
    }

    @Synchronized
    internal fun pruneExpired(
        dir: File,
        cutoff: Long,
    ): Boolean {
        val marker = File(dir, READ_ONLY)
        if (!marker.isFile || marker.lastModified() !in 1L until cutoff || File(dir, DOWNLOADED).exists()) return false
        val files = dir.listFiles() ?: return false
        if (!hasPair(dir) || files.any { !it.isFile || it.name !in setOf(TEXT, META, READ_ONLY) }) return false
        return files.all { it.delete() } && dir.delete()
    }

    private fun hasPair(dir: File): Boolean = listOf(TEXT, META).all { File(dir, it).let { file -> file.isFile && file.length() > 0 } }

    /** Recovery keeps its source files until both replacements and marker removal finish. */
    private fun recover(dir: File): Boolean =
        runCatching {
            val marker = File(dir, TRANSACTION)
            if (marker.exists()) {
                when (marker.readText(Charsets.UTF_8)) {
                    OLD_PAIR -> {
                        for (name in listOf(TEXT, META)) {
                            val backup = File(dir, "$name.rollback")
                            if (!backup.isFile || backup.length() == 0L) return false
                        }
                        for (name in listOf(TEXT, META)) {
                            val restored = File(dir, "$name.restore")
                            copySynced(File(dir, "$name.rollback"), restored)
                            replace(restored, File(dir, name))
                        }
                    }
                    NEW_PAIR -> {
                        // 没有旧版本可回滚时，需要一起丢弃未提交的正文和目录。
                        remove(File(dir, TEXT))
                        remove(File(dir, META))
                    }
                    else -> return false // 保留未知事务数据以便后续恢复。
                }
                remove(marker)
            }
            recoverLegacyBackups(dir)
            for (name in listOf(TEXT, META)) {
                remove(File(dir, "$name.tmp"))
                remove(File(dir, "$name.rollback"))
                remove(File(dir, "$name.restore"))
            }
            remove(File(dir, "$TRANSACTION.tmp"))
            true
        }.getOrDefault(false)

    /** Previous releases wrote .bak before replacing either final file. */
    private fun recoverLegacyBackups(dir: File) {
        val names = listOf(TEXT, META)
        if (names.none { File(dir, "$it.bak").exists() }) return
        // 旧流程在两份备份齐全后才会修改正文，可用未改动的正式文件补齐缺失的备份。
        for (name in names) {
            val backup = File(dir, "$name.bak")
            val source = if (backup.exists()) backup else File(dir, name)
            if (!source.isFile || source.length() == 0L) throw IOException("Incomplete legacy backup")
            copySynced(source, File(dir, "$name.rollback"))
        }
        val markerTmp = File(dir, "$TRANSACTION.tmp")
        writeSynced(markerTmp, OLD_PAIR)
        replace(markerTmp, File(dir, TRANSACTION))
        for (name in names) {
            val restored = File(dir, "$name.restore")
            copySynced(File(dir, "$name.rollback"), restored)
            replace(restored, File(dir, name))
        }
        // 先移除旧备份再移除事务标记，确保重试仍使用同一对文件。
        for (name in names) remove(File(dir, "$name.bak"))
        remove(File(dir, TRANSACTION))
    }

    private fun writeSynced(
        file: File,
        text: String,
    ) {
        FileOutputStream(file).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    private fun copySynced(
        source: File,
        target: File,
    ) {
        source.inputStream().use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
    }

    private fun replace(
        source: File,
        target: File,
    ) {
        if (!source.renameTo(target)) throw IOException("Rename failed: ${source.name}")
    }

    private fun remove(file: File) {
        if (file.exists() && !file.delete()) throw IOException("Delete failed: ${file.name}")
    }

    /** 删除一个卷的缓存，并清理书名目录变空的情况。 */
    @Synchronized
    fun delete(
        context: Context,
        pathword: String,
        volumeId: String,
    ): Boolean = deleteVolume(root(context), pathword, volumeId)

    internal fun deleteVolume(
        root: File,
        pathword: String,
        volumeId: String,
    ): Boolean {
        // 只信任存储根的规范路径，先校验书目录再逐层校验卷，避免把书链接当成可信根。
        val rootCanonical = DownloadStoreScan.canonicalOrNull(root) ?: return false
        val bookDir = DownloadStoreScan.verifiedChild(rootCanonical, pathword, ::sanitise) ?: return false
        if (!bookDir.isDirectory) return false
        val volumeDir = DownloadStoreScan.verifiedChild(bookDir, volumeId, ::sanitise) ?: return false
        val deleted = deleteTree(volumeDir)
        if (deleted && bookDir.listFiles()?.all { !it.isDirectory && it.name in BOOK_META_FILES } == true) {
            deleteChild(rootCanonical, pathword)
        }
        return deleted
    }

    /** 删除整本轻小说的本地缓存（含所有卷正文、book.json 与 info.json）。 */
    @Synchronized
    fun deleteBook(
        context: Context,
        pathword: String,
    ): Boolean = deleteBook(root(context), pathword)

    internal fun deleteBook(
        root: File,
        pathword: String,
    ): Boolean = deleteChild(root, pathword)

    /**
     * 列出单本轻小说已缓存卷的 `volume.json` 原文，供详情页/下载页离线重建卷目录。
     *
     * @param includeReadCache true 包含在线阅读顺手落盘的卷，让断网重进详情页也能续读；
     *                         false 仅返回用户主动下载并打标的卷。
     */
    @Synchronized
    fun listBookVolumeMetas(
        context: Context,
        pathword: String,
        includeReadCache: Boolean = true,
    ): List<String> {
        val bookDir = File(root(context), sanitise(pathword))
        val dirs = bookDir.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val volumeId = dir.name
            val available =
                if (includeReadCache) {
                    hasCachedText(context, pathword, volumeId)
                } else {
                    isDownloaded(context, pathword, volumeId)
                }
            if (!available) return@mapNotNull null
            readMeta(context, pathword, volumeId)
        }
    }

    /** 按作品聚合的已下载轻小说摘要，供下载管理页一本书一张卡片展示。 */
    data class BookSummary(
        val mPathword: String,
        val mBookName: String?,
        val mCover: String?,
        val mVolumeCount: Int,
        val mTotalBytes: Long,
    )

    /** 汇总所有已主动下载的轻小说（按作品聚合，不含仅在线阅读落盘的临时缓存）。 */
    @Synchronized
    fun listBookSummaries(
        context: Context,
        strictSummary: Boolean = false,
    ): List<BookSummary> = listBookSummaries(root(context), strictSummary)

    internal fun listBookSummaries(
        root: File,
        strictSummary: Boolean = false,
    ): List<BookSummary> =
        DownloadStoreScan.listBookSummaries(root, strictSummary, sortByName = false) { bookDir, strict ->
            bookSummary(bookDir, strict)
        }

    private fun bookSummary(
        bookDir: File,
        strictSummary: Boolean,
    ): BookSummary? {
        if (!bookDir.isDirectory) return null
        val entries =
            bookDir.listFiles() ?: if (strictSummary) {
                throw IOException("无法读取下载目录")
            } else {
                return null
            }
        val volumes = downloadedVolumes(bookDir, entries, strictSummary)
        if (volumes.isEmpty()) return null
        val firstWithName = volumes.firstOrNull { !it.mBookName.isNullOrBlank() }
        val firstWithCover = volumes.firstOrNull { !it.mCover.isNullOrBlank() }
        return BookSummary(
            mPathword = bookDir.name,
            mBookName = firstWithName?.mBookName,
            mCover = firstWithCover?.mCover,
            mVolumeCount = volumes.size,
            mTotalBytes = volumes.sumOf { it.mBytes },
        )
    }

    /**
     * 读取单本已下载轻小说摘要。
     *
     * 只检查该作品目录下的卷，不枚举根目录；仅阅读缓存没有下载标记，不会计入，
     * 整本只有阅读缓存时返回 null，由调用方移除无效条目。
     */
    @Synchronized
    fun readBookSummary(
        context: Context,
        pathword: String,
    ): BookSummary? = readBookSummary(root(context), pathword)

    internal fun readBookSummary(
        root: File,
        pathword: String,
    ): BookSummary? {
        if (!DownloadStoreScan.isSafeKey(pathword)) return null
        val bookDir = File(root, sanitise(pathword))
        if (bookDir.canonicalFile != root.canonicalFile.resolve(bookDir.name)) return null
        if (!bookDir.isDirectory) return null
        return bookSummary(bookDir, true)
    }

    /** 该书已缓存的卷数量，用于详情页显示下载状态。 */
    @Synchronized
    fun downloadedVolumes(
        context: Context,
        pathword: String,
    ): Int =
        File(root(context), sanitise(pathword)).listFiles()?.count { dir ->
            dir.isDirectory && isDownloaded(context, pathword, dir.name)
        } ?: 0

    /** 返回单本轻小说已缓存卷的 ID 集合，供详情页高亮「已缓存」章节标签。 */
    @Synchronized
    fun cachedVolumeIds(
        context: Context,
        pathword: String,
        includeReadCache: Boolean = true,
    ): Set<String> {
        val bookDir = File(root(context), sanitise(pathword))
        val dirs = bookDir.listFiles()?.filter { it.isDirectory } ?: return emptySet()
        return dirs
            .mapNotNull { dir ->
                val volumeId = dir.name
                val available =
                    if (includeReadCache) {
                        hasCachedText(context, pathword, volumeId)
                    } else {
                        isDownloaded(context, pathword, volumeId)
                    }
                if (available) volumeId else null
            }.toSet()
    }

    /**
     * 列出已缓存的小说，供下载管理页展示。
     *
     * 一个卷一条：卷是缓存的最小单位，卷内章节共用同一份正文。
     * 卷名与章节数从 `volume.json` 读，读不出来时退化成 id，不让整行消失。
     */
    @Synchronized
    fun listVolumes(context: Context): List<DownloadedVolume> {
        val bookDirs = root(context).listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return bookDirs.flatMap { bookDir -> downloadedVolumes(bookDir) }
    }

    private fun downloadedVolumes(
        bookDir: File,
        entries: Array<File>? = bookDir.listFiles(),
        strictSummary: Boolean = false,
    ): List<DownloadedVolume> {
        val bookInfo = readBookInfo(bookDir, strictSummary)
        // 作品目录规范路径解析失败时跳过该作品，避免损坏目录中断整页扫描。
        val canonicalBook = runCatching { bookDir.canonicalFile }.getOrNull() ?: return emptyList()
        return entries
            .orEmpty()
            .filter { dir ->
                // 单个卷目录解析异常时只跳过该卷，保持原有路径边界校验不放宽且不影响其它目录。
                dir.isDirectory &&
                    runCatching { dir.canonicalFile == canonicalBook.resolve(dir.name) }.getOrDefault(false)
            }.mapNotNull { volumeDir ->
                val volumeId = volumeDir.name
                if (!isDownloadedDir(volumeDir)) return@mapNotNull null
                val meta =
                    if (strictSummary) {
                        readSummaryText(File(volumeDir, META))
                    } else {
                        readVolumeMeta(volumeDir)
                    }
                DownloadedVolume(
                    mPathword = bookDir.name,
                    mVolumeId = volumeId,
                    mVolumeName = meta?.volumeName().orEmpty().ifBlank { volumeId },
                    mChapterCount = meta?.chapterCount() ?: 0,
                    mBytes = DownloadStorage.directoryBytes(volumeDir),
                    mBookName = bookInfo?.first,
                    mCover = bookInfo?.second,
                )
            }
    }

    /** 下载页需要的最小信息集。 */
    data class DownloadedVolume(
        val mPathword: String,
        val mVolumeId: String,
        val mVolumeName: String,
        val mChapterCount: Int,
        val mBytes: Long,
        val mBookName: String? = null,
        val mCover: String? = null,
    )

    private val mJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun String.volumeName(): String? =
        runCatching {
            mJson
                .parseToJsonElement(this)
                .jsonObject["name"]
                ?.jsonPrimitive
                ?.contentOrNull
        }.getOrNull()

    private fun String.chapterCount(): Int? =
        runCatching {
            mJson
                .parseToJsonElement(this)
                .jsonObject["contents"]
                ?.jsonArray
                ?.size
        }.getOrNull()

    internal fun deleteChild(
        parent: File,
        raw: String,
    ): Boolean {
        // 父目录可能是带 ./ 或 sub/../ 的存储根别名，只信任其规范路径。
        val parentCanonical = DownloadStoreScan.canonicalOrNull(parent) ?: return false
        val dir = DownloadStoreScan.verifiedChild(parentCanonical, raw, ::sanitise) ?: return false
        return deleteTree(dir)
    }

    private fun deleteTree(dir: File): Boolean {
        if (!dir.exists()) return deleteEntry(dir)
        if (!dir.isDirectory) return deleteEntry(dir)
        val children = dir.listFiles() ?: return false
        for (child in children) {
            val canonical = runCatching { child.canonicalFile }.getOrNull()
            // 不跟随嵌套链接：规范路径偏离父目录的子项只删除链接本身，避免误删其它卷或书。
            if (canonical != null && canonical == dir.resolve(child.name) && canonical.isDirectory) {
                if (!deleteTree(canonical)) return false
            } else if (!deleteEntry(child)) {
                return false
            }
        }
        return deleteEntry(dir)
    }

    private fun deleteEntry(file: File): Boolean = file.delete() || !file.exists()

    private fun sanitise(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").takeUnless { it.isBlank() || it == "." || it == ".." } ?: "_invalid_"
}
