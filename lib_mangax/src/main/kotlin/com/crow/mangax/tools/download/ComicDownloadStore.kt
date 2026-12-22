package com.crow.mangax.tools.download

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Chapter downloads in app-private persistent storage, without storage permissions.
 * Existing external/internal cache downloads are imported by [DownloadStorage].
 * Clearing application cache leaves these files intact; uninstalling or clearing
 * application data still removes them.
 *
 * Each chapter owns one directory that holds `pages.json` (the chapter metadata
 * and the page URLs) plus the persisted images, so an offline reader can rebuild
 * the page list from disk alone.
 */
object ComicDownloadStore {
    private const val ROOT = "comic_download"
    private const val MANIFEST = "pages.json"
    private const val INFO = "comic.json"

    private fun readJson(file: File): JsonObject? =
        runCatching {
            Json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
        }.getOrNull()

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** A chapter is usable only when every manifest page is present and nonempty. */
    private fun completePages(dir: File): List<File> =
        runCatching {
            val manifest = readJson(File(dir, MANIFEST)) ?: return emptyList()
            val pages = manifest["pages"]?.jsonArray ?: return emptyList()
            if (pages.isEmpty()) return emptyList()
            if (manifest["total"]?.jsonPrimitive?.intOrNull != pages.size) return emptyList()
            val names =
                pages.map { page ->
                    val name = page.jsonObject.string("file") ?: return emptyList()
                    // Manifest entries must be final files directly inside the chapter directory.
                    if (name.isBlank() || name == "." || name == ".." || name == MANIFEST ||
                        '/' in name || '\\' in name || name.endsWith(".part", ignoreCase = true)
                    ) {
                        return emptyList()
                    }
                    name
                }
            if (names.distinct().size != names.size) return emptyList()
            val files = names.map { File(dir, it) }
            if (files.any { !it.isFile || it.length() == 0L }) return emptyList()
            files
        }.getOrDefault(emptyList())

    private fun root(context: Context): File = DownloadStorage.root(context, ROOT)

    /** Directory: `<filesDir>/downloads/comic_download/<book>/<chapter>/`. */
    fun chapterDir(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): File = File(bookDir(context, bookUuid), sanitise(chapterUuid))

    fun manifestFile(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): File = File(chapterDir(context, bookUuid, chapterUuid), MANIFEST)

    /** 作品级目录：`<filesDir>/downloads/comic_download/<book>/`。 */
    fun bookDir(
        context: Context,
        bookUuid: String,
    ): File = File(root(context), sanitise(bookUuid))

    /**
     * 详情页信息的落盘位置。
     *
     * 详情页的字段（作者、状态、简介、最新话等）只来自网络接口。离线进入详情页时要能
     * 展示这些内容，下载时必须存一份，否则离线只能显示空值。
     */
    fun infoFile(
        context: Context,
        bookUuid: String,
    ): File = File(bookDir(context, bookUuid), INFO)

    /**
     * 按 pathword 反查作品目录名。
     *
     * 目录名是 bookUuid，而详情页只知道 pathword；从任一章节的 manifest 里读出 path_word 比对。
     * 旧缓存没有 path_word 字段，查不到时返回 null。
     */
    fun bookUuidByPathWord(
        context: Context,
        pathWord: String,
    ): String? {
        if (pathWord.isBlank()) return null
        return listBooks(context).firstOrNull { book ->
            val chapter = listChapters(context, book).firstOrNull() ?: return@firstOrNull false
            readJson(manifestFile(context, book, chapter))?.string("path_word") == pathWord
        }
    }

    /** 读取下载时存下的详情 JSON；没有则返回 null。 */
    fun readInfo(
        context: Context,
        bookUuid: String,
    ): String? {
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
    fun readCover(
        context: Context,
        bookUuid: String,
    ): String? {
        val info = readJson(infoFile(context, bookUuid)) ?: return null
        val comic = info["comic"] as? JsonObject
        return (comic?.string("cover") ?: info.string("cover"))?.takeIf { it.isNotBlank() }
    }

    /** 写入详情 JSON；失败静默，不影响图片下载结果。 */
    fun writeInfo(
        context: Context,
        bookUuid: String,
        json: String,
    ) {
        runCatching {
            val dir = bookDir(context, bookUuid)
            if (!dir.isDirectory && !dir.mkdirs()) return
            infoFile(context, bookUuid).writeText(json, Charsets.UTF_8)
        }
    }

    /** True when all pages declared by the manifest are stored. */
    fun isDownloaded(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): Boolean = completePages(chapterDir(context, bookUuid, chapterUuid)).isNotEmpty()

    /** Number of chapters of one book that are complete on disk. */
    fun downloadedCount(
        context: Context,
        bookUuid: String,
    ): Int {
        val bookDir = bookDir(context, bookUuid)
        return bookDir.listFiles()?.count { chapter ->
            chapter.isDirectory && completePages(chapter).isNotEmpty()
        } ?: 0
    }

    /** Removes all chapters (including partial downloads) and the cached book info. */
    fun deleteBook(
        context: Context,
        bookUuid: String,
    ): Boolean = bookDir(context, bookUuid).deleteRecursively()

    /** Removes one chapter, and the book folder once it is empty. */
    fun delete(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ) {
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
    fun localPagePaths(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): List<String> = completePages(chapterDir(context, bookUuid, chapterUuid)).map { it.absolutePath }

    /**
     * Reads the chapter name recorded in the manifest, so an offline reader can show
     * the same title the online path would.
     */
    fun localChapterName(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): String? = readJson(manifestFile(context, bookUuid, chapterUuid))?.string("chapter_name")

    /** 读取作品下全部已完成章节目录名。 */
    fun downloadedChapters(
        context: Context,
        bookUuid: String,
    ): List<String> {
        val bookDir = bookDir(context, bookUuid)
        return bookDir
            .listFiles()
            ?.filter { it.isDirectory && completePages(it).isNotEmpty() }
            ?.map { it.name }
            ?: emptyList()
    }

    data class LocalChapter(
        val id: String,
        val name: String,
        val group: String,
        val index: Int?,
        val size: Int,
        val previous: String,
        val next: String,
    )

    // 详情和画布共享同一份顺序。老清单只有标题，沿用按话数排序的规则。
    fun localCatalog(
        context: Context,
        bookUuid: String,
        offlineOnly: Boolean,
    ): List<LocalChapter> {
        val entries =
            bookDir(context, bookUuid).listFiles().orEmpty().mapNotNull { dir ->
                if (!dir.isDirectory) return@mapNotNull null
                val count = completePages(dir).size
                if (count == 0) return@mapNotNull null
                val manifest = readJson(File(dir, MANIFEST)) ?: return@mapNotNull null
                LocalChapter(
                    dir.name,
                    manifest.string("chapter_name").orEmpty().ifBlank { dir.name },
                    manifest.string("group").orEmpty().ifBlank { "default" },
                    (manifest["chapter_index"] as? JsonPrimitive)?.intOrNull,
                    count,
                    manifest.string("previous").orEmpty(),
                    manifest.string("next").orEmpty(),
                )
            }
        return linkChapters(entries, offlineOnly)
    }

    internal fun linkChapters(
        entries: List<LocalChapter>,
        offlineOnly: Boolean,
    ): List<LocalChapter> {
        val number = Regex("[0-9]+(?:[.][0-9]+)?")
        return entries.groupBy { it.group }.toSortedMap().values.flatMap { group ->
            val useIndex = group.all { it.index != null } && group.distinctBy { it.index }.size == group.size
            val ordered =
                group.sortedWith(
                    compareBy<LocalChapter> {
                        if (useIndex) {
                            it.index?.toDouble() ?: 0.0
                        } else {
                            number.find(it.name)?.value?.toDoubleOrNull() ?: Double.MAX_VALUE
                        }
                    }.thenBy { it.name }.thenBy { it.id },
                )
            val ids = ordered.mapTo(hashSetOf()) { it.id }
            ordered.mapIndexed { position, chapter ->
                fun neighbor(
                    explicit: String,
                    offset: Int,
                ): String {
                    // 已知中间有缺章时停在边界，避免无提示跳过剧情。
                    if (explicit.isNotBlank()) {
                        return explicit
                            .takeIf {
                                it != chapter.id && (!offlineOnly || it in ids)
                            }.orEmpty()
                    }
                    return ordered.getOrNull(position + offset)?.id.orEmpty()
                }
                chapter.copy(previous = neighbor(chapter.previous, -1), next = neighbor(chapter.next, 1))
            }
        }
    }

    data class BookSummary(
        val bookUuid: String,
        val name: String?,
        val pathWord: String?,
        val cover: String?,
        val chapterCount: Int = 0,
        val totalBytes: Long = 0L,
    )

    /** 下载卡片只需要一份完整章节的元信息，不必反复扫描每章图片。 */
    fun listBookSummaries(context: Context): List<BookSummary> {
        return root(context)
            .listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .sortedBy { it.name }
            .mapNotNull { book ->
                val completeChapters =
                    book.listFiles().orEmpty().filter {
                        it.isDirectory && completePages(it).isNotEmpty()
                    }
                val firstChapter = completeChapters.firstOrNull() ?: return@mapNotNull null
                val manifest = readJson(File(firstChapter, MANIFEST)) ?: return@mapNotNull null
                BookSummary(
                    bookUuid = book.name,
                    name = manifest.string("book_name"),
                    pathWord = manifest.string("path_word"),
                    cover = readCover(context, book.name),
                    chapterCount = completeChapters.size,
                    totalBytes = DownloadStorage.directoryBytes(book),
                )
            }
    }

    /** Books that have at least one complete chapter on disk. */
    fun listBooks(context: Context): List<String> {
        val root = root(context)
        return root
            .listFiles()
            ?.filter { it.isDirectory && downloadedCount(context, it.name) > 0 }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    /** Chapters of one book that are complete on disk. */
    fun listChapters(
        context: Context,
        bookUuid: String,
    ): List<String> = downloadedChapters(context, bookUuid).sorted()

    /** Book title stored in any of the book's manifests. */
    fun readBookName(
        context: Context,
        bookUuid: String,
    ): String? {
        val chapter = listChapters(context, bookUuid).firstOrNull() ?: return null
        return readJson(manifestFile(context, bookUuid, chapter))?.string("book_name")
    }

    /**
     * 作品 pathword。
     *
     * 下载页要能点进详情页，进程重启恢复队列时也要按 pathword 拉取章节分页；
     * 优先从详情缓存读取，缺失时回退到章节清单，老缓存读不到时返回 null。
     */
    fun readPathWord(
        context: Context,
        bookUuid: String,
    ): String? {
        val info = readJson(infoFile(context, bookUuid))
        val fromInfo =
            ((info?.get("comic") as? JsonObject)?.string("path_word") ?: info?.string("path_word"))
                ?.takeIf { it.isNotBlank() }
        if (fromInfo != null) return fromInfo
        val completeChapter = listChapters(context, bookUuid).firstOrNull()
        if (completeChapter != null) {
            val fromComplete =
                readJson(manifestFile(context, bookUuid, completeChapter))
                    ?.string("path_word")
                    ?.takeIf { it.isNotBlank() }
            if (fromComplete != null) return fromComplete
        }
        val anyChapter =
            bookDir(context, bookUuid)
                .listFiles()
                ?.firstOrNull { it.isDirectory && File(it, MANIFEST).isFile }
                ?: return null
        return readJson(File(anyChapter, MANIFEST))?.string("path_word")?.takeIf { it.isNotBlank() }
    }

    /** Chapter title read from its manifest. */
    fun readChapterName(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): String? = localChapterName(context, bookUuid, chapterUuid)

    /** Number of manifest pages, or zero when the chapter is incomplete. */
    fun pageCount(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): Int = completePages(chapterDir(context, bookUuid, chapterUuid)).size

    /** Keeps only characters that are safe on every supported file system. */
    private fun sanitise(raw: String): String {
        if (raw.isEmpty()) return "unknown"
        return raw
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
    }
}
