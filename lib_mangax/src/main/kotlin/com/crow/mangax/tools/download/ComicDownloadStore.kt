package com.crow.mangax.tools.download

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter

/** 章节清单与图片存放在应用私有目录，清理系统缓存时仍可离线阅读。 */
object ComicDownloadStore {
    private const val ROOT = "comic_download"
    private const val MANIFEST = "pages.json"
    private const val INFO = "comic.json"

    private fun readJson(file: File): JsonObject? =
        runCatching {
            Json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
        }.getOrNull()

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** 缺页也保留在清单里供检查和补下载，判断整章可用时再逐页核对。 */
    private fun manifestPages(
        dir: File,
        manifest: JsonObject? = readJson(File(dir, MANIFEST)),
    ): List<File> =
        runCatching {
            val pages = manifest?.get("pages")?.jsonArray ?: return emptyList()
            if (pages.isEmpty()) return emptyList()
            if (manifest["total"]?.jsonPrimitive?.intOrNull != pages.size) return emptyList()
            val names =
                pages.map { page ->
                    val name = page.jsonObject.string("file") ?: return emptyList()
                    // 只允许章节目录下的最终文件，避免把临时文件当作完整页。
                    if (name.isBlank() || name == "." || name == ".." || name == MANIFEST ||
                        '/' in name || '\\' in name || name.endsWith(".part", ignoreCase = true)
                    ) {
                        return emptyList()
                    }
                    name
                }
            if (names.distinct().size != names.size) return emptyList()
            names.map { File(dir, it) }
        }.getOrDefault(emptyList())

    /** 返回有效清单引用的页文件名；缺失、损坏或符号链接清单返回 null，供只读预览判定额外图片。 */
    internal fun manifestPageNames(dir: File): Set<String>? {
        val manifest = File(dir, MANIFEST)
        val canonicalDir = DownloadStoreScan.canonicalOrNull(dir) ?: return null
        if (!manifest.isFile || manifest.length() == 0L) return null
        val canonicalManifest = DownloadStoreScan.canonicalOrNull(manifest) ?: return null
        if (canonicalManifest != canonicalDir.resolve(MANIFEST)) return null
        val pages = manifestPages(dir, readJson(manifest))
        return pages.takeIf { it.isNotEmpty() }?.mapTo(HashSet()) { it.name }
    }

    private fun completePages(
        dir: File,
        manifest: JsonObject? = readJson(File(dir, MANIFEST)),
    ): List<File> = manifestPages(dir, manifest).takeIf { files -> files.all { it.isFile && it.length() > 0L } }.orEmpty()

    data class DamagedPage(
        val file: File,
        val chapter: String,
        val page: Int,
    )

    data class Audit(
        val pages: Int,
        val damaged: Int,
        val invalidManifests: Int,
        val repairable: DamagedPage?,
    )

    /** 按需读取图片头，不在展示下载列表时解码整本漫画。 */
    suspend fun inspect(context: Context): Audit =
        inspect(root(context)) { file ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            options.outWidth > 0 && options.outHeight > 0
        }

    internal suspend fun inspect(
        root: File,
        readable: (File) -> Boolean,
    ): Audit {
        var count = 0
        var damaged = 0
        var invalid = 0
        var repairable: DamagedPage? = null
        // 应用目录可能有多个别名。只解析一次根路径，书、章节和图片仍须是该目录下的直接子项。
        val canonicalRoot = root.canonicalFile
        for (book in root.listFiles().orEmpty()) {
            if (!book.isDirectory || book.canonicalFile != canonicalRoot.resolve(book.name)) continue
            for (chapter in book.listFiles().orEmpty()) {
                currentCoroutineContext().ensureActive()
                val manifest = File(chapter, MANIFEST)
                if (!manifest.isFile) continue
                val expected = canonicalRoot.resolve(book.name).resolve(chapter.name)
                if (chapter.canonicalFile != expected || manifest.canonicalFile != expected.resolve(MANIFEST)) {
                    invalid++
                    continue
                }
                val info = readJson(manifest)
                val pages = manifestPages(chapter, info)
                if (pages.isEmpty()) invalid++
                // 复用已解析并校验过的清单快照，按页下标直接取对应地址，避免坏页多时重复读盘解析。
                for ((index, file) in pages.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    count++
                    val expectedFile = expected.resolve(file.name)
                    val canonical = DownloadStoreScan.canonicalOrNull(file)
                    val pathIntact = file.isFile && file.length() > 0 && canonical == expectedFile
                    if (pathIntact && readableOrFalse(file, readable)) continue
                    damaged++
                    if (repairable == null && canonical == expectedFile && canonical?.isDirectory == false) {
                        val url = pageUrl(info, index)
                        if (url != null) {
                            val title = listOfNotNull(info?.string("book_name"), info?.string("chapter_name")).joinToString(" · ")
                            repairable = DamagedPage(file, title.ifBlank { chapter.name }, index + 1)
                        }
                    }
                }
            }
        }
        return Audit(count, damaged, invalid, repairable)
    }

    private fun readableOrFalse(
        file: File,
        readable: (File) -> Boolean,
    ): Boolean =
        try {
            readable(file)
        } catch (e: IOException) {
            // 单页读取异常按坏页继续检查，取消异常不在此捕获。
            false
        }

    internal fun repairSource(
        context: Context,
        page: File,
    ): String? = repairSource(root(context), page)

    /** 仅允许用本章清单中的原始地址替换同一文件，拒绝任意路径和重复条目。 */
    internal fun repairSource(
        root: File,
        page: File,
    ): String? {
        val chapter = page.absoluteFile.parentFile ?: return null
        val book = chapter.parentFile ?: return null
        val canonicalRoot = root.canonicalFile
        if (book.parentFile?.canonicalFile != canonicalRoot) return null
        val expected = canonicalRoot.resolve(book.name).resolve(chapter.name)
        val actual = page.canonicalFile
        if (chapter.canonicalFile != expected || actual != expected.resolve(page.name) || actual.isDirectory) return null
        val manifestFile = expected.resolve(MANIFEST)
        if (manifestFile.canonicalFile != manifestFile) return null
        val manifest = readJson(manifestFile) ?: return null
        if (actual !in manifestPages(expected, manifest)) return null
        val pages = manifest["pages"] as? JsonArray ?: return null
        val row = pages.filterIsInstance<JsonObject>().singleOrNull { it.string("file") == actual.name } ?: return null
        return httpsUrl(row.string("url"))
    }

    private fun pageUrl(
        manifest: JsonObject?,
        index: Int,
    ): String? {
        val pages = manifest?.get("pages") as? JsonArray ?: return null
        val row = pages.getOrNull(index) as? JsonObject ?: return null
        return httpsUrl(row.string("url"))
    }

    // 补下载只接受 HTTPS 且不带账号密码的原始地址，避免明文传输或把凭据带到外部。
    private fun httpsUrl(raw: String?): String? {
        val url = raw?.toHttpUrlOrNull() ?: return null
        return url.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()
    }

    private fun root(context: Context): File = DownloadStorage.root(context, ROOT)

    /** 在书架候选中筛出已下载漫画（原始 bookUuid）；空候选不访问磁盘，整批只切换一次 IO。 */
    suspend fun downloadedBookKeys(
        context: Context,
        candidates: Set<String>,
    ): Set<String> =
        DownloadStoreScan.downloadedBookKeys(
            candidates = candidates,
            resolveRoot = { root(context) },
        ) { canonicalRoot, raw ->
            isDownloadedCandidate(canonicalRoot, raw)
        }

    internal suspend fun downloadedBookKeys(
        root: File,
        candidates: Set<String>,
    ): Set<String> =
        DownloadStoreScan.downloadedBookKeys(
            candidates = candidates,
            resolveRoot = { root },
        ) { canonicalRoot, raw ->
            isDownloadedCandidate(canonicalRoot, raw)
        }

    private suspend fun isDownloadedCandidate(
        root: File,
        raw: String,
    ): Boolean {
        val book = DownloadStoreScan.verifiedChild(root, raw, ::sanitise) ?: return false
        if (!book.isDirectory) return false
        return DownloadStoreScan.anyDownloadedEntry(book.listFiles()) { chapter ->
            hasCompletePageSet(book, chapter)
        }
    }

    private suspend fun hasCompletePageSet(
        book: File,
        chapter: File,
    ): Boolean {
        if (!chapter.isDirectory) return false
        val canonicalChapter = DownloadStoreScan.canonicalOrNull(chapter) ?: return false
        if (canonicalChapter != book.resolve(chapter.name)) return false
        val manifestFile = File(canonicalChapter, MANIFEST)
        val canonicalManifest = DownloadStoreScan.canonicalOrNull(manifestFile) ?: return false
        if (canonicalManifest != canonicalChapter.resolve(MANIFEST) ||
            !manifestFile.isFile ||
            manifestFile.length() == 0L
        ) {
            return false
        }
        // 复用既有清单解析与页面命名规则，只读检查每页是否非空且仍是章节目录内的直接文件。
        val manifest = readJson(manifestFile) ?: return false
        val pages = manifestPages(canonicalChapter, manifest)
        if (pages.isEmpty()) return false
        return DownloadStoreScan.allValidEntries(pages) { page ->
            DownloadStoreScan.canonicalOrNull(page) == canonicalChapter.resolve(page.name) &&
                page.isFile &&
                page.length() > 0L
        }
    }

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
     * 目录名是 bookUuid，而详情页只知道 pathword；优先读取详情里的 comic.path_word 或
     * 顶级 path_word，没有可用详情时回退到旧章节清单。只有候选命中后才核对完整章节，
     * 避免为不相关的作品重复扫描章节和图片。旧缓存读不到时返回 null。
     */
    fun bookUuidByPathWord(
        context: Context,
        pathWord: String,
    ): String? = bookUuidByPathWord(root(context), pathWord)

    internal fun bookUuidByPathWord(
        root: File,
        pathWord: String,
    ): String? {
        if (pathWord.isBlank()) return null
        val books =
            root
                .listFiles()
                .orEmpty()
                .filter { it.isDirectory }
                .sortedBy { it.name }
        for (book in books) {
            val fromInfo = infoPathWord(book)
            val matched =
                if (fromInfo != null) {
                    fromInfo == pathWord
                } else {
                    legacyManifestMatches(book, pathWord)
                }
            // 候选命中后仍需至少一个完整章节，避免只有部分下载或损坏目录被误判为已下载作品。
            if (matched && hasCompleteChapter(book)) return book.name
        }
        return null
    }

    private fun infoPathWord(book: File): String? {
        val info = readJson(File(book, INFO)) ?: return null
        return ((info["comic"] as? JsonObject)?.string("path_word") ?: info.string("path_word"))
            ?.takeIf { it.isNotBlank() }
    }

    private fun legacyManifestMatches(
        book: File,
        pathWord: String,
    ): Boolean =
        book
            .listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .sortedBy { it.name }
            .any { chapter ->
                readJson(File(chapter, MANIFEST))?.string("path_word") == pathWord
            }

    private fun hasCompleteChapter(book: File): Boolean =
        book
            .listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .sortedBy { it.name }
            .any { completePages(it).isNotEmpty() }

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
    ): String? = readCover(bookDir(context, bookUuid))

    private fun readCover(
        book: File,
        strictSummary: Boolean = false,
    ): String? {
        val file = File(book, INFO)
        val info = (if (strictSummary) readSummaryManifest(file) else readJson(file)) ?: return null
        val comic = info["comic"] as? JsonObject
        return (comic?.string("cover") ?: info.string("cover"))?.takeIf { it.isNotBlank() }
    }

    /** 写入详情 JSON；失败静默，不影响图片下载结果。 */
    fun writeInfo(
        context: Context,
        bookUuid: String,
        json: String,
        createIfMissing: Boolean = true,
    ) {
        runCatching {
            // 被动更新不能触发旧缓存迁移，否则删除后可能重新导入作品目录。
            val downloadRoot =
                if (createIfMissing) {
                    root(context)
                } else {
                    File(File(context.filesDir, DownloadSpace.DOWNLOAD_DIR_NAME), ROOT)
                }
            writeInfo(downloadRoot, bookUuid, json, createIfMissing)
        }
    }

    /** 同目录临时文件完整刷盘后替换，避免读取端看到未写完的详情。 */
    internal fun writeInfo(
        root: File,
        bookUuid: String,
        json: String,
        createIfMissing: Boolean = true,
        writeTemporary: (File, String) -> Unit = ::writeSynced,
        publish: (File, File) -> Boolean = File::renameTo,
    ): Boolean {
        var temporary: File? = null
        return try {
            val canonicalRoot = root.canonicalFile
            val dir = File(canonicalRoot, sanitise(bookUuid))
            if (dir.canonicalFile != dir) return false
            // 页面刷新只更新现有作品，不能在删除后重新创建下载目录。
            if (!dir.isDirectory && (!createIfMissing || (!dir.mkdirs() && !dir.isDirectory))) return false
            val target = File(dir, INFO)
            if (dir.canonicalFile != dir || target.canonicalFile != target) return false
            // 并发写入各用独立临时文件，避免清理或覆盖另一份未提交的数据。
            val temp = File.createTempFile(".comic-info-", ".tmp", dir)
            temporary = temp
            writeTemporary(temp, json)
            if (dir.canonicalFile != dir || target.canonicalFile != target) return false
            publish(temp, target)
        } catch (_: Exception) {
            false
        } finally {
            runCatching { temporary?.delete() }
        }
    }

    private fun writeSynced(
        file: File,
        text: String,
    ) {
        FileOutputStream(file).use { output ->
            val writer = OutputStreamWriter(output, Charsets.UTF_8).buffered()
            writer.write(text)
            writer.flush()
            output.fd.sync()
        }
    }

    fun isDownloaded(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): Boolean = completePages(chapterDir(context, bookUuid, chapterUuid)).isNotEmpty()

    fun downloadedCount(
        context: Context,
        bookUuid: String,
    ): Int {
        val bookDir = bookDir(context, bookUuid)
        return bookDir.listFiles()?.count { chapter ->
            chapter.isDirectory && completePages(chapter).isNotEmpty()
        } ?: 0
    }

    fun deleteBook(
        context: Context,
        bookUuid: String,
    ): Boolean = bookDir(context, bookUuid).deleteRecursively()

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

    /** 按清单顺序加载，缺页时交给在线阅读流程处理。 */
    fun localPagePaths(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): List<String> = completePages(chapterDir(context, bookUuid, chapterUuid)).map { it.absolutePath }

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
        val chapterCount: Int = 0,
    )

    // 详情和画布共享同一份顺序。老清单只有标题，沿用按话数排序的规则。
    fun localCatalog(
        context: Context,
        bookUuid: String,
        offlineOnly: Boolean,
    ): List<LocalChapter> = localCatalog(bookDir(context, bookUuid), offlineOnly)

    internal fun localCatalog(
        book: File,
        offlineOnly: Boolean,
    ): List<LocalChapter> {
        // 老清单未记录总话数，从缓存详情按分组补齐，避免把只下载了一话的作品当成已经读完。
        val groups = readJson(File(book, INFO))?.get("groups") as? JsonObject
        val totals =
            groups
                .orEmpty()
                .mapNotNull { (key, value) ->
                    val group = value as? JsonObject ?: return@mapNotNull null
                    val count = (group["count"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    (group.string("path_word")?.takeIf { it.isNotBlank() } ?: key) to count
                }.toMap()
        val entries =
            book.listFiles().orEmpty().mapNotNull { dir ->
                if (!dir.isDirectory) return@mapNotNull null
                val manifest = readJson(File(dir, MANIFEST)) ?: return@mapNotNull null
                val count = completePages(dir, manifest).size
                if (count == 0) return@mapNotNull null
                val group = manifest.string("group").orEmpty().ifBlank { "default" }
                LocalChapter(
                    dir.name,
                    manifest.string("chapter_name").orEmpty().ifBlank { dir.name },
                    group,
                    (manifest["chapter_index"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0 until Int.MAX_VALUE },
                    count,
                    manifest.string("previous").orEmpty(),
                    manifest.string("next").orEmpty(),
                    maxOf(totals[group] ?: 0, (manifest["chapter_count"] as? JsonPrimitive)?.intOrNull ?: 0),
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
            val total = group.maxOf { maxOf(group.size, it.chapterCount, (it.index ?: 0) + 1) }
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
                chapter.copy(
                    index = chapter.index ?: position,
                    previous = neighbor(chapter.previous, -1),
                    next = neighbor(chapter.next, 1),
                    chapterCount = total,
                )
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

    private fun bookSummary(
        book: File,
        strictSummary: Boolean,
    ): BookSummary? {
        if (!book.isDirectory) return null
        val entries =
            book.listFiles() ?: if (strictSummary) {
                throw IOException("无法读取下载目录")
            } else {
                return null
            }
        var firstManifest: JsonObject? = null
        var chapterCount = 0
        for (chapter in entries) {
            if (!chapter.isDirectory) continue
            val manifestFile = File(chapter, MANIFEST)
            val manifest = (if (strictSummary) readSummaryManifest(manifestFile) else readJson(manifestFile)) ?: continue
            if (completePages(chapter, manifest).isEmpty()) continue
            if (firstManifest == null) firstManifest = manifest
            chapterCount++
        }
        val manifest = firstManifest ?: return null
        return BookSummary(
            bookUuid = book.name,
            name = manifest.string("book_name"),
            pathWord = manifest.string("path_word"),
            cover = readCover(book, strictSummary),
            chapterCount = chapterCount,
            totalBytes = DownloadStorage.directoryBytes(book),
        )
    }

    /** 下载卡片只需要一份完整章节的元信息，不必反复扫描每章图片。 */
    fun listBookSummaries(
        context: Context,
        strictSummary: Boolean = false,
    ): List<BookSummary> = listBookSummaries(root(context), strictSummary)

    internal fun listBookSummaries(
        root: File,
        strictSummary: Boolean = false,
    ): List<BookSummary> =
        DownloadStoreScan.listBookSummaries(root, strictSummary, sortByName = true) { book, strict ->
            bookSummary(book, strict)
        }

    /**
     * 读取单本已下载漫画摘要。
     *
     * 只解析这一本书的目录，不枚举根目录也不重算其他作品；空、路径穿越或异常 key
     * 直接返回 null，由调用方按「无有效内容」移除旧条目。
     */
    fun readBookSummary(
        context: Context,
        bookUuid: String,
    ): BookSummary? = readBookSummary(root(context), bookUuid)

    internal fun readBookSummary(
        root: File,
        bookUuid: String,
    ): BookSummary? {
        if (!DownloadStoreScan.isSafeKey(bookUuid)) return null
        val book = File(root, sanitise(bookUuid))
        if (book.canonicalFile != root.canonicalFile.resolve(book.name)) return null
        return bookSummary(book, true)
    }

    fun listBooks(context: Context): List<String> {
        val root = root(context)
        return root
            .listFiles()
            ?.filter { it.isDirectory && downloadedCount(context, it.name) > 0 }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    fun listChapters(
        context: Context,
        bookUuid: String,
    ): List<String> = downloadedChapters(context, bookUuid).sorted()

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

    fun readChapterName(
        context: Context,
        bookUuid: String,
        chapterUuid: String,
    ): String? = localChapterName(context, bookUuid, chapterUuid)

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

/** 摘要读取失败需要保留旧条目，格式损坏和不存在仍视为不完整。 */
internal fun readSummaryManifest(file: File): JsonObject? {
    val text = readSummaryText(file) ?: return null
    return runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
}

internal fun readSummaryText(file: File): String? =
    try {
        file.readText(Charsets.UTF_8)
    } catch (missing: java.io.FileNotFoundException) {
        val parent = file.parentFile
        if (!file.exists() && parent != null && parent.isDirectory && parent.canRead()) null else throw missing
    }
