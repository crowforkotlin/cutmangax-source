package com.crow.module_main.backup

import android.content.Context
import android.graphics.Typeface
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import com.crow.mangax.font.MangaXFontImport
import com.crow.mangax.font.MangaXFontImports
import com.crow.mangax.font.MangaXFontRepository
import com.crow.mangax.font.MangaXFontStore
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.reader.novel.NovelLocation
import com.crow.module_book.reader.novel.NovelTapZones
import com.crow.module_book.ui.helper.NovelBackgroundStore
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_main.R
import kotlinx.coroutines.CancellationException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 自定义资源随 JSON 以 Base64 一起备份，体积会膨胀约三分之一。
 * 单项与总量都设上限：避免导出/上传时构造几十 MB 的字符串把低内存设备拖进 GC 甚至 OOM，
 * 也避免 WebDAV 上传超时。超过上限的资源不写入备份，并在导出结果与恢复确认里提示。
 */
private const val MAX_FONT_BYTES = 16L * 1024 * 1024
private const val MAX_BACKGROUND_BYTES = 8L * 1024 * 1024
private const val MAX_TOTAL_ASSET_BYTES = 16L * 1024 * 1024
private const val BACKGROUND_DIR_NAME = "novel_bg"

private enum class AssetOmissionReason {
    MISSING,
    INVALID,
    UNREADABLE,
    SINGLE_LIMIT,
    TOTAL_LIMIT,
}

private data class AssetOmission(
    val label: String,
    val reason: AssetOmissionReason,
    val size: Long = 0L,
    val limit: Long = 0L,
)

private data class BackgroundCapture(
    val backup: NovelBackgroundBackup?,
    val usedBytes: Long,
    val omission: AssetOmission?,
)

private data class FontCandidate(
    val index: Int,
    val record: MangaXFontImport,
    val label: String,
    val file: File,
    val length: Long,
    val active: Boolean,
)

private data class FontsCapture(
    val fonts: List<ImportedFontBackup>,
    val omissions: List<AssetOmission>,
)

data class RestoreResult(
    val appliedPrefs: Boolean,
    val mergedChapters: Int,
    val mergedComicPages: Int,
    val mergedNovelPositions: Int,
    val restoredFonts: Int = 0,
    val restoredBackground: Boolean = false,
    val skippedAssets: Int = 0,
)

/**
 * 本地配置与阅读记录的采集、合并恢复引擎。
 *
 * 历史记录按时间戳新旧合并而不是先清空再覆盖，确保在旧备份恢复时不会丢失手机上刚读到的最新进度。
 */
object BackupManager {
    /** 批量读取本机记录，只列出阅读位置确实不同的条目。 */
    fun progressConflicts(snapshot: BackupSnapshot): ProgressConflictPreview {
        val chapters =
            (if (snapshot.chapters.isEmpty()) emptyList() else appMangaXDatabase.mChapterDao.getAll()).associateBy {
                ProgressKey(ProgressKind.CHAPTER, it.mAccount, it.mBookUuid, it.mChapterType.toString())
            }
        val pages =
            (if (snapshot.comicPages.isEmpty()) emptyList() else appMangaXDatabase.mComicDao.getAllComic()).associateBy {
                ProgressKey(ProgressKind.COMIC_PAGE, it.mAccount, it.mComicUUID)
            }
        val positions =
            (
                if (snapshot.novelPositions.isEmpty()) {
                    emptyList()
                } else {
                    NovelProgressStore.entries(
                        snapshot.novelPositions.map {
                            it.pathword to
                                it.volumeId
                        },
                    )
                }
            ).associateBy { ProgressKey(ProgressKind.NOVEL_POSITION, it.account, it.pathword, it.volumeId) }
        val names = snapshot.chapters.associate { (it.account to it.bookUuid) to it.bookName }
        val entries =
            buildList {
                for (item in snapshot.chapters.newestByKey({ it.progressKey() }, ChapterProgressBackup::updatedAtMillis)) {
                    val key = item.progressKey()
                    val local = chapters[key] ?: continue
                    if (local.mChapterCurrentUuid != item.chapterCurrentUuid) {
                        add(
                            ProgressConflict(
                                key,
                                item.bookName,
                                local.mUpdatedAt.time,
                                item.updatedAtMillis,
                                DisplayProgress.Chapter(local.mChapterName),
                                DisplayProgress.Chapter(item.chapterName),
                            ),
                        )
                    }
                }
                for (item in snapshot.comicPages.newestByKey({ it.progressKey() }, ComicPageProgressBackup::updatedAtMillis)) {
                    val key = item.progressKey()
                    val local = pages[key] ?: continue
                    if (local.mChapterUUID != item.chapterUuid ||
                        local.mChapterPagePosition != item.chapterPagePosition ||
                        local.mChapterPagePositionOffset != item.chapterPagePositionOffset
                    ) {
                        add(
                            ProgressConflict(
                                key,
                                names[item.account to item.comicUuid] ?: item.comicUuid,
                                local.mUpdatedAt.time,
                                item.updatedAtMillis,
                                DisplayProgress.Page(local.mChapterPagePosition),
                                DisplayProgress.Page(item.chapterPagePosition),
                            ),
                        )
                    }
                }
                for (item in snapshot.novelPositions.latestNovelPositions()) {
                    val key = item.progressKey()
                    val local = positions[key]?.progress ?: continue
                    val incoming = item.toNovelProgress() ?: continue
                    if (local.copy(updatedAt = 0L) != incoming.copy(updatedAt = 0L)) {
                        add(
                            ProgressConflict(
                                key,
                                "${item.pathword} · ${item.volumeId}",
                                local.updatedAt,
                                item.updatedAtMillis,
                                DisplayProgress.Novel(
                                    local.chapterIndex,
                                    local.isAtEnd,
                                    local.location?.paragraphIndex,
                                    local.location?.charOffset,
                                ),
                                DisplayProgress.Novel(
                                    item.chapterIndex,
                                    item.index == NovelProgressStore.AT_END,
                                    item.paragraph,
                                    item.character,
                                ),
                            ),
                        )
                    }
                }
            }
        return ProgressConflictPreview(
            entries,
            entries.groupingBy { it.key.kind }.eachCount(),
            entries.associate { it.key to it.localTime },
        )
    }

    fun defaultBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMillis))
        return "cutmangax-backup-$stamp.json"
    }

    fun captureSnapshot(
        context: Context,
        skipDownloadedBooks: Boolean = false,
        report: (String) -> Unit = {},
    ): BackupSnapshot = captureSnapshotInternal(context, skipDownloadedBooks, true, report)

    private fun captureSnapshotInternal(
        context: Context,
        skipDownloadedBooks: Boolean,
        includeHistory: Boolean,
        report: (String) -> Unit = {},
    ): BackupSnapshot {
        val appContext = context.applicationContext
        val chapters =
            if (!includeHistory) {
                emptyList()
            } else {
                appMangaXDatabase.mChapterDao.getAll().map {
                    ChapterProgressBackup(
                        account = it.mAccount,
                        bookUuid = it.mBookUuid,
                        pathWord = it.mPathWord,
                        bookName = it.mBookName,
                        chapterType = it.mChapterType,
                        chapterName = it.mChapterName,
                        chapterCurrentUuid = it.mChapterCurrentUuid,
                        chapterNextUuid = it.mChapterNextUuid,
                        chapterPrevUuid = it.mChapterPrevUuid,
                        updatedAtMillis = it.mUpdatedAt.time,
                    )
                }
            }
        val comicPages =
            if (!includeHistory) {
                emptyList()
            } else {
                appMangaXDatabase.mComicDao.getAllComic().map {
                    ComicPageProgressBackup(
                        account = it.mAccount,
                        comicUuid = it.mComicUUID,
                        chapterUuid = it.mChapterUUID,
                        chapterId = it.mChapterId,
                        chapterPagePosition = it.mChapterPagePosition,
                        chapterPagePositionOffset = it.mChapterPagePositionOffset,
                        updatedAtMillis = it.mUpdatedAt.time,
                        createdAtMillis = it.mCreatedAt.time,
                    )
                }
            }
        // 恢复不会改动下载目录，安全副本可跳过下载目录清单扫描，避免恢复前额外遍历目录。
        val downloadedBooks: List<DownloadedBookBackup> =
            if (skipDownloadedBooks) {
                emptyList()
            } else {
                val downloadedComics =
                    ComicDownloadStore.listBookSummaries(appContext).map { book ->
                        DownloadedBookBackup(
                            isNovel = false,
                            id = book.bookUuid,
                            name = book.name.orEmpty().ifBlank { book.bookUuid },
                            pathword = book.pathWord.orEmpty(),
                            count = book.chapterCount,
                        )
                    }
                val downloadedNovels =
                    NovelDownloadStore.listBookSummaries(appContext).map { book ->
                        DownloadedBookBackup(
                            isNovel = true,
                            id = book.mPathword,
                            name = book.mBookName?.ifBlank { book.mPathword } ?: book.mPathword,
                            pathword = book.mPathword,
                            count = book.mVolumeCount,
                        )
                    }
                downloadedComics + downloadedNovels
            }
        // 冷启动可能直接导出。先加载本机偏好，背景图和阅读设置必须来自同一次读取。
        ReaderSetting.sync()
        val readerPrefs = captureReaderPrefs()
        val backgroundPath = ReaderSetting.mNovelBackgroundUri
        // 先处理当前生效的背景图并为其预留空间，避免字体先占满总配额导致背景图被不必要地丢弃。
        val background = captureNovelBackground(appContext, backgroundPath)
        val remainingAssetBytes = MAX_TOTAL_ASSET_BYTES - background.usedBytes
        val activeFontIds = setOf(MangaXPreferencesConfig.mFontFamilyId, ReaderSetting.mNovelFontId)
        val fonts = captureImportedFonts(appContext, remainingAssetBytes, activeFontIds)
        background.omission?.let { reportAssetOmission(appContext, report, it) }
        fonts.omissions.forEach { reportAssetOmission(appContext, report, it) }

        val guestVolumes =
            chapters
                .filter { it.account.isEmpty() && it.chapterType == BookType.NOVEL }
                .mapNotNull { chapter -> chapter.pathWord?.let { it to chapter.chapterCurrentUuid } }
        return BackupSnapshot(
            appPrefs = captureAppPrefs(),
            readerPrefs = readerPrefs,
            chapters = chapters,
            comicPages = comicPages,
            novelPositions =
                if (!includeHistory) {
                    emptyList()
                } else {
                    NovelProgressStore.entries(guestVolumes).map { (account, path, volume, progress) ->
                        NovelPositionBackup(
                            account,
                            path,
                            volume,
                            progress.chapterIndex,
                            progress.index,
                            progress.offset,
                            progress.mode,
                            progress.location?.paragraphIndex,
                            progress.location?.charOffset,
                            progress.updatedAt,
                        )
                    }
                },
            downloadedBooks = downloadedBooks,
            importedFonts = fonts.fonts,
            novelBackground = background.backup,
            omittedFonts = fonts.omissions.size,
            omittedBackground = backgroundPath.isNotBlank() && background.backup == null,
        )
    }

    // 同进程两个恢复交错会覆盖安全副本与设置，只互斥恢复入口，普通导出不受影响。
    @Synchronized
    fun restoreSnapshot(
        context: Context,
        snapshot: BackupSnapshot,
        restorePrefs: Boolean = true,
        restoreHistory: Boolean = true,
        onlyMissing: Boolean = false,
        conflictPolicy: ProgressConflictPolicy = ProgressConflictPolicy(),
    ): RestoreResult {
        val effectivePolicy = if (onlyMissing) conflictPolicy.copy(onlyMissing = true) else conflictPolicy
        val appContext = context.applicationContext
        // 恢复写入前先保存当前可备份数据；任何一步失败都抛专用异常，禁止继续写入。
        createRestorePoint(appContext, restorePrefs, restoreHistory)
        var restoredFonts = 0
        var restoredBackground = false
        var skippedAssets = 0
        if (restorePrefs) {
            ReaderSetting.sync()
            // 旧版部分备份可能缺少设置段，不能用默认值覆盖本机真实设置。
            if (snapshot.hasAppPrefs) applyAppPrefs(snapshot.appPrefs)
            if (snapshot.hasReaderPrefs) applyReaderPrefs(snapshot.readerPrefs)
            val (fonts, skippedFonts, remainingAssetBytes) = restoreImportedFonts(appContext, snapshot.importedFonts)
            restoredFonts = fonts
            skippedAssets += skippedFonts
            snapshot.novelBackground?.let { background ->
                val bytes =
                    BackupAssets.decode(
                        background.dataBase64,
                        minOf(remainingAssetBytes, MAX_BACKGROUND_BYTES),
                    )
                if (bytes == null || bytes.size > MAX_BACKGROUND_BYTES || bytes.size > remainingAssetBytes) {
                    skippedAssets++
                } else {
                    val oldPath = ReaderSetting.mNovelBackgroundUri
                    val newPath = NovelBackgroundStore.importBytes(appContext, bytes)
                    if (newPath == null) {
                        skippedAssets++
                    } else {
                        ReaderSetting.saveNovelBackgroundUri(newPath)
                        if (oldPath != newPath) NovelBackgroundStore.clear(appContext, oldPath)
                        restoredBackground = true
                    }
                }
            }
            MangaXPreferencesConfig.sync()
            ReaderSetting.sync()
            // 备份里的选中字体可能因体积超限被跳过，refresh 会把失效的 fontFamilyId 归位到跟随系统。
            MangaXFontRepository.refresh(appContext)
        }

        var mergedChapters = 0
        var mergedComicPages = 0
        var mergedNovelPositions = 0
        if (restoreHistory) {
            appMangaXDatabase.runInTransaction {
                val localChapterMap =
                    appMangaXDatabase.mChapterDao.getAll().associateBy {
                        Triple(
                            it.mAccount,
                            it.mChapterType,
                            it.mBookUuid,
                        )
                    }
                val chapters =
                    snapshot.chapters.newestByKey(
                        { Triple(it.account, it.chapterType, it.bookUuid) },
                        ChapterProgressBackup::updatedAtMillis,
                    )
                for (item in chapters) {
                    val existing = localChapterMap[Triple(item.account, item.chapterType, item.bookUuid)]
                    if (effectivePolicy.shouldWrite(item.progressKey(), existing?.mUpdatedAt?.time, item.updatedAtMillis)) {
                        appMangaXDatabase.mChapterDao.upSertChapter(
                            MangaXChapterEntity(
                                mAccount = item.account,
                                mBookUuid = item.bookUuid,
                                mPathWord = item.pathWord?.takeIf { it.isNotBlank() } ?: existing?.mPathWord,
                                mBookName = item.bookName,
                                mChapterType = item.chapterType,
                                mChapterName = item.chapterName,
                                mChapterCurrentUuid = item.chapterCurrentUuid,
                                mChapterNextUuid = item.chapterNextUuid,
                                mChapterPrevUuid = item.chapterPrevUuid,
                                mUpdatedAt = Date(item.updatedAtMillis),
                            ),
                        )
                        mergedChapters++
                    }
                }

                val localPageMap =
                    appMangaXDatabase.mComicDao
                        .getAllComic()
                        .associateBy { it.mAccount to it.mComicUUID }
                val pages =
                    snapshot.comicPages.newestByKey(
                        { it.account to it.comicUuid },
                        ComicPageProgressBackup::updatedAtMillis,
                    )
                for (item in pages) {
                    val existing = localPageMap[item.account to item.comicUuid]
                    if (effectivePolicy.shouldWrite(item.progressKey(), existing?.mUpdatedAt?.time, item.updatedAtMillis)) {
                        appMangaXDatabase.mComicDao.upSertReaderComic(
                            MangaXMineReaderComicEntity(
                                mAccount = item.account,
                                mComicUUID = item.comicUuid,
                                mChapterUUID = item.chapterUuid,
                                mChapterId = item.chapterId,
                                mChapterPagePosition = item.chapterPagePosition,
                                mChapterPagePositionOffset = item.chapterPagePositionOffset,
                                mUpdatedAt = Date(item.updatedAtMillis),
                                mCreatedAt = Date(item.createdAtMillis),
                            ),
                        )
                        mergedComicPages++
                    }
                }
            }
            val positions = snapshot.novelPositions.latestNovelPositions()
            for (item in positions) {
                val progress = item.toNovelProgress() ?: continue
                val entry = NovelProgressStore.Entry(item.account, item.pathword, item.volumeId, progress)
                if (NovelProgressStore.merge(
                        entry,
                        decision = { local ->
                            effectivePolicy.shouldWriteNovel(item.progressKey(), local?.updatedAt, item.updatedAtMillis)
                        },
                    )
                ) {
                    mergedNovelPositions++
                }
            }
        }

        return RestoreResult(
            appliedPrefs = restorePrefs,
            mergedChapters = mergedChapters,
            mergedComicPages = mergedComicPages,
            restoredFonts = restoredFonts,
            restoredBackground = restoredBackground,
            skippedAssets = skippedAssets,
            mergedNovelPositions = mergedNovelPositions,
        )
    }

    /** 采集当前数据并在写入任何用户数据前保存安全副本；失败时保留旧副本并中止恢复。 */
    private fun createRestorePoint(
        appContext: Context,
        restorePrefs: Boolean,
        restoreHistory: Boolean,
    ) {
        val restorePoint =
            try {
                captureSnapshotInternal(appContext, skipDownloadedBooks = true, includeHistory = restoreHistory)
            } catch (error: RestorePointException) {
                throw error
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw RestorePointException(
                    RestorePointException.Reason.IO,
                    "failed to capture current data before restore",
                    error,
                )
            }
        // 当前字体或背景图未完整进入安全副本时，恢复设置会覆盖现有资源，直接使用快照自带省略标记中止。
        if (restorePrefs && (restorePoint.omittedFonts > 0 || restorePoint.omittedBackground)) {
            throw RestorePointException(RestorePointException.Reason.OMITTED_ASSETS)
        }
        try {
            RestorePointStore(appContext).save(restorePoint)
        } catch (error: RestorePointException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw RestorePointException(
                RestorePointException.Reason.IO,
                "failed to save restore point before restore",
                error,
            )
        }
    }

    private fun captureNovelBackground(
        context: Context,
        path: String,
    ): BackgroundCapture {
        if (path.isBlank()) return BackgroundCapture(null, 0L, null)

        fun omitted(
            reason: AssetOmissionReason,
            size: Long = 0L,
            limit: Long = 0L,
        ): BackgroundCapture =
            BackgroundCapture(
                null,
                0L,
                AssetOmission(
                    context.getString(R.string.main_backup_background),
                    reason,
                    size,
                    limit,
                ),
            )

        val file = File(path)
        // 与 NovelBackgroundStore 的目录限制保持一致，实际读取仍走该 Store，避免绕过既有安全校验。
        val safe =
            try {
                file.parentFile?.canonicalFile == File(context.filesDir, BACKGROUND_DIR_NAME).canonicalFile
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
        if (!safe) return omitted(AssetOmissionReason.INVALID)
        if (!file.exists()) return omitted(AssetOmissionReason.MISSING)
        if (!file.isFile) return omitted(AssetOmissionReason.UNREADABLE)
        val length = file.length()
        if (length <= 0L) return omitted(AssetOmissionReason.INVALID)
        if (length > MAX_BACKGROUND_BYTES) {
            return omitted(AssetOmissionReason.SINGLE_LIMIT, size = length, limit = MAX_BACKGROUND_BYTES)
        }
        if (length > MAX_TOTAL_ASSET_BYTES) {
            return omitted(AssetOmissionReason.TOTAL_LIMIT, size = length, limit = MAX_TOTAL_ASSET_BYTES)
        }
        val bytes =
            NovelBackgroundStore.readBytes(
                context,
                path,
                minOf(MAX_BACKGROUND_BYTES, MAX_TOTAL_ASSET_BYTES),
            )
        if (bytes == null || bytes.isEmpty()) return omitted(AssetOmissionReason.UNREADABLE)
        val actualSize = bytes.size.toLong()
        if (actualSize > MAX_BACKGROUND_BYTES) {
            return omitted(AssetOmissionReason.SINGLE_LIMIT, size = actualSize, limit = MAX_BACKGROUND_BYTES)
        }
        if (actualSize > MAX_TOTAL_ASSET_BYTES) {
            return omitted(AssetOmissionReason.TOTAL_LIMIT, size = actualSize, limit = MAX_TOTAL_ASSET_BYTES)
        }
        val backup =
            NovelBackgroundBackup(
                fileName = file.name,
                dataBase64 = BackupAssets.encode(bytes),
            )
        return BackgroundCapture(backup, actualSize, null)
    }

    /**
     * 采集自导入字体。
     *
     * 先选当前生效的字体，再按体积从小到大尝试，尽量多保留可备份字体；最终输出仍按原始记录顺序排列。
     * 单个文件读取失败不扣减剩余配额，也不影响后续有效文件入选。
     */
    private fun captureImportedFonts(
        context: Context,
        totalAvailableBytes: Long,
        activeFontIds: Set<String>,
    ): FontsCapture {
        val records = MangaXFontImports.records()
        val omissions = mutableMapOf<Int, AssetOmission>()
        val candidates = mutableListOf<FontCandidate>()
        records.forEachIndexed { index, record ->
            val label = sanitizeBackupFontLabel(record.name, record.fileName)
            if (!backupFontTargetIsSafe(record.id, record.fileName)) {
                omissions[index] = AssetOmission(label, AssetOmissionReason.INVALID)
                return@forEachIndexed
            }
            val file = MangaXFontStore.fileOf(context, record.id, record.fileName)
            if (!file.exists()) {
                omissions[index] = AssetOmission(label, AssetOmissionReason.MISSING)
                return@forEachIndexed
            }
            if (!file.isFile) {
                omissions[index] = AssetOmission(label, AssetOmissionReason.UNREADABLE)
                return@forEachIndexed
            }
            val length = file.length()
            if (length <= 0L) {
                omissions[index] = AssetOmission(label, AssetOmissionReason.INVALID)
                return@forEachIndexed
            }
            if (length > MAX_FONT_BYTES) {
                omissions[index] =
                    AssetOmission(
                        label,
                        AssetOmissionReason.SINGLE_LIMIT,
                        size = length,
                        limit = MAX_FONT_BYTES,
                    )
                return@forEachIndexed
            }
            candidates +=
                FontCandidate(
                    index = index,
                    record = record,
                    label = label,
                    file = file,
                    length = length,
                    active = record.id in activeFontIds,
                )
        }

        var remaining = totalAvailableBytes
        val selected = arrayOfNulls<ImportedFontBackup>(records.size)
        val ordered =
            candidates.sortedWith(
                compareByDescending<FontCandidate> { it.active }
                    .thenBy { it.length }
                    .thenBy { it.index },
            )
        for (candidate in ordered) {
            if (candidate.length > remaining) {
                omissions[candidate.index] =
                    AssetOmission(
                        candidate.label,
                        AssetOmissionReason.TOTAL_LIMIT,
                        size = candidate.length,
                        limit = remaining,
                    )
                continue
            }
            val bytes =
                try {
                    candidate.file.readBytes()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            if (bytes == null || bytes.size.toLong() != candidate.length) {
                omissions[candidate.index] = AssetOmission(candidate.label, AssetOmissionReason.UNREADABLE)
                continue
            }
            selected[candidate.index] =
                ImportedFontBackup(
                    id = candidate.record.id,
                    name = candidate.record.name,
                    fileName = candidate.record.fileName,
                    size = candidate.length,
                    importedAt = candidate.record.importedAt,
                    dataBase64 = BackupAssets.encode(bytes),
                )
            remaining -= candidate.length
        }
        return FontsCapture(
            fonts = selected.filterNotNull(),
            omissions = omissions.entries.sortedBy { it.key }.map { it.value },
        )
    }

    private fun reportAssetOmission(
        context: Context,
        report: (String) -> Unit,
        omission: AssetOmission,
    ) {
        val resourceId =
            when (omission.reason) {
                AssetOmissionReason.MISSING -> R.string.main_backup_missing
                AssetOmissionReason.INVALID -> R.string.main_backup_invalid
                AssetOmissionReason.UNREADABLE -> R.string.main_backup_unreadable
                AssetOmissionReason.SINGLE_LIMIT -> R.string.main_backup_single_limit
                AssetOmissionReason.TOTAL_LIMIT -> R.string.main_backup_total_limit
            }
        val label =
            if (omission.reason == AssetOmissionReason.SINGLE_LIMIT ||
                omission.reason == AssetOmissionReason.TOTAL_LIMIT
            ) {
                val size = formatBackupMiB(omission.size)
                val limit = formatBackupMiB(omission.limit)
                "${omission.label} ($size > $limit)"
            } else {
                omission.label
            }
        report(context.getString(resourceId, label))
    }

    /** 返回（恢复成功的字体数，跳过的字体数，剩余可分配给背景图的字节数）。 */
    private fun restoreImportedFonts(
        context: Context,
        fonts: List<ImportedFontBackup>,
    ): Triple<Int, Int, Long> {
        var remaining = MAX_TOTAL_ASSET_BYTES
        var restored = 0
        var skipped = 0
        // 同一 id 在备份里重复出现时只处理最后一条，避免重复写文件与重复计数。
        for (item in fonts.associateBy { it.id }.values) {
            if (!backupFontTargetIsSafe(item.id, item.fileName)) {
                skipped++
                continue
            }
            val bytes =
                BackupAssets.decode(
                    item.dataBase64,
                    minOf(remaining, MAX_FONT_BYTES),
                )
            if (bytes == null || bytes.isEmpty() || bytes.size > MAX_FONT_BYTES || bytes.size > remaining) {
                skipped++
                continue
            }
            val target = MangaXFontStore.fileOf(context, item.id, item.fileName)
            val dir = target.parentFile
            if (dir == null || (!dir.exists() && !dir.mkdirs())) {
                skipped++
                continue
            }
            val part = File(dir, "${item.fileName}.part")
            val written =
                try {
                    part.outputStream().use { it.write(bytes) }
                    if (part.length() != bytes.size.toLong() || !part.renameTo(target)) {
                        part.delete()
                        false
                    } else {
                        true
                    }
                } catch (error: CancellationException) {
                    part.delete()
                    throw error
                } catch (_: Exception) {
                    part.delete()
                    false
                }
            if (!written) {
                skipped++
                continue
            }
            val font =
                try {
                    Typeface.createFromFile(target)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            if (font == null) {
                target.delete()
                skipped++
                continue
            }
            MangaXFontImports.add(
                MangaXFontImport(
                    id = item.id,
                    name = item.name.ifBlank { item.fileName.substringBeforeLast('.', item.fileName) }.take(64),
                    fileName = item.fileName,
                    size = bytes.size.toLong(),
                    importedAt = item.importedAt,
                ),
            )
            remaining -= bytes.size
            restored++
        }
        return Triple(restored, skipped, remaining)
    }

    private fun captureAppPrefs(): AppPrefsBackup =
        with(MangaXPreferencesConfig) {
            AppPrefsBackup(
                theme = mTheme,
                themeSeed = mThemeSeed,
                customSeed = mCustomSeed,
                blackBackground = mBlackBackground,
                dynamicColor = mDynamicColor,
                startPage = mStartPage,
                fontScaleSettings = mFontScaleSettings,
                fontScaleComic = mFontScaleInterface,
                fontScaleDetail = mFontScaleDetail,
                fontFamilyId = mFontFamilyId,
                gridColumns = mGridColumns,
                workListMask = mWorkListMask,
                posterCover = mPosterCover,
                updatePrefix = mUpdatePrefix,
                hotAccurateDisplay = mHotAccurateDisplay,
                chineseConvert = mChineseConvert,
                coverOriginal = mCoverOriginal,
                resolution = mResolution,
                apiProxyEnable = mApiProxyEnable,
                apiImageProxyEnable = mApiImageProxyEnable,
                dynamicRoute = mDynamicRoute,
                copyRoute = mCopyRoute,
                hotRoute = mHotRoute,
                appMode = mAppMode,
                autoCheckUpdate = mAutoCheckUpdate,
                inAppUpdate = mInAppUpdate,
                comicChapterReverse = mComicChapterReverse,
            )
        }

    private fun applyAppPrefs(prefs: AppPrefsBackup) =
        with(MangaXPreferencesConfig) {
            saveTheme(prefs.theme)
            // saveThemeSeed 内部会把 customSeed 清零，所以必须先写预设再补回自定义种子色
            saveThemeSeed(prefs.themeSeed)
            if (prefs.customSeed != 0) saveCustomSeed(prefs.customSeed)
            saveBlackBackground(prefs.blackBackground)
            saveDynamicColor(prefs.dynamicColor)
            saveStartPage(prefs.startPage)
            saveFontScaleSettings(prefs.fontScaleSettings)
            saveFontScaleInterface(prefs.fontScaleComic)
            saveFontScaleDetail(prefs.fontScaleDetail)
            saveFontFamilyId(prefs.fontFamilyId)
            saveGridColumns(prefs.gridColumns)
            prefs.workListMask?.let { saveWorkListMask(it) }
            savePosterCover(prefs.posterCover)
            saveUpdatePrefix(prefs.updatePrefix)
            saveHotAccurateDisplay(prefs.hotAccurateDisplay)
            saveChineseConvert(prefs.chineseConvert)
            saveCoverOriginal(prefs.coverOriginal)
            saveResolution(prefs.resolution)
            saveApiProxyEnable(prefs.apiProxyEnable)
            saveApiImageProxyEnable(prefs.apiImageProxyEnable)
            saveDynamicRoute(prefs.dynamicRoute)
            saveCopyRoute(prefs.copyRoute)
            saveHotRoute(prefs.hotRoute)
            saveAppMode(prefs.appMode)
            saveAutoCheckUpdate(prefs.autoCheckUpdate)
            saveInAppUpdate(prefs.inAppUpdate)
            prefs.comicChapterReverse?.let { saveComicChapterReverse(it) }
        }

    private fun captureReaderPrefs(): ReaderPrefsBackup =
        with(ReaderSetting) {
            ReaderPrefsBackup(
                light = mLight,
                readerMode = mReaderMode,
                prefetchCount = mReaderPrefetchCount,
                readerArea = mReaderArea,
                readerAreaAnimation = mReaderAreaAnimation,
                readerScrollMode = mReaderScrollMode,
                readerScrollValue = mReaderScrollValue,
                volumeTopMode = mReaderVolumeTopMode,
                volumeBottomMode = mReaderVolumeBottomMode,
                readerUpdateWhen = mReaderUpdateWhen,
                deviceDirection = mDeviceDirection,
                areaRatio = mAreaRatio,
                firstPageAlone = mDisplayFirstPageAlone,
                readerTheme = mReaderTheme,
                volumeKeyPage = mVolumeKeyPage,
                reverseVolumeKeyPage = mReverseVolumeKeyPage,
                keepScreenOn = mKeepScreenOn,
                infoPosition = mInfoPosition,
                infoShowPage = mInfoShowPage,
                infoShowTime = mInfoShowTime,
                infoShowProgress = mInfoShowProgress,
                infoShowChapter = mInfoShowChapter,
                novelFontId = mNovelFontId,
                novelFontSize = mNovelFontSize,
                novelBackground = mNovelBackground,
                novelTheme = mNovelTheme,
                novelLineHeight = mNovelLineHeight,
                novelParagraphSpacing = mNovelParagraphSpacing,
                novelSidePadding = mNovelSidePadding,
                novelFirstLineIndent = mNovelFirstLineIndent,
                novelAutoFormat = mNovelAutoFormat,
                novelJustify = mNovelJustify,
                novelBackgroundDim = mNovelBackgroundDim,
                novelPageLines = mNovelPageLines,
                novelBackgroundCustom = mNovelBackgroundCustom,
                novelTextColor = mNovelTextColor,
                novelPaged = mNovelPaged,
                novelDualColumn = mNovelDualColumn,
                novelDualHalfPage = mNovelDualHalfPage,
                novelTimedSeconds = mNovelTimedSeconds,
                novelAutoScrollMode = mNovelAutoScrollMode,
                novelAutoScrollCustomSpeed = mNovelAutoScrollCustomSpeed,
                novelTapPage = mNovelTapPage,
                novelReverseTap = mNovelTapZones.reversed,
                novelTapZones = mNovelTapZones.pattern,
                novelVolumeKeyPage = mNovelVolumeKeyPage,
                novelReverseVolumeKeyPage = mNovelReverseVolumeKeyPage,
            )
        }

    private fun applyReaderPrefs(prefs: ReaderPrefsBackup) =
        with(ReaderSetting) {
            saveLight(prefs.light)
            saveReaderMode(prefs.readerMode)
            saveReaderPrefetchCount(prefs.prefetchCount)
            saveReaderArea(prefs.readerArea)
            saveReaderAreaAnimation(prefs.readerAreaAnimation)
            saveReaderScrollMode(prefs.readerScrollMode)
            saveReaderScrollValue(prefs.readerScrollValue)
            saveReaderVolumeTopMode(prefs.volumeTopMode)
            saveReaderVolumeBottomMode(prefs.volumeBottomMode)
            saveReaderUpdateWhen(prefs.readerUpdateWhen)
            saveDeviceDirection(prefs.deviceDirection)
            saveAreaRatio(prefs.areaRatio)
            saveDisplayFirstPageAlone(prefs.firstPageAlone)
            saveReaderTheme(prefs.readerTheme)
            saveVolumeKeyPage(prefs.volumeKeyPage)
            saveReverseVolumeKeyPage(prefs.reverseVolumeKeyPage)
            saveKeepScreenOn(prefs.keepScreenOn)
            saveInfoPosition(prefs.infoPosition)
            saveInfoShowPage(prefs.infoShowPage)
            saveInfoShowTime(prefs.infoShowTime)
            saveInfoShowProgress(prefs.infoShowProgress)
            saveInfoShowChapter(prefs.infoShowChapter)
            saveNovelFontId(prefs.novelFontId)
            saveNovelFontSize(prefs.novelFontSize)
            saveNovelBackground(prefs.novelBackground)
            saveNovelTheme(prefs.novelTheme)
            saveNovelLineHeight(prefs.novelLineHeight)
            saveNovelParagraphSpacing(prefs.novelParagraphSpacing)
            saveNovelSidePadding(prefs.novelSidePadding)
            saveNovelFirstLineIndent(prefs.novelFirstLineIndent)
            saveNovelAutoFormat(prefs.novelAutoFormat)
            saveNovelJustify(prefs.novelJustify)
            saveNovelBackgroundDim(prefs.novelBackgroundDim)
            saveNovelPageLines(prefs.novelPageLines)
            saveNovelBackgroundCustom(prefs.novelBackgroundCustom)
            saveNovelTextColor(prefs.novelTextColor)
            saveNovelPaged(prefs.novelPaged)
            saveNovelDualColumn(prefs.novelDualColumn)
            saveNovelDualHalfPage(prefs.novelDualHalfPage)
            saveNovelTimedSeconds(prefs.novelTimedSeconds)
            saveNovelAutoScrollMode(prefs.novelAutoScrollMode)
            saveNovelAutoScrollCustomSpeed(prefs.novelAutoScrollCustomSpeed)
            saveNovelTapPage(prefs.novelTapPage)
            // 旧备份没有点击分区，不能把本机已经调整过的操作重置为默认。
            NovelTapZones.restore(prefs.novelTapZones, prefs.novelReverseTap)?.let { saveNovelTapZones(it) }
            saveNovelVolumeKeyPage(prefs.novelVolumeKeyPage)
            saveNovelReverseVolumeKeyPage(prefs.novelReverseVolumeKeyPage)
        }
}

/** 备份里的字体 id 与文件名会拼进私有目录路径，恢复前必须拒绝路径分隔符、控制字符与 ..。 */
internal fun backupFontTargetIsSafe(
    id: String,
    fileName: String,
): Boolean {
    if (!id.startsWith(MangaXFontImports.ID_PREFIX) || id.length > 64) return false
    if (id.any { !(it.isLetterOrDigit() || it == '-' || it == '_') }) return false
    if (fileName.isBlank() || fileName.length > 128) return false
    if (fileName == "." || fileName == "..") return false
    return fileName.none { it == '/' || it == '\\' || it.isISOControl() }
}

/** 字体提示只展示去掉目录与控制字符后的短标签，不能泄露完整路径。 */
internal fun sanitizeBackupFontLabel(
    name: String?,
    fileName: String?,
): String {
    val display = sanitizeBackupLabelPart(name)
    if (display.isNotEmpty()) return display
    val file = sanitizeBackupLabelPart(fileName)
    return file.ifEmpty { "font" }
}

private fun sanitizeBackupLabelPart(raw: String?): String {
    if (raw.isNullOrEmpty()) return ""
    val base = raw.replace('\\', '/').substringAfterLast('/')
    val builder = StringBuilder(base.length.coerceAtMost(64))
    var pendingSpace = false
    for (char in base) {
        if (char.isISOControl()) continue
        if (char.isWhitespace()) {
            if (builder.isNotEmpty()) pendingSpace = true
            continue
        }
        if (builder.length >= 64) break
        if (pendingSpace) {
            if (builder.length < 64) builder.append(' ')
            pendingSpace = false
        }
        if (builder.length < 64) builder.append(char)
    }
    val cleaned = builder.toString().trim()
    if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return ""
    return cleaned
}

private fun formatBackupMiB(bytes: Long): String = String.format(Locale.US, "%.1f MiB", bytes.toDouble() / (1024.0 * 1024.0))

/** 同一备份有重复项时先按数据库主键去重，避免后面的旧记录覆盖前面刚恢复的新位置。 */
internal fun <T : Any, K> List<T>.newestByKey(
    key: (T) -> K,
    updatedAt: (T) -> Long,
): Collection<T> {
    val latest = LinkedHashMap<K, T>()
    for (item in this) {
        val stamp = updatedAt(item)
        if (stamp < 0L) continue
        val id = key(item)
        val saved = latest[id]
        if (saved == null || stamp > updatedAt(saved)) latest[id] = item
    }
    return latest.values
}

/** 小说位置必须同时缺失或同时存在段落与字符坐标，且已有坐标不能为负。 */
internal fun NovelPositionBackup.hasValidNovelLocation(): Boolean {
    if ((paragraph == null) != (character == null)) return false
    return paragraph == null || (paragraph >= 0 && requireNotNull(character) >= 0)
}

private fun NovelPositionBackup.toNovelProgress(): NovelProgressStore.Progress? {
    if (!hasValidNovelLocation()) return null
    val location = paragraph?.let { NovelLocation(chapterIndex, it, requireNotNull(character)) }
    return NovelProgressStore.Progress(
        chapterIndex = chapterIndex,
        index = index,
        offset = offset,
        mode = mode,
        location = location,
        updatedAt = updatedAtMillis,
    )
}

/**
 * 单次遍历按 (账号, 作品, 卷) 去重并选取最新有效项，同时间先到优先。
 * 候选无效时不会覆盖已保留的有效旧项，避免恢复阶段对同一键重复读库。
 */
internal fun List<NovelPositionBackup>.latestNovelPositions(): List<NovelPositionBackup> {
    val latest = LinkedHashMap<Triple<String, String, String>, NovelPositionBackup>()
    for (item in this) {
        if (item.pathword.isBlank() || item.volumeId.isBlank()) continue
        if (item.updatedAtMillis < 0L) continue
        val id = Triple(item.account, item.pathword, item.volumeId)
        val saved = latest[id]
        if (saved != null && item.updatedAtMillis <= saved.updatedAtMillis) continue
        val progress = item.toNovelProgress() ?: continue
        if (!NovelProgressStore.isValid(progress)) continue
        latest[id] = item
    }
    return latest.values.toList()
}

/** 默认按时间合并且时间相同保留本机；仅补缺模式只在本机没有该键时写入。 */
internal fun shouldWriteRestoredProgress(
    localUpdatedAt: Long?,
    incomingUpdatedAt: Long,
    onlyMissing: Boolean,
): Boolean {
    if (incomingUpdatedAt < 0L) return false
    if (localUpdatedAt == null) return true
    if (onlyMissing) return false
    return incomingUpdatedAt > localUpdatedAt
}
