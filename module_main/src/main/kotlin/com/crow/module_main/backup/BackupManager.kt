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
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.helper.NovelBackgroundStore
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

data class RestoreResult(
    val appliedPrefs: Boolean,
    val mergedChapters: Int,
    val mergedComicPages: Int,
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
    fun defaultBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMillis))
        return "cutmangax-backup-$stamp.json"
    }

    fun captureSnapshot(context: Context): BackupSnapshot {
        val appContext = context.applicationContext
        val chapters =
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
        val comicPages =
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
        val (importedFonts, omittedFonts, remainingAssetBytes) = captureImportedFonts(appContext)
        val backgroundPath = ReaderSetting.mNovelBackgroundUri
        val backgroundBytes =
            NovelBackgroundStore.readBytes(
                appContext,
                backgroundPath,
                minOf(MAX_BACKGROUND_BYTES, remainingAssetBytes),
            )
        val novelBackground =
            if (backgroundBytes != null && backgroundBytes.isNotEmpty()) {
                NovelBackgroundBackup(
                    fileName = File(backgroundPath).name,
                    dataBase64 = BackupAssets.encode(backgroundBytes),
                )
            } else {
                null
            }

        return BackupSnapshot(
            appPrefs = captureAppPrefs(),
            readerPrefs = captureReaderPrefs(),
            chapters = chapters,
            comicPages = comicPages,
            downloadedBooks = downloadedComics + downloadedNovels,
            importedFonts = importedFonts,
            novelBackground = novelBackground,
            omittedFonts = omittedFonts,
            omittedBackground = backgroundPath.isNotBlank() && novelBackground == null,
        )
    }

    fun restoreSnapshot(
        context: Context,
        snapshot: BackupSnapshot,
        restorePrefs: Boolean = true,
        restoreHistory: Boolean = true,
    ): RestoreResult {
        val appContext = context.applicationContext
        var restoredFonts = 0
        var restoredBackground = false
        var skippedAssets = 0
        if (restorePrefs) {
            applyAppPrefs(snapshot.appPrefs)
            applyReaderPrefs(snapshot.readerPrefs)
            val (fonts, skippedFonts, remainingAssetBytes) = restoreImportedFonts(appContext, snapshot.importedFonts)
            restoredFonts = fonts
            skippedAssets += skippedFonts
            snapshot.novelBackground?.let { background ->
                val bytes = BackupAssets.decode(background.dataBase64)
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
                for (item in snapshot.chapters) {
                    val existing = localChapterMap[Triple(item.account, item.chapterType, item.bookUuid)]
                    if (existing == null || item.updatedAtMillis >= existing.mUpdatedAt.time) {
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
                for (item in snapshot.comicPages) {
                    val existing = localPageMap[item.account to item.comicUuid]
                    if (existing == null || item.updatedAtMillis >= existing.mUpdatedAt.time) {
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
        }

        return RestoreResult(
            appliedPrefs = restorePrefs,
            mergedChapters = mergedChapters,
            mergedComicPages = mergedComicPages,
            restoredFonts = restoredFonts,
            restoredBackground = restoredBackground,
            skippedAssets = skippedAssets,
        )
    }

    /** 返回（备份里的字体，未包含的字体数，剩余可分配给背景图的字节数）。 */
    private fun captureImportedFonts(context: Context): Triple<List<ImportedFontBackup>, Int, Long> {
        var remaining = MAX_TOTAL_ASSET_BYTES
        var omitted = 0
        val result = mutableListOf<ImportedFontBackup>()
        for (record in MangaXFontImports.records()) {
            if (!backupFontTargetIsSafe(record.id, record.fileName)) {
                omitted++
                continue
            }
            val file = MangaXFontStore.fileOf(context, record.id, record.fileName)
            val length = file.length()
            if (!file.isFile || length <= 0L || length > MAX_FONT_BYTES || length > remaining) {
                omitted++
                continue
            }
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null || bytes.size.toLong() != length) {
                omitted++
                continue
            }
            result +=
                ImportedFontBackup(
                    id = record.id,
                    name = record.name,
                    fileName = record.fileName,
                    size = length,
                    importedAt = record.importedAt,
                    dataBase64 = BackupAssets.encode(bytes),
                )
            remaining -= length
        }
        return Triple(result, omitted, remaining)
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
            val bytes = BackupAssets.decode(item.dataBase64)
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
                } catch (_: Throwable) {
                    part.delete()
                    false
                }
            if (!written) {
                skipped++
                continue
            }
            if (runCatching { Typeface.createFromFile(target) }.getOrNull() == null) {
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
                fontScaleComic = mFontScaleComic,
                fontScaleDetail = mFontScaleDetail,
                fontFamilyId = mFontFamilyId,
                gridColumns = mGridColumns,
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
            saveFontScaleComic(prefs.fontScaleComic)
            saveFontScaleDetail(prefs.fontScaleDetail)
            saveFontFamilyId(prefs.fontFamilyId)
            saveGridColumns(prefs.gridColumns)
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
                novelJustify = mNovelJustify,
                novelBackgroundDim = mNovelBackgroundDim,
                novelPageLines = mNovelPageLines,
                novelBackgroundCustom = mNovelBackgroundCustom,
                novelTextColor = mNovelTextColor,
                novelPaged = mNovelPaged,
                novelDualColumn = mNovelDualColumn,
                novelTapPage = mNovelTapPage,
                novelVolumeKeyPage = mNovelVolumeKeyPage,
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
            saveNovelJustify(prefs.novelJustify)
            saveNovelBackgroundDim(prefs.novelBackgroundDim)
            saveNovelPageLines(prefs.novelPageLines)
            saveNovelBackgroundCustom(prefs.novelBackgroundCustom)
            saveNovelTextColor(prefs.novelTextColor)
            saveNovelPaged(prefs.novelPaged)
            saveNovelDualColumn(prefs.novelDualColumn)
            saveNovelTapPage(prefs.novelTapPage)
            saveNovelVolumeKeyPage(prefs.novelVolumeKeyPage)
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
