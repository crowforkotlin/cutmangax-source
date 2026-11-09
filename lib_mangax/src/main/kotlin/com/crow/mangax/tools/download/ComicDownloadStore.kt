package com.crow.mangax.tools.download

import android.content.Context
import java.io.File

/**
 * Fixed-name chapter download helpers living on external app storage.
 *
 * The path uses `externalCacheDir` so the files stay inside the app's sandbox,
 * disappear only when the app data is cleared, and need no permission on any of
 * the supported API levels.
 *
 * Each chapter owns one directory that holds `pages.json` (the chapter metadata
 * and the page URLs) plus the persisted images, so an offline reader can rebuild
 * the page list from disk alone.
 */
object ComicDownloadStore {

    private const val ROOT = "comic_download"
    private const val MANIFEST = "pages.json"
    private const val INFO = "comic.json"
    private val FILE_NAME_PATTERN = Regex("\"file\":\"([^\"]+)\"")
    private val BOOK_NAME_PATTERN = Regex("\"book_name\":\"([^\"]*)\"")
    private val PATH_WORD_PATTERN = Regex("\"path_word\":\"([^\"]*)\"")
    private val COVER_PATTERN = Regex("\"cover\":\"([^\"]*)\"")
    private val CHAPTER_NAME_PATTERN = Regex("\"chapter_name\":\"([^\"]*)\"")

    /** Directory for one chapter: `<externalCacheDir>/comic_download/<book>/<chapter>/`. */
    fun chapterDir(context: Context, bookUuid: String, chapterUuid: String): File {
        val base = context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache")
        return File(File(File(base, ROOT), sanitise(bookUuid)), sanitise(chapterUuid))
    }

    fun manifestFile(context: Context, bookUuid: String, chapterUuid: String): File =
        File(chapterDir(context, bookUuid, chapterUuid), MANIFEST)

    /** 作品级目录：`<externalCacheDir>/comic_download/<book>/`。 */
    fun bookDir(context: Context, bookUuid: String): File {
        val base = context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache")
        return File(File(base, ROOT), sanitise(bookUuid))
    }

    /**
     * 详情页信息的落盘位置。
     *
     * 详情页的字段（作者、状态、简介、最新话等）只来自网络接口。离线进入详情页时要能
     * 展示这些内容，下载时必须存一份，否则离线只能显示空值。
     */
    fun infoFile(context: Context, bookUuid: String): File = File(bookDir(context, bookUuid), INFO)

    /**
     * 按 pathword 反查作品目录名。
     *
     * 目录名是 bookUuid，而详情页只知道 pathword；从任一章节的 manifest 里读出 path_word 比对。
     * 旧缓存没有 path_word 字段，查不到时返回 null。
     */
    fun bookUuidByPathWord(context: Context, pathWord: String): String? {
        if (pathWord.isBlank()) return null
        return listBooks(context).firstOrNull { book ->
            val chapter = listChapters(context, book).firstOrNull() ?: return@firstOrNull false
            val text = runCatching {
                manifestFile(context, book, chapter).readText(Charsets.UTF_8)
            }.getOrNull() ?: return@firstOrNull false
            PATH_WORD_PATTERN.find(text)?.groupValues?.get(1) == pathWord
        }
    }

    /** 读取下载时存下的详情 JSON；没有则返回 null。 */
    fun readInfo(context: Context, bookUuid: String): String? {
        val file = infoFile(context, bookUuid)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /**
     * 作品封面 URL，取自下载时存下的详情。
     *
     * 与章节首图不同：那是正文里的一页，内容随机；这里的封面是作品条目本身的配图，
     * 与首页、书架展示的是同一张。没有详情缓存时返回 null。
     */
    fun readCover(context: Context, bookUuid: String): String? {
        val json = readInfo(context, bookUuid) ?: return null
        return COVER_PATTERN.find(json)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }

    /** 写入详情 JSON；失败静默，不影响图片下载结果。 */
    fun writeInfo(context: Context, bookUuid: String, json: String) {
        runCatching {
            val dir = bookDir(context, bookUuid)
            if (!dir.isDirectory && !dir.mkdirs()) return
            infoFile(context, bookUuid).writeText(json, Charsets.UTF_8)
        }
    }

    /** True when the chapter has a manifest and at least one stored page. */
    fun isDownloaded(context: Context, bookUuid: String, chapterUuid: String): Boolean {
        val dir = chapterDir(context, bookUuid, chapterUuid)
        if (!dir.isDirectory) return false
        val manifest = File(dir, MANIFEST)
        if (!manifest.isFile || manifest.length() == 0L) return false
        return (dir.listFiles()?.count { it.isFile && it.name != MANIFEST } ?: 0) > 0
    }

    /** Number of chapters of one book that are complete on disk. */
    fun downloadedCount(context: Context, bookUuid: String): Int {
        val bookDir = File(
            (context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache")),
            "$ROOT/${sanitise(bookUuid)}"
        )
        return bookDir.listFiles()?.count { chapter ->
            chapter.isDirectory &&
                File(chapter, MANIFEST).let { it.isFile && it.length() > 0 } &&
                (chapter.listFiles()?.count { it.isFile && it.name != MANIFEST } ?: 0) > 0
        } ?: 0
    }

    /** Removes one chapter, and the book folder once it is empty. */
    fun delete(context: Context, bookUuid: String, chapterUuid: String) {
        val dir = chapterDir(context, bookUuid, chapterUuid)
        dir.deleteRecursively()
        val parent = dir.parentFile
        if (parent != null && (parent.listFiles()?.isEmpty() != false)) parent.delete()
    }

    /**
     * Reads the stored page paths of a downloaded chapter, in page order.
     *
     * The manifest written by [ComicDownloader] records the file name of every page,
     * so this only has to resolve them against the chapter directory. Returns an
     * empty list when the chapter is not complete: a partially written chapter must
     * fall back to the network rather than show half a chapter.
     */
    fun localPagePaths(context: Context, bookUuid: String, chapterUuid: String): List<String> {
        if (!isDownloaded(context, bookUuid, chapterUuid)) return emptyList()
        val dir = chapterDir(context, bookUuid, chapterUuid)
        val manifest = File(dir, MANIFEST)
        val text = runCatching { manifest.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        val names = FILE_NAME_PATTERN.findAll(text).map { it.groupValues[1] }.toList()
        if (names.isEmpty()) return emptyList()
        val paths = names.map { File(dir, it) }
        if (paths.any { !it.isFile || it.length() == 0L }) return emptyList()
        return paths.map { it.absolutePath }
    }

    /**
     * Reads the chapter name recorded in the manifest, so an offline reader can show
     * the same title the online path would.
     */
    fun localChapterName(context: Context, bookUuid: String, chapterUuid: String): String? {
        val manifest = manifestFile(context, bookUuid, chapterUuid)
        if (!manifest.isFile) return null
        val text = runCatching { manifest.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return CHAPTER_NAME_PATTERN.find(text)?.groupValues?.get(1)
    }

    /** Every downloaded chapter of one book, newest name first. */
    fun downloadedChapters(context: Context, bookUuid: String): List<String> {
        val base = context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache")
        val bookDir = File(File(base, ROOT), sanitise(bookUuid))
        return bookDir.listFiles()
            ?.filter { it.isDirectory && isDownloaded(context, bookUuid, it.name) }
            ?.map { it.name }
            ?: emptyList()
    }

    /** Books that have at least one complete chapter on disk. */
    fun listBooks(context: Context): List<String> {
        val base = context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache")
        val root = File(base, ROOT)
        return root.listFiles()
            ?.filter { it.isDirectory && downloadedCount(context, it.name) > 0 }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    /** Chapters of one book that are complete on disk. */
    fun listChapters(context: Context, bookUuid: String): List<String> =
        downloadedChapters(context, bookUuid).sorted()

    /** Book title stored in any of the book's manifests. */
    fun readBookName(context: Context, bookUuid: String): String? {
        val chapter = listChapters(context, bookUuid).firstOrNull() ?: return null
        val text = runCatching {
            manifestFile(context, bookUuid, chapter).readText(Charsets.UTF_8)
        }.getOrNull() ?: return null
        return BOOK_NAME_PATTERN.find(text)?.groupValues?.get(1)
    }

    /**
     * 作品 pathword。
     *
     * 下载页要能点进详情页，而详情页按 pathword 定位；早先的 manifest 里只有 bookUuid，
     * 老缓存读不到时返回 null，调用方据此决定是否禁用跳转。
     */
    fun readPathWord(context: Context, bookUuid: String): String? {
        val chapter = listChapters(context, bookUuid).firstOrNull() ?: return null
        val text = runCatching {
            manifestFile(context, bookUuid, chapter).readText(Charsets.UTF_8)
        }.getOrNull() ?: return null
        return PATH_WORD_PATTERN.find(text)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }

    /** Chapter title read from its manifest. */
    fun readChapterName(context: Context, bookUuid: String, chapterUuid: String): String? =
        localChapterName(context, bookUuid, chapterUuid)

    /** Number of stored pages of one chapter. */
    fun pageCount(context: Context, bookUuid: String, chapterUuid: String): Int {
        val dir = chapterDir(context, bookUuid, chapterUuid)
        return dir.listFiles()?.count { it.isFile && it.name != MANIFEST } ?: 0
    }

    /** Keeps only characters that are safe on every supported file system. */
    private fun sanitise(raw: String): String {
        if (raw.isEmpty()) return "unknown"
        return raw.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
    }
}
