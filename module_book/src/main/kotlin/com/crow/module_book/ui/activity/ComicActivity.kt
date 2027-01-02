package com.crow.module_book.ui.activity

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.immersionFullScreen
import com.crow.base.tools.extensions.immersionFullView
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.tools.extensions.isAllWhiteSpace
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.activity.BaseActivityImpl
import com.crow.base.ui.compose.SuccessFeedbackHost
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.compose.theme.MangaXThemeHost
import com.crow.module_book.R
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import com.crow.module_book.reader.bookmark.ComicBookmark
import com.crow.module_book.reader.bookmark.ComicBookmarkAccountSnapshot
import com.crow.module_book.reader.bookmark.ComicBookmarkJumpPlan
import com.crow.module_book.reader.bookmark.ComicBookmarkLoadResult
import com.crow.module_book.reader.bookmark.ComicBookmarkMutation
import com.crow.module_book.reader.bookmark.ComicBookmarkSheet
import com.crow.module_book.reader.bookmark.ComicBookmarkStorage
import com.crow.module_book.reader.bookmark.ComicBookmarkWriteResult
import com.crow.module_book.reader.bookmark.comicBookmarkStorageKey
import com.crow.module_book.reader.bookmark.planCrossChapterComicBookmarkJump
import com.crow.module_book.reader.bookmark.planSameChapterComicBookmarkJump
import com.crow.module_book.reader.canvas.ComicCanvasActions
import com.crow.module_book.reader.canvas.ComicChapterCommentSheet
import com.crow.module_book.reader.canvas.ComicGestureTipOverlay
import com.crow.module_book.reader.canvas.ComicReaderCanvas
import com.crow.module_book.reader.canvas.pauseComicImagePrefetches
import com.crow.module_book.reader.canvas.resolveComicThumbnailUrl
import com.crow.module_book.reader.canvas.resumeComicImagePrefetches
import com.crow.module_book.reader.chrome.ReaderChrome
import com.crow.module_book.reader.chrome.ReaderChromeController
import com.crow.module_book.reader.chrome.ReaderControlsAccessibility
import com.crow.module_book.reader.mode.clearPerComicReaderMode
import com.crow.module_book.reader.mode.isValidReaderMode
import com.crow.module_book.reader.mode.perComicReaderModeKey
import com.crow.module_book.reader.mode.readPerComicReaderMode
import com.crow.module_book.reader.mode.resolveReaderMode
import com.crow.module_book.reader.mode.savePerComicReaderMode
import com.crow.module_book.reader.volumePageDirection
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.helper.ReadingBreakBanner
import com.crow.module_book.ui.helper.ReadingJournal
import com.crow.module_book.ui.helper.ReadingSession
import com.crow.module_book.ui.helper.clearReaderKeepScreenOn
import com.crow.module_book.ui.helper.syncReaderKeepScreenOn
import com.crow.module_book.ui.viewmodel.ComicViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 漫画阅读器。
 *
 * 画布、手势区提示、控件栏、阅读设置页与评论弹层合并在同一棵 Compose 组合树中：
 * 切换阅读方向、阅读主题、双列首页单独显示或中区宽度时直接重组，不再重建 Activity 或 Fragment。
 */
class ComicActivity : BaseActivityImpl() {
    companion object {
        const val INFO = "INFO"
        const val ROTATE = "ROTATE"
        private const val BOOKMARK_TARGET_PAGE = "BOOKMARK_TARGET_PAGE"
    }

    private val mComicVm by viewModel<ComicViewModel>()

    private val mWindowInsetsCompat: WindowInsetsControllerCompat by lazy {
        WindowInsetsControllerCompat(window, window.decorView)
    }

    private val mChrome = ReaderChromeController()
    private val mCanvasActions = ComicCanvasActions()

    private var mTipViewVisibilityJob: Job? = null
    private var mTitleConvertJob: Job? = null
    private var mGestureTipVisible by mutableStateOf(false)
    private var mInitialRestore by mutableStateOf<Pair<Int, Int>?>(null)
    private var mActiveChapterId by mutableIntStateOf(0)
    private var mLastEmittedChapterId = -1
    private var mLastChromeChapterUuid: String = ""
    private var mLastChromePage = -1
    private var mLastChromeTotalPages = -1
    private var mLastTitleSource: Pair<String, String>? = null
    private var mHasShownInitialTip = false
    private var mPerComicModeKey: String? = null
    private var mPerComicModeRemember by mutableStateOf<Boolean?>(null)
    private var mBookmarkVisible by mutableStateOf(false)
    private var mBookmarks by mutableStateOf<List<ComicBookmark>>(emptyList())
    private var mBookmarkLoading by mutableStateOf(false)
    private var mBookmarkLoadFailed by mutableStateOf(false)
    private var mBookmarkSaving by mutableStateOf(false)
    private var mBookmarkLoadedKey: String? = null
    private var mBookmarkLoadedSnapshot: ComicBookmarkAccountSnapshot? = null
    private var mBookmarkJumping = false
    private var mBookmarkJumpJob: Job? = null
    private var mPendingBookmarkPage: Int? = null

    private var mCommentVisible by mutableStateOf(false)
    private var mCommentFlow by mutableStateOf<Flow<PagingData<ComicCommentListResult>>?>(null)
    private var mCommentTotalCount by mutableIntStateOf(0)
    private var mCommentInput by mutableStateOf("")
    private var mCommentSubmitting by mutableStateOf(false)
    private var mCommentRefreshing by mutableStateOf(false)

    private val readingSession by lazy {
        ReadingSession(
            account = mComicVm.readerAccount,
            breakIntervalMinutes = { ReaderSetting.mComicBreakReminderMinutes },
            breakRevision = { ReaderSetting.mComicBreakReminderRevision },
        )
    }

    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        MangaXThemeHost.applyTo(this)
        ReaderSetting.sync()
        ComicCategories.currentArea = ReaderSetting.mReaderArea
        ComicCategories.currentReaderMode = ReaderSetting.mReaderMode
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(readingSession)
        if (savedInstanceState == null && !BaseWindowSize.isLargeScreen(this)) {
            requestedOrientation = orientationOf(ReaderSetting.mDeviceDirection)
        }
        immersionFullView(window)
        immerureCutoutCompat(window)
        syncSystemBars()
    }

    override fun getView(): View {
        initChromeState()
        return ComposeView(this).apply {
            setContent {
                val darkTheme = isReaderDark()
                val covered = mChrome.settingsVisible || mCommentVisible || mBookmarkVisible
                SideEffect { readingSession.setCovered(covered) }
                val chapters by mComicVm.mChapterPages.collectAsStateWithLifecycle()
                val standardTarget by mComicVm.mUnitPages.collectAsStateWithLifecycle()
                LaunchedEffect(standardTarget) {
                    val target = standardTarget ?: return@LaunchedEffect
                    if (mChrome.readingMode == ComicCategories.READER_MODE_STANDARD) {
                        mActiveChapterId = target
                    }
                    mComicVm.consumeStandardTarget(target)
                }
                val adjacentError by mComicVm.mAdjacentError.collectAsStateWithLifecycle()
                val initialLoadError by mComicVm.mInitialLoadError.collectAsStateWithLifecycle()
                val lazyComments = mCommentFlow?.collectAsLazyPagingItems()

                LaunchedEffect(mChrome.visible, darkTheme) {
                    syncSystemBars(darkTheme)
                }

                MangaXTheme(darkTheme = darkTheme) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(MangaXThemeDefaults.pageBackground),
                    ) {
                        SuccessFeedbackHost()
                        ComicReaderCanvas(
                            chapters = chapters,
                            activeChapterId = mActiveChapterId,
                            readingMode = mChrome.readingMode,
                            firstPageAlone = mChrome.firstPageAlone,
                            areaMode = mChrome.area,
                            areaRatio = mChrome.areaRatio,
                            areaAnimation = mChrome.areaAnimation,
                            scrollMode = mChrome.scrollMode,
                            scrollValue = mChrome.scrollValue,
                            prefetchCount = mChrome.prefetchCount,
                            adjacentError = adjacentError,
                            initialRestore = mInitialRestore,
                            actions = mCanvasActions,
                            onToggleChrome = { toggleChrome() },
                            onProgressChanged = { chapterId, pagePos, offsetPx, percent ->
                                handleProgressChanged(chapterId, pagePos, offsetPx, percent)
                            },
                            onNearBoundary = { isForward, itemIndex, totalItems ->
                                mComicVm.onCanvasPositionChanged(isForward, itemIndex, totalItems)
                            },
                            onRetryAdjacent = { uuid, isNext ->
                                mComicVm.retryAdjacentChapter(uuid, isNext)
                            },
                            onLoadStandardChapter = { uuid, isNext ->
                                mComicVm.loadStandardChapter(uuid, isNext)
                            },
                            onRestoreConsumed = {
                                mInitialRestore = null
                            },
                            canHandleTap = { offset -> !mChrome.hitTest(offset.x, offset.y) },
                        )

                        if (chapters.isNotEmpty()) {
                            ReaderControlsAccessibility { toggleChrome() }
                        }

                        ComicGestureTipOverlay(
                            visible = mGestureTipVisible,
                            readingMode = mChrome.readingMode,
                            areaMode = mChrome.area,
                            areaRatio = mChrome.areaRatio,
                        )

                        if (initialLoadError && chapters.isEmpty()) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .background(MangaXThemeDefaults.pageBackground),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp),
                                ) {
                                    Text(
                                        text = stringResource(mangaR.string.mangax_loading_error),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FilledTonalButton(onClick = { mComicVm.retryInitialChapter() }) {
                                        Text(
                                            text = stringResource(mangaR.string.mangax_retry),
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        ReaderChrome(
                            controller = mChrome,
                            onBack = { finishActivity() },
                            onComment = { openCommentSheet() },
                            onBookmarks = { openBookmarkSheet() },
                            onSeek = { page ->
                                val chapterId = mActiveChapterId
                                val chapter = mComicVm.mChapterPageMapper[chapterId]
                                if (chapter?.mChapterInfo?.mChapterUuid == mChrome.pageUrlsKey) {
                                    mCanvasActions.seekToPage?.invoke(chapterId, page)
                                }
                            },
                            onBrightnessChange = { value -> applyBrightness(value) },
                            onModePick = { mode -> pickReadingMode(mode) },
                            perComicModeRemember = mPerComicModeRemember,
                            onPerComicModeChange = { value -> pickPerComicRemember(value) },
                            onDeviceDirectionPick = { value -> pickDeviceDirection(value) },
                            onAreaRatioChange = { value ->
                                ReaderSetting.saveAreaRatio(value)
                                mChrome.updateAreaRatio(ReaderSetting.mAreaRatio)
                                showGestureTipView()
                            },
                            onFirstPageAloneChange = { value -> pickFirstPageAlone(value) },
                            onReaderThemeChange = { value -> pickReaderTheme(value) },
                            onPrefetchChange = { value ->
                                ReaderSetting.saveReaderPrefetchCount(value)
                                mChrome.updatePrefetchCount(ReaderSetting.mReaderPrefetchCount)
                            },
                            onAreaChange = { value ->
                                ReaderSetting.saveReaderArea(value)
                                ComicCategories.currentArea = value
                                mChrome.updateArea(value)
                                showGestureTipView()
                            },
                            onAreaAnimationChange = { value ->
                                ReaderSetting.saveReaderAreaAnimation(value)
                                mChrome.updateAreaAnimation(value)
                            },
                            onScrollModeChange = { value ->
                                ReaderSetting.saveReaderScrollMode(value)
                                ReaderSetting.saveReaderScrollValue(mChrome.scrollValue)
                                mChrome.updateScrollMode(value)
                            },
                            onScrollValueChange = { value ->
                                ReaderSetting.saveReaderScrollValue(value)
                                mChrome.updateScrollValue(value)
                            },
                            onVolumeKeyPageChange = { value ->
                                ReaderSetting.saveVolumeKeyPage(value)
                                mChrome.updateVolumeKeyPage(value)
                            },
                            onReverseVolumeKeyPageChange = { value ->
                                ReaderSetting.saveReverseVolumeKeyPage(value)
                                mChrome.updateReverseVolumeKeyPage(value)
                            },
                            onKeepScreenOnChange = { value ->
                                ReaderSetting.saveKeepScreenOn(value)
                                mChrome.updateKeepScreenOn(value)
                                syncReaderKeepScreenOn()
                            },
                            onInfoPositionChange = { value ->
                                ReaderSetting.saveInfoPosition(value)
                                mChrome.updateInfoPosition(value)
                            },
                            onInfoContentChange = { page, time, progress, chapter ->
                                ReaderSetting.saveInfoShowPage(page)
                                ReaderSetting.saveInfoShowTime(time)
                                ReaderSetting.saveInfoShowProgress(progress)
                                ReaderSetting.saveInfoShowChapter(chapter)
                                mChrome.updateInfoContent(page, time, progress, chapter)
                            },
                            onSettingsDismissed = { showGestureTipView() },
                        )

                        ComicChapterCommentSheet(
                            visible = mCommentVisible,
                            commentTotalCount = mCommentTotalCount,
                            chapterSubtitle = mChrome.subtitle,
                            comments = lazyComments,
                            input = mCommentInput,
                            submitEnabled = !mCommentSubmitting,
                            isRefreshing = mCommentRefreshing,
                            onInputChange = { mCommentInput = it },
                            onSubmit = { submitChapterComment() },
                            onRefresh = { refreshComments(showIndicator = true) },
                            onDismiss = { mCommentVisible = false },
                        )

                        ComicBookmarkSheet(
                            visible = mBookmarkVisible,
                            bookmarks = mBookmarks,
                            loading = mBookmarkLoading,
                            loadFailed = mBookmarkLoadFailed,
                            saving = mBookmarkSaving,
                            onRetry = { loadBookmarks() },
                            onDismiss = { closeBookmarkSheet() },
                            onAddCurrent = { addCurrentComicBookmark() },
                            onPick = { bookmark -> jumpToComicBookmark(bookmark) },
                            onDelete = { bookmark -> deleteComicBookmark(bookmark) },
                        )

                        // 亮度遮罩放在最顶层：复用旧算法 (100 - light) * 190 / 100，不拦截任何触摸
                        val maskAlpha = ((100f - mChrome.brightness.coerceIn(0f, 100f)) * 190f / 100f) / 255f
                        if (maskAlpha > 0f) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = maskAlpha)),
                            )
                        }
                        ReadingBreakBanner(
                            visible = readingSession.breakVisible,
                            onSnooze = readingSession::snoozeBreak,
                            onDismiss = readingSession::dismissBreak,
                        )
                    }
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) = Unit

    override fun initListener() {
        onBackPressedDispatcher.addCallback(this) {
            when {
                mCommentVisible -> mCommentVisible = false
                mBookmarkVisible -> closeBookmarkSheet()
                mChrome.settingsVisible -> mChrome.closeSettings()
                else -> finishActivity()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mComicVm.output { intent ->
                    when (intent) {
                        is BookIntent.GetComicPage -> {
                            intent.mViewState.doOnSuccess {
                                val page = intent.comicpage
                                if (page != null && !mHasShownInitialTip) {
                                    mHasShownInitialTip = true
                                    updateConvertedTitles(page.mComic.mName, page.mChapter.mName)
                                    val count =
                                        page.mChapter.mContents.size
                                            .coerceAtLeast(1)
                                    mChrome.setPage(1, count)
                                    showGestureTipView()
                                }
                            }
                        }
                        is BookIntent.GetComicComment -> {
                            intent.mViewState
                                .doOnError { _, _ -> mCommentRefreshing = false }
                                .doOnSuccess {
                                    mCommentRefreshing = false
                                    mCommentTotalCount = intent.commentResp?.mTotal ?: 0
                                }
                        }
                        is BookIntent.SubmitComment -> {
                            intent.mViewState
                                .doOnLoading { mCommentSubmitting = true }
                                .doOnError { _, _ ->
                                    mCommentSubmitting = false
                                    toast(getString(mangaR.string.mangax_loading_error))
                                }.doOnSuccess {
                                    mCommentSubmitting = false
                                    if (intent.resp?.mCode == 200) {
                                        mCommentInput = ""
                                        successFeedback(getString(R.string.book_comment_success))
                                        refreshComments(showIndicator = false)
                                    } else {
                                        val msg = intent.resp?.mMessage
                                        if (msg.isNullOrEmpty()) {
                                            toast(getString(mangaR.string.mangax_loading_error))
                                        } else {
                                            lifecycleScope.launch {
                                                val converted =
                                                    if (mChineseConvert) {
                                                        MangaXChineseConverter.convert(msg)
                                                    } else {
                                                        msg
                                                    }
                                                toast(converted)
                                            }
                                        }
                                    }
                                }
                        }
                    }
                }
            }
        }
    }

    override fun initData(savedInstanceState: Bundle?) {
        if (mComicVm.mChapterPages.value.isEmpty()) {
            val info =
                runCatching {
                    toTypeEntity<ComicActivityInfo>(intent.getStringExtra(INFO))
                }.getOrNull() ?: return finishActivity(getString(mangaR.string.mangax_loading_error))

            mComicVm.mComicInfo = info
            mComicVm.mChapterNextUuid = info.mChapterNextUuid
            mComicVm.mChapterPrevUuid = info.mChapterPrevUuid
            updateConvertedTitles(info.mTitle, info.mSubTitle)
            // 发起加载前应用本书覆盖模式，避免首帧按全局模式排版后再切换造成初始页错位。
            applyPerComicReaderMode(showTip = false)
            // 书签跨话目标页只在首次加载回调中优先于历史位置生效，消费后清除避免旋转重复跳转。
            val bookmarkTargetPage =
                mPendingBookmarkPage ?: intent.getIntExtra(BOOKMARK_TARGET_PAGE, 0).takeIf { it > 0 }
            mPendingBookmarkPage = bookmarkTargetPage
            // 先读取旧位置，避免本地章节首帧先到、把进度写成第 1 页。
            mComicVm.initComicReader { comic ->
                if (!isDestroyed && !isFinishing) {
                    val targetPage = mPendingBookmarkPage
                    mPendingBookmarkPage = null
                    if (targetPage != null) {
                        intent.removeExtra(BOOKMARK_TARGET_PAGE)
                    }
                    mInitialRestore =
                        targetPage?.let { it to 0 }
                            ?: comic?.let { it.mChapterPagePosition to it.mChapterPagePositionOffset }
                    mComicVm.input(BookIntent.GetComicPage(info.mPathword, info.mChapterCurrentUuid))
                }
            }
        } else {
            val savedUi = mComicVm.uiState.value
            val info = mComicVm.mComicInfo
            // 已有章节重建时同样先应用本书覆盖模式，保证初始页与恢复位置一致。
            applyPerComicReaderMode(showTip = false)
            mActiveChapterId = mComicVm.mCurrentChapterPageKey
            updateConvertedTitles(info.mTitle, info.mSubTitle)
            mInitialRestore = savedUi?.let { it.mCurrentPagePos to it.mCurrentPagePosOffset }
                ?: mComicVm.mReaderComic?.let { it.mChapterPagePosition to it.mChapterPagePositionOffset }
            mHasShownInitialTip = true
            mPendingBookmarkPage = null
            intent.removeExtra(BOOKMARK_TARGET_PAGE)
        }
        intent.removeExtra(ROTATE)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isVolume = code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
        if (
            isVolume &&
            ReaderSetting.mVolumeKeyPage &&
            !mChrome.settingsVisible &&
            !mCommentVisible &&
            !mBookmarkVisible
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                readingSession.onUserInteraction()
                mCanvasActions.turnPage?.invoke(
                    volumePageDirection(code == KeyEvent.KEYCODE_VOLUME_UP, ReaderSetting.mReverseVolumeKeyPage) > 0,
                )
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // 按下与按键由 onUserInteraction 记录，滑动和抬手在此补充，不消费原始事件。
        val action = ev.actionMasked
        if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            readingSession.onUserInteraction()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        readingSession.onUserInteraction()
    }

    override fun onStop() {
        pauseComicImagePrefetches(this)
        mComicVm.flushPosition()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        resumeComicImagePrefetches(this)
        mChrome.updateVolumeKeyPage(ReaderSetting.mVolumeKeyPage)
        mChrome.updateReverseVolumeKeyPage(ReaderSetting.mReverseVolumeKeyPage)
        syncReaderKeepScreenOn()
    }

    override fun onPause() {
        clearReaderKeepScreenOn()
        super.onPause()
    }

    override fun onDestroy() {
        mTipViewVisibilityJob?.cancel()
        mTipViewVisibilityJob = null
        mTitleConvertJob?.cancel()
        mTitleConvertJob = null
        mBookmarkJumpJob?.cancel()
        mBookmarkJumpJob = null
        mBookmarkJumping = false
        super.onDestroy()
    }

    private fun initChromeState() {
        mChrome.setBrightness(ReaderSetting.mLight)
        mChrome.setPage(1, 1)
        // 初始化先应用全局模式，本书覆盖由 initData 读取存储后再应用。
        val mode = ReaderSetting.mReaderMode
        mChrome.updateReadingMode(mode)
        mChrome.updateDeviceDirection(ReaderSetting.mDeviceDirection)
        mChrome.updateAreaRatio(ReaderSetting.mAreaRatio)
        mChrome.updateFirstPageAlone(ReaderSetting.mDisplayFirstPageAlone)
        mChrome.updateReverse(isRightToLeftMode(mode))
        ComicCategories.currentReaderMode = mode
        mChrome.updateReaderTheme(ReaderSetting.mReaderTheme)
        mChrome.updatePrefetchCount(ReaderSetting.mReaderPrefetchCount)
        mChrome.updateArea(ReaderSetting.mReaderArea)
        mChrome.updateAreaAnimation(ReaderSetting.mReaderAreaAnimation)
        mChrome.updateScrollMode(ReaderSetting.mReaderScrollMode)
        mChrome.updateScrollValue(ReaderSetting.mReaderScrollValue)
        mChrome.updateVolumeKeyPage(ReaderSetting.mVolumeKeyPage)
        mChrome.updateReverseVolumeKeyPage(ReaderSetting.mReverseVolumeKeyPage)
        mChrome.updateKeepScreenOn(ReaderSetting.mKeepScreenOn)
        mChrome.updateInfoPosition(ReaderSetting.mInfoPosition)
        mChrome.updateInfoContent(
            ReaderSetting.mInfoShowPage,
            ReaderSetting.mInfoShowTime,
            ReaderSetting.mInfoShowProgress,
            ReaderSetting.mInfoShowChapter,
        )
    }

    private fun handleProgressChanged(
        chapterId: Int,
        pagePos: Int,
        offsetPx: Int,
        percent: Int?,
    ) {
        val reader = mComicVm.mChapterPageMapper[chapterId] ?: return
        mActiveChapterId = chapterId
        mComicVm.mCurrentChapterPageKey = chapterId

        val safePage = pagePos.coerceAtLeast(1)
        val totalPage = reader.mPages.size.coerceAtLeast(1)
        val chapterUuid = reader.mChapterInfo.mChapterUuid
        val chapterChanged = mLastEmittedChapterId != chapterId
        val pageListChanged = chapterUuid != mLastChromeChapterUuid || totalPage != mLastChromeTotalPages

        // 缩略图地址改写与简繁转换只在换章或总页数变化时执行，避免条漫逐像素滚动重复遍历整章
        if (chapterChanged || pageListChanged) {
            mLastChromeChapterUuid = chapterUuid
            mChrome.setPages(
                chapterUuid,
                reader.mPages.map { resolveComicThumbnailUrl(it.mImageUrl) },
            )
            updateConvertedTitles(reader.mComicName, reader.mChapterInfo.mChapterName)
        }

        if (chapterChanged || safePage != mLastChromePage || totalPage != mLastChromeTotalPages) {
            mLastChromePage = safePage
            mLastChromeTotalPages = totalPage
            mChrome.updateInfoValues(
                page = safePage,
                total = totalPage,
                chapterIndex = reader.mChapterInfo.mChapterIndex,
                chapterCount = reader.mChapterInfo.mChapterCount,
            )
            mChrome.setPage(safePage, totalPage)
        }

        // 百分比随页内滚动连续变化，独立于页码更新，去重统一由控件层负责。
        if (percent != null) {
            mChrome.updateInfoPercent(percent)
        }

        if (chapterChanged) {
            mLastEmittedChapterId = chapterId
            // 只同步实际展示的章节，首章、离线阅读和连续翻章共用这个入口。
            mComicVm.syncReadProgressToServer(mComicVm.mPathword, chapterUuid)
            readingSession.show("comic:${reader.mComicUuid}:$chapterUuid")
            val info = reader.mChapterInfo
            ReadingJournal.record(
                MangaXChapterEntity(
                    mAccount = mComicVm.readerAccount,
                    mBookName = reader.mComicName,
                    mBookUuid = reader.mComicUuid,
                    mPathWord = mComicVm.mPathword.takeIf { it.isNotBlank() },
                    mChapterType = BookType.COMIC,
                    mChapterName = info.mChapterName,
                    mChapterCurrentUuid = info.mChapterUuid,
                    mChapterNextUuid = info.mNextUUID,
                    mChapterPrevUuid = info.mPrevUUID,
                ),
            )
        }

        val prevUi = mComicVm.uiState.value
        if (
            prevUi == null ||
            prevUi.mReaderMode != mChrome.readingMode ||
            prevUi.mChapterID != chapterId ||
            prevUi.mTotalPages != totalPage ||
            prevUi.mCurrentPagePos != safePage ||
            prevUi.mCurrentPagePosOffset != offsetPx
        ) {
            mComicVm.updateUiState(
                ReaderUiState(
                    mReaderMode = mChrome.readingMode,
                    mReaderContent = reader,
                    mChapterID = chapterId,
                    mTotalPages = totalPage,
                    mCurrentPagePos = safePage,
                    mCurrentPagePosOffset = offsetPx,
                ),
            )
        }
        mComicVm.tryUpdateReaderComicInfo(
            safePage,
            offsetPx,
            chapterId,
            reader.mChapterInfo,
        ) { updatedInfo ->
            intent.putExtra(INFO, toJson(updatedInfo))
        }
    }

    private fun updateConvertedTitles(
        comicName: String?,
        chapterName: String?,
    ) {
        val rawTitle = comicName.orEmpty()
        val rawSubtitle = chapterName.orEmpty()
        val source = rawTitle to rawSubtitle
        if (mLastTitleSource == source) return
        mLastTitleSource = source
        mTitleConvertJob?.cancel()
        if (mChineseConvert) {
            mTitleConvertJob =
                lifecycleScope.launch {
                    val t = MangaXChineseConverter.convert(rawTitle)
                    val s = MangaXChineseConverter.convert(rawSubtitle)
                    mChrome.setTitle(t, s)
                }
        } else {
            mChrome.setTitle(rawTitle, rawSubtitle)
        }
    }

    private fun openCommentSheet() {
        if (mChrome.visible) {
            mChrome.hide()
            syncSystemBars()
        }
        if (mCommentFlow == null || mCommentChapterUuid != mComicVm.mCurrentChapterUuid) {
            refreshComments(showIndicator = false)
        }
        mCommentVisible = true
    }

    private var mCommentChapterUuid: String = ""

    private fun refreshComments(showIndicator: Boolean) {
        mCommentChapterUuid = mComicVm.mCurrentChapterUuid
        if (showIndicator) mCommentRefreshing = true
        mComicVm.mComicCommentFlowPage = null
        mComicVm.input(BookIntent.GetComicComment(mCommentChapterUuid))
        mCommentFlow = mComicVm.mComicCommentFlowPage
    }

    private fun submitChapterComment() {
        val text = mCommentInput
        when {
            MangaXPreferencesConfig.mCopyToken.isEmpty() -> {
                toast(getString(mangaR.string.mangax_token_error_relogin))
            }
            text.isEmpty() || text.isAllWhiteSpace() -> {
                toast(getString(R.string.book_comment_edit_not_empty))
            }
            text.length > 200 -> {
                toast(getString(R.string.book_comment_edit_length_invalid))
            }
            else -> {
                mComicVm.input(BookIntent.SubmitComment(mComicVm.mCurrentChapterUuid, text))
            }
        }
    }

    private fun toggleChrome() {
        if (mChrome.visible) mChrome.hide() else mChrome.show()
        syncSystemBars()
    }

    private fun syncSystemBars(isDark: Boolean = isReaderDark()) {
        mWindowInsetsCompat.isAppearanceLightStatusBars = !isDark
        mWindowInsetsCompat.isAppearanceLightNavigationBars = !isDark
        if (mChrome.visible) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            mWindowInsetsCompat.show(WindowInsetsCompat.Type.systemBars())
        } else {
            immersionFullScreen(mWindowInsetsCompat)
        }
    }

    private fun isReaderDark(): Boolean =
        when (mChrome.readerTheme) {
            ReaderSetting.THEME_LIGHT -> false
            ReaderSetting.THEME_DARK -> true
            else -> MangaXThemeExt.isDarkMode()
        }

    private fun applyBrightness(value: Int) {
        val light = value.coerceIn(0, 100)
        ReaderSetting.saveLight(light)
        mChrome.setBrightness(light)
    }

    private fun pickReadingMode(mode: Int) {
        if (!isValidReaderMode(mode)) return
        val key = mPerComicModeKey
        if (mPerComicModeRemember == true && key != null) {
            if (mode == mChrome.readingMode) return
            // 开启本书记忆后只更新本书覆盖，不改动 ReaderSetting.mReaderMode 全局值。
            savePerComicReaderMode(key, mode)
            applyReaderMode(mode, showTip = true)
            return
        }
        if (mode == ReaderSetting.mReaderMode) return
        ReaderSetting.saveReaderMode(mode)
        applyReaderMode(mode, showTip = true)
    }

    private fun pickPerComicRemember(remember: Boolean) {
        val key = mPerComicModeKey
        if (key == null) {
            mPerComicModeRemember = null
            return
        }
        if (remember) {
            // 当前生效值直接从控件层读取，开启时以它保存本书覆盖。
            val currentMode = mChrome.readingMode
            if (!isValidReaderMode(currentMode)) return
            // 开启时把当前生效模式保存为本书覆盖，全局设置保持不变。
            savePerComicReaderMode(key, currentMode)
            mPerComicModeRemember = true
        } else {
            // 关闭时删除覆盖并立即恢复全局模式，随后切换重新走原全局逻辑。
            clearPerComicReaderMode(key)
            mPerComicModeRemember = false
            val globalMode = ReaderSetting.mReaderMode
            val changed = mChrome.readingMode != globalMode
            applyReaderMode(globalMode, showTip = changed)
        }
    }

    private fun applyPerComicReaderMode(showTip: Boolean) {
        val info = mComicVm.mComicInfo
        // ViewModel 的 pathword 与 info 一致，仅在缺少 uuid 时作为备用作品标识。
        val key = perComicReaderModeKey(mComicVm.readerAccount, info.mComicUuid, mComicVm.mPathword)
        mPerComicModeKey = key
        val override = key?.let(::readPerComicReaderMode)
        mPerComicModeRemember = if (key == null) null else override != null
        val mode = resolveReaderMode(override, ReaderSetting.mReaderMode)
        applyReaderMode(mode, showTip = showTip)
    }

    private fun applyReaderMode(
        mode: Int,
        showTip: Boolean,
    ) {
        mChrome.updateReadingMode(mode)
        mChrome.updateReverse(isRightToLeftMode(mode))
        ComicCategories.currentReaderMode = mode
        if (showTip) showGestureTipView()
    }

    private fun pickFirstPageAlone(value: Boolean) {
        ReaderSetting.saveDisplayFirstPageAlone(value)
        mChrome.updateFirstPageAlone(value)
    }

    private fun pickReaderTheme(value: Int) {
        if (value == ReaderSetting.mReaderTheme) return
        ReaderSetting.saveReaderTheme(value)
        mChrome.updateReaderTheme(value)
    }

    private fun pickDeviceDirection(direction: Int) {
        ReaderSetting.saveDeviceDirection(direction)
        mChrome.updateDeviceDirection(direction)
        if (BaseWindowSize.isLargeScreen(this)) return
        val target = orientationOf(direction)
        if (requestedOrientation == target) return
        intent.putExtra(ROTATE, true)
        requestedOrientation = target
    }

    private fun orientationOf(direction: Int): Int =
        when (direction) {
            ReaderSetting.DEVICE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            ReaderSetting.DEVICE_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

    private fun isRightToLeftMode(mode: Int): Boolean =
        mode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL ||
            mode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL

    private fun showGestureTipView() {
        mTipViewVisibilityJob?.cancel()
        if (mChrome.area == ComicCategories.CLOSE) {
            mGestureTipVisible = false
            mTipViewVisibilityJob = null
            return
        }
        mGestureTipVisible = true
        mTipViewVisibilityJob =
            lifecycleScope.launch {
                delay(2000)
                mGestureTipVisible = false
                mTipViewVisibilityJob = null
            }
    }

    private fun bookmarkAccountSnapshot(): ComicBookmarkAccountSnapshot =
        ComicBookmarkAccountSnapshot(
            readerAccount = mComicVm.readerAccount,
            copyName = MangaXPreferencesConfig.mCopyName,
        )

    /** 仅在主线程调用：快照内账号一致且与当前阅读器、偏好账号都未变化。 */
    private fun isBookmarkAccountReady(snapshot: ComicBookmarkAccountSnapshot): Boolean =
        snapshot.isSameMatchedAccount(bookmarkAccountSnapshot())

    private fun currentComicBookmarkStorageKey(): String? {
        val info = mComicVm.mComicInfo
        return comicBookmarkStorageKey(mComicVm.readerAccount, info.mComicUuid, mComicVm.mPathword)
    }

    private fun clearBookmarksOnAccountChanged() {
        mBookmarks = emptyList()
        mBookmarkLoadedKey = null
        mBookmarkLoadedSnapshot = null
        mBookmarkLoadFailed = true
    }

    private fun isBookmarkLoaded(bookmark: ComicBookmark): Boolean = mBookmarks.any { it.sameLocation(bookmark) }

    private fun isBookmarkLoadedState(
        key: String,
        snapshot: ComicBookmarkAccountSnapshot,
    ): Boolean =
        snapshot.isMatched &&
            mBookmarkLoadedKey == key &&
            mBookmarkLoadedSnapshot?.isSameMatchedAccount(snapshot) == true

    private fun cancelBookmarkJump() {
        mBookmarkJumpJob?.cancel()
        mBookmarkJumpJob = null
        mBookmarkJumping = false
    }

    private fun openBookmarkSheet() {
        val snapshot = bookmarkAccountSnapshot()
        if (!isBookmarkAccountReady(snapshot)) {
            // 账号不一致时不展示旧列表，避免展示或写入其它账号的书签。
            cancelBookmarkJump()
            clearBookmarksOnAccountChanged()
            mBookmarkVisible = false
            toast(getString(R.string.book_bookmarks_load_failed))
            return
        }
        if (mChrome.visible) {
            mChrome.hide()
            syncSystemBars()
        }
        cancelBookmarkJump()
        mBookmarkVisible = true
        loadBookmarks(snapshot)
    }

    private fun closeBookmarkSheet() {
        if (!mBookmarkVisible) return
        mBookmarkVisible = false
        cancelBookmarkJump()
    }

    /** 仅在打开列表时按需读取，避免翻页回调触碰本地存储。 */
    private fun loadBookmarks() {
        loadBookmarks(bookmarkAccountSnapshot())
    }

    private fun loadBookmarks(snapshot: ComicBookmarkAccountSnapshot) {
        if (mBookmarkLoading || mBookmarkSaving) return
        if (!isBookmarkAccountReady(snapshot)) {
            clearBookmarksOnAccountChanged()
            if (mBookmarkVisible) toast(getString(R.string.book_bookmarks_load_failed))
            return
        }
        val key = currentComicBookmarkStorageKey()
        if (key == null) {
            clearBookmarksOnAccountChanged()
            if (mBookmarkVisible) toast(getString(R.string.book_bookmarks_load_failed))
            return
        }
        mBookmarkLoading = true
        mBookmarkLoadFailed = false
        lifecycleScope.launch {
            try {
                val result =
                    withContext(Dispatchers.IO) {
                        ComicBookmarkStorage.load(key)
                    }
                // 回到主线程后再校验账号，期间切换账号则丢弃结果并清空旧列表。
                if (!isBookmarkAccountReady(snapshot)) {
                    clearBookmarksOnAccountChanged()
                    toast(getString(R.string.book_bookmarks_load_failed))
                    return@launch
                }
                when (result) {
                    is ComicBookmarkLoadResult.Success -> {
                        mBookmarks = result.bookmarks
                        mBookmarkLoadedKey = key
                        mBookmarkLoadedSnapshot = snapshot
                        mBookmarkLoadFailed = false
                    }
                    ComicBookmarkLoadResult.Corrupted, ComicBookmarkLoadResult.Failed -> {
                        clearBookmarksOnAccountChanged()
                        toast(getString(R.string.book_bookmarks_load_failed))
                    }
                }
            } finally {
                mBookmarkLoading = false
            }
        }
    }

    /** 只在用户点击添加时读取当前章节与页码，并核对章节和有效页范围。 */
    private fun captureCurrentComicBookmark(): ComicBookmark? {
        val reader = mComicVm.mChapterPageMapper[mActiveChapterId] ?: return null
        val chapterInfo = reader.mChapterInfo
        val chapterUuid = chapterInfo.mChapterUuid
        val page = mLastChromePage
        if (chapterUuid.isBlank() || page < 1) return null
        if (mLastChromeChapterUuid != chapterUuid) return null
        val pageCount = reader.mPages.size
        if (pageCount <= 0 || page > pageCount) return null
        return ComicBookmark(
            chapterUuid = chapterUuid,
            chapterName = chapterInfo.mChapterName.orEmpty(),
            page = page,
            createdAt = System.currentTimeMillis(),
            nextUuid = chapterInfo.mNextUUID.orEmpty(),
            prevUuid = chapterInfo.mPrevUUID.orEmpty(),
        )
    }

    private fun addCurrentComicBookmark() {
        if (mBookmarkLoading || mBookmarkSaving) return
        val bookmark = captureCurrentComicBookmark()
        if (bookmark == null) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        mutateComicBookmarks(ComicBookmarkMutation.Add(bookmark))
    }

    private fun deleteComicBookmark(bookmark: ComicBookmark) {
        if (mBookmarkLoading || mBookmarkSaving) return
        mutateComicBookmarks(ComicBookmarkMutation.Delete(bookmark))
    }

    private fun ComicBookmarkMutation.failureMessageRes(): Int =
        when (this) {
            is ComicBookmarkMutation.Add -> R.string.book_bookmarks_save_failed
            is ComicBookmarkMutation.Delete -> R.string.book_bookmarks_delete_failed
        }

    /**
     * 增删书签统一修改入口：主线程校验账号与已加载列表归属，
     * 后台锁内重新读取、解码、写回，回主线程再校验账号后统一处理结果与提示。
     */
    private fun mutateComicBookmarks(mutation: ComicBookmarkMutation) {
        if (mBookmarkLoading || mBookmarkSaving) return
        val snapshot = bookmarkAccountSnapshot()
        if (!isBookmarkAccountReady(snapshot)) {
            clearBookmarksOnAccountChanged()
            toast(getString(mutation.failureMessageRes()))
            return
        }
        val key = currentComicBookmarkStorageKey()
        // 账号或作品切换后不沿用旧列表，避免把书签写入另一账号或作品。
        if (key == null || !isBookmarkLoadedState(key, snapshot)) {
            toast(getString(mutation.failureMessageRes()))
            return
        }
        if (mutation is ComicBookmarkMutation.Delete && !isBookmarkLoaded(mutation.bookmark)) {
            toast(getString(mutation.failureMessageRes()))
            return
        }
        mBookmarkSaving = true
        lifecycleScope.launch {
            try {
                val result =
                    withContext(Dispatchers.IO) {
                        ComicBookmarkStorage.mutate(key, snapshot, mutation)
                    }
                // 后台写回期间账号可能变化，回主线程再次确认后再更新界面与提示。
                if (!isBookmarkAccountReady(snapshot)) {
                    clearBookmarksOnAccountChanged()
                    toast(getString(mutation.failureMessageRes()))
                    return@launch
                }
                applyComicBookmarkMutationResult(key, snapshot, mutation, result)
            } finally {
                mBookmarkSaving = false
            }
        }
    }

    private fun applyComicBookmarkMutationResult(
        key: String,
        snapshot: ComicBookmarkAccountSnapshot,
        mutation: ComicBookmarkMutation,
        result: ComicBookmarkWriteResult,
    ) {
        when (result) {
            is ComicBookmarkWriteResult.Added -> {
                mBookmarks = result.bookmarks
                mBookmarkLoadedKey = key
                mBookmarkLoadedSnapshot = snapshot
                mBookmarkLoadFailed = false
                successFeedback(getString(R.string.book_bookmarks_added))
            }
            ComicBookmarkWriteResult.Duplicate ->
                toast(getString(R.string.book_bookmarks_duplicate))
            is ComicBookmarkWriteResult.Deleted -> {
                mBookmarks = result.bookmarks
                mBookmarkLoadedKey = key
                mBookmarkLoadedSnapshot = snapshot
                mBookmarkLoadFailed = false
                successFeedback(getString(R.string.book_bookmarks_deleted))
            }
            ComicBookmarkWriteResult.Corrupted -> {
                mBookmarkLoadFailed = true
                toast(getString(mutation.failureMessageRes()))
            }
            ComicBookmarkWriteResult.AccountChanged -> {
                clearBookmarksOnAccountChanged()
                toast(getString(mutation.failureMessageRes()))
            }
            ComicBookmarkWriteResult.Failed ->
                toast(getString(mutation.failureMessageRes()))
        }
    }

    private fun jumpToComicBookmark(bookmark: ComicBookmark) {
        if (!mBookmarkVisible || mBookmarkJumping) return
        if (!bookmark.hasValidLocation()) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        val snapshot = bookmarkAccountSnapshot()
        if (!isBookmarkAccountReady(snapshot)) {
            clearBookmarksOnAccountChanged()
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        if (!isBookmarkLoaded(bookmark)) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        val key = currentComicBookmarkStorageKey()
        if (key == null || !isBookmarkLoadedState(key, snapshot)) {
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        val activeReader = mComicVm.mChapterPageMapper[mActiveChapterId]
        val activeChapterUuid =
            activeReader?.mChapterInfo?.mChapterUuid ?: mComicVm.mCurrentChapterUuid
        if (bookmark.chapterUuid == activeChapterUuid) {
            val plan =
                planSameChapterComicBookmarkJump(
                    bookmark = bookmark,
                    activeChapterUuid = activeChapterUuid,
                    activePageCount = activeReader?.mPages?.size,
                    seekAvailable = mCanvasActions.seekToPage != null,
                )
            handleSameChapterComicBookmarkJumpPlan(plan, snapshot)
            return
        }
        val info = mComicVm.mComicInfo
        if (!info.offlineOnly) {
            // 在线与离线跨话共用同一套 plan 处理，避免重复分支。
            handleCrossChapterComicBookmarkJumpPlan(
                plan = planCrossChapterComicBookmarkJump(bookmark, info),
                bookmark = bookmark,
                snapshot = snapshot,
            )
            return
        }
        val bookUuid = info.mComicUuid.ifBlank { info.mPathword }
        if (bookUuid.isBlank()) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        startOfflineCrossChapterBookmarkJump(bookmark, info, bookUuid, snapshot)
    }

    private fun handleSameChapterComicBookmarkJumpPlan(
        plan: ComicBookmarkJumpPlan,
        snapshot: ComicBookmarkAccountSnapshot,
    ) {
        when (plan) {
            is ComicBookmarkJumpPlan.SeekCurrent -> {
                if (!isBookmarkAccountReady(snapshot)) {
                    clearBookmarksOnAccountChanged()
                    toast(getString(R.string.book_bookmarks_jump_failed))
                    return
                }
                val seek = mCanvasActions.seekToPage
                if (seek == null) {
                    toast(getString(R.string.book_bookmarks_position_not_ready))
                } else {
                    mBookmarkJumping = true
                    closeBookmarkSheet()
                    seek(mActiveChapterId, plan.page)
                }
            }
            ComicBookmarkJumpPlan.PositionNotReady ->
                toast(getString(R.string.book_bookmarks_position_not_ready))
            ComicBookmarkJumpPlan.InvalidLocation ->
                toast(getString(R.string.book_bookmarks_invalid_location))
            is ComicBookmarkJumpPlan.OpenChapter -> Unit
        }
    }

    private fun handleCrossChapterComicBookmarkJumpPlan(
        plan: ComicBookmarkJumpPlan,
        bookmark: ComicBookmark,
        snapshot: ComicBookmarkAccountSnapshot,
    ) {
        when (plan) {
            is ComicBookmarkJumpPlan.OpenChapter ->
                launchComicBookmarkTarget(plan.info, plan.targetPage, bookmark, snapshot)
            ComicBookmarkJumpPlan.InvalidLocation ->
                toast(getString(R.string.book_bookmarks_invalid_location))
            ComicBookmarkJumpPlan.PositionNotReady ->
                toast(getString(R.string.book_bookmarks_position_not_ready))
            is ComicBookmarkJumpPlan.SeekCurrent -> Unit
        }
    }

    private fun startOfflineCrossChapterBookmarkJump(
        bookmark: ComicBookmark,
        info: ComicActivityInfo,
        bookUuid: String,
        snapshot: ComicBookmarkAccountSnapshot,
    ) {
        mBookmarkJumping = true
        val job =
            lifecycleScope.launch {
                try {
                    val localPageCount =
                        try {
                            withContext(Dispatchers.IO) {
                                ComicDownloadStore
                                    .localPagePaths(
                                        this@ComicActivity,
                                        bookUuid,
                                        bookmark.chapterUuid,
                                    ).size
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    if (isFinishing || isDestroyed) return@launch
                    // 关闭面板或重新打开后旧任务不得再自动跳页。
                    if (!mBookmarkVisible || mBookmarkJumpJob !== coroutineContext[Job]) return@launch
                    if (!isBookmarkAccountReady(snapshot)) {
                        clearBookmarksOnAccountChanged()
                        toast(getString(R.string.book_bookmarks_jump_failed))
                        return@launch
                    }
                    if (!isBookmarkLoaded(bookmark)) {
                        toast(getString(R.string.book_bookmarks_invalid_location))
                        return@launch
                    }
                    if (localPageCount == null) {
                        toast(getString(R.string.book_bookmarks_jump_failed))
                        return@launch
                    }
                    val plan = planCrossChapterComicBookmarkJump(bookmark, info, localPageCount)
                    // 交给统一处理入口前解除当前任务占用，避免成功关闭面板时取消自身。
                    mBookmarkJumpJob = null
                    handleCrossChapterComicBookmarkJumpPlan(plan, bookmark, snapshot)
                } finally {
                    val self = coroutineContext[Job]
                    if (mBookmarkJumpJob == null || mBookmarkJumpJob === self) {
                        mBookmarkJumpJob = null
                        mBookmarkJumping = false
                    }
                }
            }
        if (mBookmarkJumping) mBookmarkJumpJob = job
    }

    private fun launchComicBookmarkTarget(
        info: ComicActivityInfo,
        targetPage: Int,
        bookmark: ComicBookmark,
        snapshot: ComicBookmarkAccountSnapshot,
    ) {
        if (isFinishing || isDestroyed) return
        if (!mBookmarkVisible) return
        if (!isBookmarkAccountReady(snapshot)) {
            clearBookmarksOnAccountChanged()
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        if (!isBookmarkLoaded(bookmark)) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        val payload = runCatching { toJson(info) }.getOrNull()
        if (payload == null) {
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        val targetIntent =
            Intent(this, ComicActivity::class.java)
                .putExtra(INFO, payload)
                .putExtra(BOOKMARK_TARGET_PAGE, targetPage)
        val started = runCatching { startActivity(targetIntent) }.isSuccess
        if (!started) {
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        closeBookmarkSheet()
        // 跨话启动成功后结束旧阅读器，避免返回栈持续累积。
        finish()
    }

    @Suppress("DEPRECATION")
    private fun finishActivity(message: String? = null) {
        message?.let { toast(it) }
        finish()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }
}
