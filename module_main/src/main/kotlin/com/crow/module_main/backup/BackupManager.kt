package com.crow.module_main.backup

import android.content.Context
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RestoreResult(
    val appliedPrefs: Boolean,
    val mergedChapters: Int,
    val mergedComicPages: Int,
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

        return BackupSnapshot(
            appPrefs = captureAppPrefs(),
            readerPrefs = captureReaderPrefs(),
            chapters = chapters,
            comicPages = comicPages,
            downloadedBooks = downloadedComics + downloadedNovels,
        )
    }

    fun restoreSnapshot(
        snapshot: BackupSnapshot,
        restorePrefs: Boolean = true,
        restoreHistory: Boolean = true,
    ): RestoreResult {
        if (restorePrefs) {
            applyAppPrefs(snapshot.appPrefs)
            applyReaderPrefs(snapshot.readerPrefs)
            MangaXPreferencesConfig.sync()
            ReaderSetting.sync()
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
        )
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
