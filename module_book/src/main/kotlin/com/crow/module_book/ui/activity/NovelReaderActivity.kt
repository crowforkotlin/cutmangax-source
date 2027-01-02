package com.crow.module_book.ui.activity

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.activity.BaseActivityImpl
import com.crow.base.ui.compose.SuccessFeedbackHost
import com.crow.base.ui.compose.successFeedback
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeHost
import com.crow.module_book.R
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.reader.novel.NovelAppearance
import com.crow.module_book.reader.novel.NovelBodySearchHit
import com.crow.module_book.reader.novel.NovelBookmark
import com.crow.module_book.reader.novel.NovelBookmarkJumpStatus
import com.crow.module_book.reader.novel.NovelBookmarkSheet
import com.crow.module_book.reader.novel.NovelChapterSheet
import com.crow.module_book.reader.novel.NovelLocation
import com.crow.module_book.reader.novel.NovelPalette
import com.crow.module_book.reader.novel.NovelReaderScreen
import com.crow.module_book.reader.novel.NovelRestore
import com.crow.module_book.reader.novel.NovelReturnSource
import com.crow.module_book.reader.novel.NovelSeekTarget
import com.crow.module_book.reader.novel.NovelSettingsSheet
import com.crow.module_book.reader.novel.NovelTypography
import com.crow.module_book.reader.novel.NovelVolumeJump
import com.crow.module_book.reader.novel.acceptNovelSettledChapter
import com.crow.module_book.reader.novel.addNovelBookmark
import com.crow.module_book.reader.novel.checkNovelBookmarkJump
import com.crow.module_book.reader.novel.consumeNovelReturnSource
import com.crow.module_book.reader.novel.createNovelBookmark
import com.crow.module_book.reader.novel.isNovelJumpSamePlace
import com.crow.module_book.reader.novel.loadNovelBookmarks
import com.crow.module_book.reader.novel.matchesNovelReturnSource
import com.crow.module_book.reader.novel.normalizeNovelJumpProgress
import com.crow.module_book.reader.novel.novelAutoParagraphSpacing
import com.crow.module_book.reader.novel.novelBodyParagraphs
import com.crow.module_book.reader.novel.novelBookmarkExcerpt
import com.crow.module_book.reader.novel.novelBookmarkStorageKey
import com.crow.module_book.reader.novel.novelChapterStart
import com.crow.module_book.reader.novel.novelChapterStep
import com.crow.module_book.reader.novel.novelReturnOrigin
import com.crow.module_book.reader.novel.novelSeekProgress
import com.crow.module_book.reader.novel.novelVolumePageTurnJump
import com.crow.module_book.reader.novel.removeNovelBookmark
import com.crow.module_book.reader.novel.resolveNovelJumpProgress
import com.crow.module_book.reader.novel.resolveNovelReturnSourceAfterRender
import com.crow.module_book.reader.novel.resolveNovelVolumePageTurnProgress
import com.crow.module_book.reader.novel.reversesNovelVolumeTurn
import com.crow.module_book.reader.novel.saveNovelBookmarks
import com.crow.module_book.reader.novel.scrollByDistance
import com.crow.module_book.reader.novel.updateNovelReturnSource
import com.crow.module_book.reader.volumePageDirection
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingBreakBanner
import com.crow.module_book.ui.helper.ReadingJournal
import com.crow.module_book.ui.helper.ReadingSession
import com.crow.module_book.ui.helper.ReadingSync
import com.crow.module_book.ui.helper.clearReaderKeepScreenOn
import com.crow.module_book.ui.helper.syncReaderKeepScreenOn
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromJsonElement
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 小说阅读器。
 *
 * 整屏 Compose：正文、工具栏、目录、设置页都在一棵组合树里，所以改字号/字体/背景时
 * 只重组、不重建 Activity、不重新请求正文，滚动位置由 `LazyListState` 自己保持。
 *
 * 数据侧与旧实现一致：一个「卷」= 一个 txt 文件，目录接口给出每卷的行区间，
 * 进入时先读本地缓存（离线可读），未命中才下载并在首次阅读后落盘。
 */
class NovelReaderActivity : BaseActivityImpl() {
    private val readerAccount = MangaXPreferencesConfig.mCopyName
    private val readingSession =
        ReadingSession(
            account = readerAccount,
            breakIntervalMinutes = { ReaderSetting.mNovelBreakReminderMinutes },
            breakRevision = { ReaderSetting.mNovelBreakReminderRevision },
        )
    private var bookUuid = ""
    private var volumeName = ""
    private var recorded = false
    private var fromCache = false
    private val offlineOnly get() = intent.getBooleanExtra(EXTRA_OFFLINE_ONLY, false)

    /** 序列化卷信息写入缓存；与 baseJson 一致地忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson =
        kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val mVm by viewModel<BookViewModel>()

    private var mPathWord: String = ""
    private var mBookName: String = ""
    private var mVolumeId by mutableStateOf("")
    private var mVolumeIds by mutableStateOf<List<String>>(emptyList())
    private var mVolumeNames by mutableStateOf<List<String>>(emptyList())
    private var mInitialIndex: Int = 0

    /** Plain HTTP for the volume text file; the API client cannot reach CDN hosts. */
    private val textFetcher by lazy { ComicDownloader(applicationContext) }

    /** 下一卷预取只保留一个内存候选，网络/读盘在 IO，状态回调均回到主线程。 */
    private val nextVolumePrefetcher by lazy {
        NovelNextVolumePrefetcher(
            scope = lifecycleScope,
            isAccountCurrent = { accountMatches() },
            fetchCatalogue = { pathword, volumeId ->
                val response = mVm.getBackgroundNovelVolume(pathword, volumeId).toDataNullable()
                if (response != null && response.mCode == 200) response.mResults.volume else null
            },
            fetchText = { address -> textFetcher.fetchTextBounded(address) },
            hasCachedText = { pathword, volumeId ->
                NovelDownloadStore.hasCachedText(applicationContext, pathword, volumeId)
            },
            canUseNetwork = { isNonMeteredNetwork() },
            hasMemoryHeadroom = { hasPrefetchMemoryHeadroom() },
        )
    }

    /** 仅在 Activity 处于前台时允许下一卷预取；退后台立即取消释放。 */
    private var prefetchForeground = false

    // ---- Compose 状态 ----
    private var mChapters by mutableStateOf<List<ChapterSlice>>(emptyList())
    private var mCurrentIndex by mutableIntStateOf(0)
    private var mLoading by mutableStateOf(true)
    private var mLoadJob: Job? = null

    /** 当前协程正在加载的目标；与 mPendingTarget 一起决定连续翻卷的递进基准。 */
    private var mLoadTarget: String? = null

    /** 仅保留最后一次待切目标；单槽覆盖避免连续请求形成无限队列。 */
    private var mPendingTarget: String? = null

    /** 协程代次：取消旧加载后旧协程的收尾不得清理新请求状态。 */
    private var mLoadGeneration = 0

    private var mSettingsVisible by mutableStateOf(false)
    private var mChaptersVisible by mutableStateOf(false)
    private var mBookmarksVisible by mutableStateOf(false)
    private var mBookmarks by mutableStateOf<List<NovelBookmark>>(emptyList())
    private var mBookmarkLoading by mutableStateOf(false)
    private var mBookmarkLoadFailed by mutableStateOf(false)
    private var mBookmarkSaving by mutableStateOf(false)
    private var mBookmarkLoadedKey: String? = null
    private val mBookmarkIoMutex = Mutex()
    private var mBookmarkJumpGuard: NovelBookmarkJumpGuard? = null
    private var mFontId by mutableStateOf(ReaderSetting.mNovelFontId)
    private var mFontSize by mutableIntStateOf(ReaderSetting.mNovelFontSize)
    private var mBackground by mutableIntStateOf(ReaderSetting.mNovelBackground)
    private var mReaderTheme by mutableIntStateOf(ReaderSetting.mNovelTheme)
    private var mLineHeight by mutableIntStateOf(ReaderSetting.mNovelLineHeight)
    private var mParagraphSpacing by mutableIntStateOf(ReaderSetting.mNovelParagraphSpacing)
    private var mSidePadding by mutableIntStateOf(ReaderSetting.mNovelSidePadding)
    private var mFirstLineIndent by mutableStateOf(ReaderSetting.mNovelFirstLineIndent)
    private var mAutoFormat by mutableStateOf(ReaderSetting.mNovelAutoFormat)
    private var mJustify by mutableStateOf(ReaderSetting.mNovelJustify)
    private var mBackgroundUri by mutableStateOf(ReaderSetting.mNovelBackgroundUri)
    private var mBackgroundDim by mutableIntStateOf(ReaderSetting.mNovelBackgroundDim)
    private var mTapPage by mutableStateOf(ReaderSetting.mNovelTapPage)
    private var mTapZones by mutableStateOf(ReaderSetting.mNovelTapZones)
    private var mVolumeKeyPage by mutableStateOf(ReaderSetting.mNovelVolumeKeyPage)
    private var mReverseVolumeKeyPage by mutableStateOf(ReaderSetting.mNovelReverseVolumeKeyPage)
    private var mKeepScreenOn by mutableStateOf(ReaderSetting.mKeepScreenOn)
    private var mPageLines by mutableIntStateOf(ReaderSetting.mNovelPageLines)
    private var mPaged by mutableStateOf(ReaderSetting.mNovelPaged)
    private var mDualColumn by mutableStateOf(ReaderSetting.mNovelDualColumn)
    private var mDualHalfPage by mutableStateOf(ReaderSetting.mNovelDualHalfPage)

    /** 滚动模式自动阅读运行态；默认关闭，仅由轻量面板显式开启，生命周期与覆盖层可直接停止。 */
    private var mAutoScrollRunning by mutableStateOf(false)

    private var mBackgroundCustom by mutableIntStateOf(ReaderSetting.mNovelBackgroundCustom)
    private var mTextColor by mutableIntStateOf(ReaderSetting.mNovelTextColor)

    /** 视口高度：Compose 侧测量后回填。 */
    private var mViewportHeight: Int = 0

    /** 逐页模式下由正文组件注册的翻页动作；音量键复用同一条路径。 */
    private var mPagedKeyHandler: ((Int) -> Unit)? = null

    /** 翻页像素距离：按整屏或按行数算好后由 Compose 侧回填，音量键共用。 */
    private var mScrollDistance: Float = 0f

    /** 待恢复的段内位置，由首帧的 LazyListState 消费一次。 */
    private var mPendingRestore by mutableStateOf<NovelProgressStore.Progress?>(null)
    private var mConsumedRestore: NovelProgressStore.Progress? = null

    /** 最近一次稳定落位后的统一位置；切换阅读模式时用它跨模式恢复。 */
    private var mCurrentLocation: NovelLocation? = null

    /** 最近一次实际落位的进度快照，返回来源直接取内存，不等待异步落盘或重组。 */
    private var mLastSettledSource: NovelReturnSource? = null

    /** 当前阅读会话唯一的返回点；跳转前记录来源，成功消费后清空。 */
    private var mReturnSource by mutableStateOf<NovelReturnSource?>(null)

    /** 在切/待切卷跳转携带的恢复请求，只有目标卷匹配且未被取消时才应用。 */
    private var mActiveJump: NovelVolumeJump? = null
    private var mPendingJump: NovelVolumeJump? = null

    private data class ChapterSlice(
        val mName: String,
        val mParagraphs: List<String>,
    )

    private data class NovelBookmarkJumpGuard(
        val volumeId: String,
        val progress: NovelProgressStore.Progress,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        // 进程重建时把已保存的当前卷 id 写回 intent，确保视图初始化读到切换后的卷
        savedInstanceState?.getString(EXTRA_VOLUME_ID)?.takeIf { it.isNotBlank() }?.let { savedVolumeId ->
            intent.putExtra(EXTRA_VOLUME_ID, savedVolumeId)
        }
        // 主题要在 super.onCreate（内部 setContentView）之前定下来
        ReaderSetting.sync()
        MangaXThemeHost.applyTo(this)
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(readingSession)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // 保存当前正在阅读的卷 id，供进程重建后恢复
        outState.putString(EXTRA_VOLUME_ID, mVolumeId)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        mDualColumn = ReaderSetting.mNovelDualColumn
        mDualHalfPage = ReaderSetting.mNovelDualHalfPage
        mVolumeKeyPage = ReaderSetting.mNovelVolumeKeyPage
        mReverseVolumeKeyPage = ReaderSetting.mNovelReverseVolumeKeyPage
        mAutoFormat = ReaderSetting.mNovelAutoFormat
        syncReaderKeepScreenOn()
        prefetchForeground = true
        refreshNextVolumePrefetch()
    }

    override fun onPause() {
        stopAutoScroll()
        prefetchForeground = false
        nextVolumePrefetcher.onTargetChanged()
        clearReaderKeepScreenOn()
        super.onPause()
    }

    override fun onStop() {
        stopAutoScroll()
        super.onStop()
    }

    override fun getView(): View {
        mPathWord = intent.getStringExtra(EXTRA_PATH_WORD).orEmpty()
        mBookName = intent.getStringExtra(EXTRA_BOOK_NAME).orEmpty()
        bookUuid = intent.getStringExtra(EXTRA_BOOK_UUID).orEmpty().ifBlank { intent.getStringExtra("novel_book_uuid").orEmpty() }
        mVolumeId = intent.getStringExtra(EXTRA_VOLUME_ID).orEmpty()
        // 卷列表与卷名由平行数组随 intent 传入，空列表场景留待后续处理
        mVolumeIds = intent.getStringArrayListExtra(EXTRA_VOLUME_IDS).orEmpty()
        mVolumeNames = intent.getStringArrayListExtra(EXTRA_VOLUME_NAMES).orEmpty()
        mInitialIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0)
        mFontId = ReaderSetting.mNovelFontId
        mFontSize = ReaderSetting.mNovelFontSize
        mBackground = ReaderSetting.mNovelBackground
        mReaderTheme = ReaderSetting.mNovelTheme
        mLineHeight = ReaderSetting.mNovelLineHeight
        mParagraphSpacing = ReaderSetting.mNovelParagraphSpacing
        mSidePadding = ReaderSetting.mNovelSidePadding
        mFirstLineIndent = ReaderSetting.mNovelFirstLineIndent
        mAutoFormat = ReaderSetting.mNovelAutoFormat
        mJustify = ReaderSetting.mNovelJustify
        mBackgroundUri = ReaderSetting.mNovelBackgroundUri
        mBackgroundDim = ReaderSetting.mNovelBackgroundDim
        mTapPage = ReaderSetting.mNovelTapPage
        mTapZones = ReaderSetting.mNovelTapZones
        mVolumeKeyPage = ReaderSetting.mNovelVolumeKeyPage
        mReverseVolumeKeyPage = ReaderSetting.mNovelReverseVolumeKeyPage
        mKeepScreenOn = ReaderSetting.mKeepScreenOn
        mPageLines = ReaderSetting.mNovelPageLines
        mPaged = ReaderSetting.mNovelPaged
        mDualColumn = ReaderSetting.mNovelDualColumn
        mDualHalfPage = ReaderSetting.mNovelDualHalfPage
        mBackgroundCustom = ReaderSetting.mNovelBackgroundCustom
        mTextColor = ReaderSetting.mNovelTextColor

        return ComposeView(this).apply {
            setContent {
                val darkTheme =
                    when (mReaderTheme) {
                        ReaderSetting.THEME_LIGHT -> false
                        ReaderSetting.THEME_DARK -> true
                        else -> isSystemDark()
                    }
                MangaXTheme(darkTheme = darkTheme) {
                    // 背景色/文字色都由「背景」设置决定，且文字色按背景亮度选深浅，
                    // 所以浅底不会出现白字
                    val backgroundColor = NovelAppearance.backgroundColor(mBackground, mBackgroundCustom)
                    val textColor = NovelAppearance.textColor(mBackground, mBackgroundCustom, mTextColor)
                    val fontFamily =
                        remember(mFontId) {
                            MangaXFontProvider.fontFamilyOf(
                                this@NovelReaderActivity,
                                MangaXFontCatalog.findOrSystem(mFontId),
                            )
                        }
                    val covered = mSettingsVisible || mChaptersVisible || mBookmarksVisible || mLoading || mChapters.isEmpty()
                    SideEffect { readingSession.setCovered(covered) }
                    val chapter = mChapters.getOrNull(mCurrentIndex)
                    val scope = rememberCoroutineScope()
                    // 章节名与正文搜索段落引用只在章节列表变化时重建，直接持有原段落列表不复制正文
                    val (chapterNames, bodySearchParagraphs) =
                        remember(mChapters) {
                            val chapters = mChapters
                            val names = ArrayList<String>(chapters.size)
                            val paragraphs = ArrayList<List<String>>(chapters.size)
                            chapters.forEach { item ->
                                names.add(item.mName)
                                paragraphs.add(item.mParagraphs)
                            }
                            names to paragraphs
                        }
                    val volumeIndex = mVolumeIds.indexOf(mVolumeId)
                    val hasPrevVolume = volumeIndex > 0
                    val hasNextVolume = volumeIndex >= 0 && volumeIndex < mVolumeIds.lastIndex

                    Surface(modifier = Modifier.fillMaxSize()) {
                        SuccessFeedbackHost()
                        // 卷切换后重建正文子树，让滚动位置与逐页状态随新卷重新创建
                        key(mVolumeId) {
                            val volumeId = mVolumeId
                            val displayedRestore = mPendingRestore?.takeIf { it.chapterIndex == mCurrentIndex }
                            val listState =
                                androidx.compose.foundation.lazy
                                    .rememberLazyListState()
                            // 逐页窗口按章节下标取已有正文列表引用，用于后台预分页与跨章滚动，不复制整本书
                            val chapterParagraphs =
                                remember(mChapters) {
                                    val chapters = mChapters
                                    val provider: (Int) -> List<String> = { index ->
                                        chapters.getOrNull(index)?.mParagraphs.orEmpty()
                                    }
                                    provider
                                }

                            // 把「翻一屏」的滚动入口交给 Activity：音量键在 dispatchKeyEvent 里
                            // 只负责翻译方向，真正的滚动要拿 Compose 的 LazyListState
                            androidx.compose.runtime.LaunchedEffect(listState, mViewportHeight) {
                                mKeyScroll = { direction ->
                                    if (volumeId == mVolumeId) {
                                        scope.launch { scrollByDistance(listState, mScrollDistance, direction) }
                                    }
                                }
                            }

                            NovelReaderScreen(
                                bookName = mBookName,
                                chapterTitle = chapter?.mName.orEmpty(),
                                chapterIndex = mCurrentIndex,
                                chapterCount = mChapters.size,
                                paragraphs = chapter?.mParagraphs.orEmpty(),
                                loading = mLoading,
                                onRetry = { load() },
                                tapZones = mTapZones,
                                typography =
                                    NovelTypography(
                                        fontFamily = fontFamily,
                                        fontSize = mFontSize,
                                        lineHeightPercent = mLineHeight,
                                        paragraphSpacing = if (mAutoFormat) novelAutoParagraphSpacing(mFontSize) else mParagraphSpacing,
                                        sidePadding = mSidePadding,
                                        firstLineIndent = mAutoFormat || mFirstLineIndent,
                                        justify = mJustify,
                                    ),
                                palette =
                                    NovelPalette(
                                        background = backgroundColor,
                                        text = textColor,
                                        imageUri = mBackgroundUri,
                                        imageDim = mBackgroundDim,
                                    ),
                                isNight = darkTheme,
                                tapToPage = mTapPage,
                                pageLines = mPageLines,
                                paged = mPaged,
                                initialPage = 0,
                                dualColumn = mDualColumn,
                                dualHalfPage = mDualHalfPage,
                                // 相邻章正文由回调按需提供，用于后台预分页与跨章滚动窗口
                                paragraphsFor = chapterParagraphs,
                                // 顶栏逐页滑动时按章节下标查询标题，不复制整份章节列表
                                chapterTitleFor = { index -> mChapters.getOrNull(index)?.mName.orEmpty() },
                                // 旧卷子树迟到的注册或回调不能覆盖当前卷状态
                                onRegisterKeyHandler = { handler ->
                                    if (volumeId == mVolumeId) mPagedKeyHandler = handler
                                },
                                onBack = { finish() },
                                onPrevChapter = { if (volumeId == mVolumeId) move(-1) },
                                onNextChapter = { if (volumeId == mVolumeId) move(1) },
                                hasPrevVolume = hasPrevVolume,
                                hasNextVolume = hasNextVolume,
                                // 按钮进入章首，正文反向翻页进入上一章末尾。
                                onPrevChapterButton = { if (volumeId == mVolumeId) move(-1, pageTurn = false) },
                                onNextChapterButton = { if (volumeId == mVolumeId) move(1, pageTurn = false) },
                                // 进度拖动条松手后走统一入口；旧卷回调不得改动当前卷
                                onSeek = { target ->
                                    if (volumeId == mVolumeId) seekTo(target)
                                },
                                returnOriginalAvailable =
                                    mReturnSource != null && accountMatches(),
                                onReturnOriginal = {
                                    if (volumeId == mVolumeId) returnToOriginal()
                                },
                                onOpenChapters = {
                                    if (volumeId == mVolumeId) {
                                        stopAutoScroll()
                                        mChaptersVisible = true
                                    }
                                },
                                onSelectedBookmark = { location, selected ->
                                    if (volumeId == mVolumeId) addBookmarkFromSelection(location, selected)
                                },
                                onOpenBookmarks = {
                                    if (volumeId == mVolumeId) {
                                        stopAutoScroll()
                                        openBookmarks()
                                    }
                                },
                                onOpenSettings = {
                                    if (volumeId == mVolumeId) {
                                        stopAutoScroll()
                                        mSettingsVisible = true
                                    }
                                },
                                onToggleNight = {
                                    if (volumeId == mVolumeId) {
                                        mReaderTheme = toggleNight(mReaderTheme, darkTheme)
                                    }
                                },
                                onViewportHeightChanged = {
                                    if (volumeId == mVolumeId) mViewportHeight = it
                                },
                                onScrollDistanceChanged = {
                                    if (volumeId == mVolumeId) mScrollDistance = it
                                },
                                // 章内位置由正文组件在落位后统一处理；恢复请求消费前不落盘
                                restore =
                                    displayedRestore?.let { buildRestore(it) },
                                onRestoreConsumed = {
                                    if (volumeId == mVolumeId && accountMatches() &&
                                        displayedRestore != null && mPendingRestore === displayedRestore
                                    ) {
                                        mConsumedRestore = displayedRestore
                                    }
                                },
                                onPositionSettled = settled@{ position ->
                                    // 旧卷迟到的落位回调不得写入当前卷
                                    if (volumeId != mVolumeId || !accountMatches()) return@settled
                                    // 恢复期间与正文未就绪时不落盘；正文组件也会抑制中间态
                                    if (mChapters.isEmpty() || (mLoading && mConsumedRestore == null)) {
                                        return@settled
                                    }
                                    val chapter = position.location.chapterIndex
                                    if (chapter !in mChapters.indices) return@settled
                                    // 恢复消费与落位回调分开到达，旧章不能抢先覆盖新目标。
                                    if (!acceptNovelSettledChapter(chapter, mPendingRestore, mConsumedRestore)) {
                                        return@settled
                                    }
                                    mPendingRestore = null
                                    mConsumedRestore = null
                                    if (chapter != mCurrentIndex) mCurrentIndex = chapter
                                    mCurrentLocation = position.location
                                    readingSession.show("novel:$mPathWord:$volumeId:$chapter")
                                    val progress =
                                        NovelProgressStore.Progress(
                                            chapterIndex = chapter,
                                            index = position.legacyIndex,
                                            offset = position.legacyOffset,
                                            mode = currentMode(),
                                            location = position.location,
                                        )
                                    mLastSettledSource = NovelReturnSource(mVolumeId, progress)
                                    NovelProgressStore.save(
                                        mPathWord,
                                        mVolumeId,
                                        progress,
                                        account = readerAccount,
                                    )
                                    recordVisibleVolume()
                                    evaluateNextVolumePrefetch(progress)
                                },
                                listState = listState,
                                timedPageAllowed = !covered && !readingSession.breakVisible,
                                autoScrollRunning = mAutoScrollRunning,
                                onAutoScrollRunningChange = { running ->
                                    if (volumeId == mVolumeId) mAutoScrollRunning = running
                                },
                                onAutoScrollInteraction = {
                                    if (volumeId == mVolumeId) readingSession.onUserInteraction()
                                },
                            )
                        }

                        NovelChapterSheet(
                            visible = mChaptersVisible,
                            chapters = chapterNames,
                            currentIndex = mCurrentIndex,
                            volumeNames = mVolumeNames,
                            volumeIndex = volumeIndex,
                            chapterParagraphs = bodySearchParagraphs,
                            volumeId = mVolumeId,
                            loading = mLoading,
                            onDismiss = { mChaptersVisible = false },
                            onPick = { index ->
                                val target = index.coerceIn(0, mChapters.lastIndex.coerceAtLeast(0))
                                if (target != mCurrentIndex) {
                                    jumpTo(mVolumeId, startProgress(target), recordReturn = true)
                                } else {
                                    // 选回当前章保留位置，同时撤销尚未完成的换卷。
                                    load(mVolumeId)
                                }
                            },
                            onBodyHitPick = { targetVolumeId, hit ->
                                jumpToBodySearchHit(targetVolumeId, hit)
                            },
                            onVolumePick = { index ->
                                val targetId = mVolumeIds.getOrNull(index)
                                // 目录指定卷优先：包含选回当前卷，由 load 取消在切/待切目标，不能按当前卷直接吞掉
                                if (targetId != null) {
                                    mChaptersVisible = false
                                    if (targetId == mVolumeId) {
                                        // 选回当前卷只用于撤销在切/待切目标，属于原地操作，不覆盖来源
                                        load(targetId)
                                    } else {
                                        jumpTo(targetId, startProgress(0), recordReturn = true)
                                    }
                                }
                            },
                        )

                        NovelBookmarkSheet(
                            visible = mBookmarksVisible,
                            bookmarks = mBookmarks,
                            loading = mBookmarkLoading,
                            loadFailed = mBookmarkLoadFailed,
                            saving = mBookmarkSaving,
                            onRetry = { loadBookmarks() },
                            onDismiss = { mBookmarksVisible = false },
                            onAddCurrent = { addBookmarkAtCurrent() },
                            onPick = { bookmark -> jumpToBookmark(bookmark) },
                            onDelete = { bookmark -> deleteBookmark(bookmark) },
                        )

                        NovelSettingsSheet(
                            visible = mSettingsVisible,
                            fontId = mFontId,
                            fontSize = mFontSize,
                            background = mBackground,
                            readerTheme = mReaderTheme,
                            lineHeight = mLineHeight,
                            paragraphSpacing = mParagraphSpacing,
                            sidePadding = mSidePadding,
                            firstLineIndent = mFirstLineIndent,
                            autoFormat = mAutoFormat,
                            justify = mJustify,
                            backgroundUri = mBackgroundUri,
                            backgroundDim = mBackgroundDim,
                            tapPage = mTapPage,
                            tapZones = mTapZones,
                            onTapZonesChange = { value ->
                                ReaderSetting.saveNovelTapZones(value)
                                mTapZones = value
                            },
                            volumeKeyPage = mVolumeKeyPage,
                            reverseVolumeKeyPage = mReverseVolumeKeyPage,
                            keepScreenOn = mKeepScreenOn,
                            pageLines = mPageLines,
                            paged = mPaged,
                            backgroundCustom = mBackgroundCustom,
                            textColor = mTextColor,
                            onDismiss = { mSettingsVisible = false },
                            onFontIdChange = { value ->
                                ReaderSetting.saveNovelFontId(value)
                                mFontId = value
                            },
                            onFontSizeChange = { value ->
                                ReaderSetting.saveNovelFontSize(value)
                                mFontSize = ReaderSetting.mNovelFontSize
                            },
                            onBackgroundChange = { value ->
                                ReaderSetting.saveNovelBackground(value)
                                mBackground = value
                            },
                            onReaderThemeChange = { value ->
                                ReaderSetting.saveNovelTheme(value)
                                mReaderTheme = value
                            },
                            onLineHeightChange = { value ->
                                ReaderSetting.saveNovelLineHeight(value)
                                mLineHeight = ReaderSetting.mNovelLineHeight
                            },
                            onParagraphSpacingChange = { value ->
                                ReaderSetting.saveNovelParagraphSpacing(value)
                                mParagraphSpacing = ReaderSetting.mNovelParagraphSpacing
                            },
                            onSidePaddingChange = { value ->
                                ReaderSetting.saveNovelSidePadding(value)
                                mSidePadding = ReaderSetting.mNovelSidePadding
                            },
                            onFirstLineIndentChange = { value ->
                                ReaderSetting.saveNovelFirstLineIndent(value)
                                mFirstLineIndent = value
                            },
                            onAutoFormatChange = { value ->
                                ReaderSetting.saveNovelAutoFormat(value)
                                mAutoFormat = value
                            },
                            onJustifyChange = { value ->
                                ReaderSetting.saveNovelJustify(value)
                                mJustify = value
                            },
                            onBackgroundUriChange = { value ->
                                ReaderSetting.saveNovelBackgroundUri(value)
                                mBackgroundUri = value
                            },
                            onBackgroundDimChange = { value ->
                                ReaderSetting.saveNovelBackgroundDim(value)
                                mBackgroundDim = ReaderSetting.mNovelBackgroundDim
                            },
                            onTapPageChange = { value ->
                                ReaderSetting.saveNovelTapPage(value)
                                mTapPage = value
                            },
                            onVolumeKeyPageChange = { value ->
                                ReaderSetting.saveNovelVolumeKeyPage(value)
                                mVolumeKeyPage = value
                            },
                            onReverseVolumeKeyPageChange = { value ->
                                ReaderSetting.saveNovelReverseVolumeKeyPage(value)
                                mReverseVolumeKeyPage = value
                            },
                            onKeepScreenOnChange = { value ->
                                ReaderSetting.saveKeepScreenOn(value)
                                mKeepScreenOn = value
                                syncReaderKeepScreenOn()
                            },
                            onPageLinesChange = { value ->
                                ReaderSetting.saveNovelPageLines(value)
                                mPageLines = ReaderSetting.mNovelPageLines
                                mPaged = ReaderSetting.mNovelPaged
                                mDualColumn = ReaderSetting.mNovelDualColumn
                                mDualHalfPage = ReaderSetting.mNovelDualHalfPage
                            },
                            onPagedChange = { value ->
                                if (value != mPaged) {
                                    ReaderSetting.saveNovelPaged(value)
                                    val pending = mPendingRestore
                                    val location = mCurrentLocation ?: NovelLocation(mCurrentIndex, 0, 0)
                                    mPaged = value
                                    // 旧模式注册的翻页处理器立即失效，新模式组合后再注册新的
                                    mPagedKeyHandler = null
                                    // 切换滚动/逐页时按统一位置恢复，避免把旧模式的页号/条目下标当新位置
                                    val restore =
                                        pending ?: NovelProgressStore.Progress(
                                            chapterIndex = mCurrentIndex,
                                            index = 0,
                                            offset = 0,
                                            mode =
                                                if (value) {
                                                    NovelProgressStore.MODE_PAGED
                                                } else {
                                                    NovelProgressStore.MODE_SCROLL
                                                },
                                            location = location,
                                        )
                                    commitPosition(mCurrentIndex, restore, location, cancelSwitch = false)
                                }
                            },
                            dualColumn = mDualColumn,
                            dualHalfPage = mDualHalfPage,
                            onDualHalfPageChange = { value ->
                                ReaderSetting.saveNovelDualHalfPage(value)
                                mDualHalfPage = value
                            },
                            onDualColumnChange = { value ->
                                ReaderSetting.saveNovelDualColumn(value)
                                mDualColumn = value
                            },
                            onBackgroundCustomChange = { value ->
                                ReaderSetting.saveNovelBackgroundCustom(value)
                                mBackgroundCustom = value
                            },
                            onTextColorChange = { value ->
                                ReaderSetting.saveNovelTextColor(value)
                                mTextColor = value
                            },
                        )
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

    override fun initData(savedInstanceState: Bundle?) {
        load()
        // 卷列表为空时从本地缓存恢复卷 id 与卷名；已有列表保持 intent 传入值
        if (mVolumeIds.isEmpty()) {
            lifecycleScope.launch {
                val pairs =
                    try {
                        withContext(Dispatchers.IO) {
                            NovelDownloadStore
                                .listBookVolumeMetas(this@NovelReaderActivity, mPathWord, includeReadCache = true)
                                .mapNotNull { meta ->
                                    runCatching { volumeJson.decodeFromString(Volume.serializer(), meta) }.getOrNull()
                                }.sortedBy { it.index }
                                .mapNotNull { volume ->
                                    val id = volume.id.orEmpty()
                                    if (id.isBlank()) {
                                        null
                                    } else {
                                        id to volume.name.orEmpty().ifBlank { id }
                                    }
                                }
                                // 只按 id 去重，保留排序后的首个卷名；同名不同 id 的卷各自保留
                                .distinctBy { it.first }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList<Pair<String, String>>()
                    }
                // 回到主线程后仅当包含当前卷才替换，两个数组取自同一份 pairs
                if (pairs.any { it.first == mVolumeId }) {
                    mVolumeIds = pairs.map { it.first }
                    mVolumeNames = pairs.map { it.second }
                    nextVolumePrefetcher.onTargetChanged()
                    refreshNextVolumePrefetch()
                }
                // 缓存恢复后再拉取一次在线目录；离线、空路径或页面结束时跳过，失败保留已有缓存
                if (offlineOnly || mPathWord.isBlank() || isFinishing || isDestroyed) return@launch
                val remotePairs =
                    try {
                        val response = mVm.getVolumesOnce(mPathWord).toDataNullable()
                        if (response == null || response.mCode != 200) {
                            null
                        } else {
                            withContext(Dispatchers.Default) {
                                val directory =
                                    volumeJson.decodeFromJsonElement(
                                        NovelChapterResp.serializer(),
                                        response.mResults,
                                    )
                                selectNovelVolumeDirectory(directory, mVolumeId, pairs)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                // 旧响应不能覆盖已经切换的卷，页面结束时也不再更新目录
                if (remotePairs != null && !isFinishing && !isDestroyed && remotePairs.any { it.first == mVolumeId }) {
                    mVolumeIds = remotePairs.map { it.first }
                    mVolumeNames = remotePairs.map { it.second }
                    nextVolumePrefetcher.onTargetChanged()
                    refreshNextVolumePrefetch()
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) = Unit

    override fun initListener() = Unit

    /**
     * 音量键翻页。
     *
     * 只在开关打开且工具栏没被设置页挡住时接管；ACTION_UP 一起吃，避免系统响"音量已到顶"。
     * 滚动动作交给 Compose 的 LazyListState，所以这里只是把按键转成一次"翻一屏"。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isVolume = code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
        val canTurn = if (mPaged) mPagedKeyHandler != null else mScrollDistance > 0f
        if (isVolume &&
            mVolumeKeyPage &&
            !mLoading &&
            !mSettingsVisible &&
            !mChaptersVisible &&
            !mBookmarksVisible &&
            canTurn
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                readingSession.onUserInteraction()
                stopAutoScroll()
                val direction = volumePageDirection(code == KeyEvent.KEYCODE_VOLUME_UP, mReverseVolumeKeyPage)
                if (mPaged) {
                    // 直接调用：翻页动画必须跑在组合作用域里，那里才有 MonotonicFrameClock
                    mPagedKeyHandler?.invoke(direction)
                } else {
                    mKeyScroll?.invoke(direction)
                }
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

    /** 由 Compose 侧注册的滚动入口；Activity 只负责把按键翻译成方向。 */
    private var mKeyScroll: ((Int) -> Unit)? = null

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** 系统确认当前网络非计费且可用，避免在计费连接上后台消耗流量。 */
    private fun isNonMeteredNetwork(): Boolean {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun hasPrefetchMemoryHeadroom(): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return hasNovelPrefetchMemoryHeadroom(info.availMem, info.totalMem, info.lowMemory)
    }

    /** 回到前台或目录更新后按最近一次稳定落位重算预取边界。 */
    private fun refreshNextVolumePrefetch() {
        if (!prefetchForeground) return
        val progress =
            mLastSettledSource
                ?.takeIf { it.volumeId == mVolumeId && mPendingRestore == null && !mLoading }
                ?.progress ?: return
        evaluateNextVolumePrefetch(progress)
    }

    /** 汇总前台落位信号，交给纯策略判断是否开始或取消下一卷预取。 */
    private fun evaluateNextVolumePrefetch(progress: NovelProgressStore.Progress) {
        val chapterCount = mChapters.size
        val singleChapterTail =
            chapterCount == 1 &&
                isNovelSingleChapterTail(
                    paragraphCount = mChapters.firstOrNull()?.mParagraphs?.size ?: 0,
                    paragraphIndex = progress.location?.paragraphIndex,
                    legacyIndex = progress.index,
                    paged = progress.mode == NovelProgressStore.MODE_PAGED,
                )
        nextVolumePrefetcher.evaluate(
            NovelPrefetchRequest(
                account = readerAccount,
                pathword = mPathWord,
                volumeId = mVolumeId,
                volumeIds = mVolumeIds,
                chapterIndex = progress.chapterIndex,
                chapterCount = chapterCount,
                singleChapterTail = singleChapterTail,
                foreground = prefetchForeground,
                offlineOnly = offlineOnly,
                busy =
                    mLoading ||
                        mLoadJob?.isActive == true ||
                        mLoadTarget != null ||
                        mPendingTarget != null,
            ),
        )
    }

    /** 夜间快捷按钮：跟随系统时按当前实际明暗取反，已明确指定时直接切换。 */
    private fun toggleNight(
        theme: Int,
        currentDark: Boolean,
    ): Int =
        when {
            theme == ReaderSetting.THEME_FOLLOW ->
                if (currentDark) ReaderSetting.THEME_LIGHT else ReaderSetting.THEME_DARK
            currentDark -> ReaderSetting.THEME_LIGHT
            else -> ReaderSetting.THEME_DARK
        }

    /** 停止自动阅读但保留当前位置；需要继续时只能由用户再次显式开启。 */
    private fun stopAutoScroll() {
        if (mAutoScrollRunning) mAutoScrollRunning = false
    }

    /** 只有正文真正落在屏幕上才登记历史，打开失败或中途退出都不覆盖上一次记录。 */
    private fun recordVisibleVolume() {
        if (recorded) return
        recorded = true
        if (!offlineOnly) {
            if (fromCache) mVm.syncNovelReadProgress(mPathWord, mVolumeId) else ReadingSync.supersedeNovel(mPathWord)
        }
        if (bookUuid.isBlank()) return
        val index = mVolumeIds.indexOf(mVolumeId)
        ReadingJournal.record(
            MangaXChapterEntity(
                mAccount = readerAccount,
                mBookUuid = bookUuid,
                mPathWord = mPathWord,
                mBookName = mBookName,
                mChapterType = BookType.NOVEL,
                mChapterName = volumeName,
                mChapterCurrentUuid = mVolumeId,
                mChapterNextUuid = if (index >= 0) mVolumeIds.getOrNull(index + 1) else intent.getStringExtra(EXTRA_NEXT),
                mChapterPrevUuid = if (index >= 0) mVolumeIds.getOrNull(index - 1) else intent.getStringExtra(EXTRA_PREV),
            ),
        )
    }

    private fun load(
        targetId: String = mVolumeId,
        jump: NovelVolumeJump? = null,
    ) {
        if (!accountMatches()) {
            if (mLoadJob?.isActive == true) cancelVolumeLoad() else mLoading = false
            return
        }
        stopAutoScroll()
        val action =
            decideNovelVolumeLoadAction(
                targetId = targetId,
                currentVolumeId = mVolumeId,
                activeTargetId = mLoadTarget,
                pendingTargetId = mPendingTarget,
                currentReadable = mChapters.isNotEmpty(),
            )
        when (action) {
            NovelVolumeLoadAction.IGNORE -> {
                if (targetId.isBlank() && mLoadJob?.isActive != true) {
                    mLoading = false
                } else if (targetId == mLoadTarget) {
                    mActiveJump = jump
                } else if (targetId == mPendingTarget) {
                    mPendingJump = jump
                }
            }
            NovelVolumeLoadAction.CLEAR_PENDING -> {
                // 目录选中正在加载的目标时撤销其后的待切目标，让在切目标继续完成
                mPendingTarget = null
                mPendingJump = null
                if (targetId == mLoadTarget) mActiveJump = jump
            }
            NovelVolumeLoadAction.CANCEL_SWITCH -> cancelVolumeLoad()
            NovelVolumeLoadAction.CANCEL_AND_LOAD -> {
                cancelVolumeLoad()
                startVolumeLoad(targetId, jump)
            }
            NovelVolumeLoadAction.LOAD_NOW -> startVolumeLoad(targetId, jump)
            NovelVolumeLoadAction.QUEUE_PENDING -> {
                if (mLoadJob?.isActive == true) {
                    nextVolumePrefetcher.onLoadTarget(targetId)
                    // 单槽覆盖，只保留最后目标，避免连续换卷堆积请求
                    mPendingTarget = targetId
                    mPendingJump = jump?.takeIf { it.volumeId == targetId }
                } else {
                    cancelVolumeLoad()
                    startVolumeLoad(targetId, jump)
                }
            }
        }
    }

    /** 仅保留一个加载协程，按最新待切目标串行加载；新目标会覆盖旧待切目标并丢弃旧在切结果。 */
    private fun startVolumeLoad(
        targetId: String,
        jump: NovelVolumeJump? = null,
    ) {
        nextVolumePrefetcher.onLoadTarget(targetId)
        if (mLoadJob?.isActive == true) {
            mPendingTarget = targetId
            mPendingJump = jump?.takeIf { it.volumeId == targetId }
            return
        }
        mPendingTarget = targetId
        mPendingJump = jump?.takeIf { it.volumeId == targetId }
        mLoadTarget = null
        mActiveJump = null
        val generation = ++mLoadGeneration
        val job =
            lifecycleScope.launch(start = CoroutineStart.LAZY) {
                try {
                    while (true) {
                        val target = mPendingTarget ?: break
                        val targetJump = mPendingJump
                        mPendingTarget = null
                        mPendingJump = null
                        mLoadTarget = target
                        mActiveJump = targetJump?.takeIf { it.volumeId == target }
                        mLoading = true
                        val loaded =
                            try {
                                readVolume(target)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                trace("load failed: ${failure.javaClass.simpleName}")
                                false
                            }
                        // 已被更新目标取代时静默跳过，失败只在没有后续目标时提示并保留可读卷
                        if (!loaded && accountMatches() && mPendingTarget == null && mChapters.isNotEmpty()) {
                            toast(getString(R.string.book_novel_load_failed))
                        }
                    }
                } finally {
                    // 只有当前代次负责收尾，防止被取消的旧协程清理新请求的加载状态
                    if (generation == mLoadGeneration) {
                        mLoadTarget = null
                        mPendingTarget = null
                        mPendingJump = null
                        mActiveJump = null
                        mBookmarkJumpGuard = null
                        mLoading = false
                        mLoadJob = null
                    }
                }
            }
        mLoadJob = job
        job.start()
    }

    /** 取消在切/待切目标并清空状态，避免取消后遗留 loading 或旧目标。 */
    private fun cancelVolumeLoad() {
        nextVolumePrefetcher.onLoadTarget(null)
        mConsumedRestore = null
        mLoadGeneration++
        val previous = mLoadJob
        mLoadJob = null
        mLoadTarget = null
        mPendingTarget = null
        mPendingJump = null
        mActiveJump = null
        mBookmarkJumpGuard = null
        mLoading = false
        previous?.cancel()
    }

    /** 连续翻卷以最新待切目标优先，其次在切目标，最后才是当前已落位卷。 */
    private fun adjacentVolumeId(delta: Int): String? =
        resolveAdjacentNovelVolumeId(
            volumeIds = mVolumeIds,
            currentVolumeId = mVolumeId,
            activeTargetId = mLoadTarget,
            pendingTargetId = mPendingTarget,
            delta = delta,
        )

    /** 取消优先抛出，被新目标覆盖时返回 true，让串行协程跳过旧结果继续加载最后目标。 */
    private suspend fun isVolumeLoadStale(targetId: String): Boolean {
        currentCoroutineContext().ensureActive()
        if (!accountMatches() || isNovelVolumeLoadSuperseded(targetId, mPendingTarget)) return true
        val jump = mActiveJump
        return jump != null &&
            jump.volumeId == targetId &&
            jump.consumeReturn &&
            !matchesNovelReturnSource(mReturnSource, targetId, jump.progress)
    }

    private suspend fun readVolume(targetId: String): Boolean {
        if (isVolumeLoadStale(targetId)) return false
        if (bookUuid.isBlank()) {
            bookUuid =
                withContext(Dispatchers.IO) {
                    val raw = NovelDownloadStore.readInfo(this@NovelReaderActivity, mPathWord) ?: return@withContext ""
                    val parsed = runCatching { volumeJson.decodeFromString(NovelInfoResp.serializer(), raw) }.getOrNull()
                    parsed?.mNovel?.mUuid.orEmpty()
                }
        }
        if (isVolumeLoadStale(targetId)) return false
        val (cachedText, cachedVolume) =
            withContext(Dispatchers.IO) {
                val text = NovelDownloadStore.readText(this@NovelReaderActivity, mPathWord, targetId)?.takeIf { it.isNotBlank() }
                val meta =
                    text?.let {
                        NovelDownloadStore
                            .readMeta(this@NovelReaderActivity, mPathWord, targetId)
                            ?.let { raw -> runCatching { volumeJson.decodeFromString(Volume.serializer(), raw) }.getOrNull() }
                    }
                text to meta
            }
        if (isVolumeLoadStale(targetId)) return false
        if (cachedText != null && cachedVolume != null && cachedVolume.contents.isNotEmpty()) {
            if (renderVolume(cachedVolume, cachedText, targetId, cached = true)) return true
            if (isVolumeLoadStale(targetId)) return false
        }
        if (offlineOnly) return false
        if (isVolumeLoadStale(targetId)) return false
        // 本地缓存未命中才消费内存候选；命中按缓存路径渲染，不重复请求也不覆盖本机下载。
        val prefetched =
            nextVolumePrefetcher.consume(
                account = readerAccount,
                pathword = mPathWord,
                volumeId = targetId,
                offlineOnly = offlineOnly,
                accountCurrent = accountMatches(),
                localCachePresent = cachedText != null,
            )
        if (isVolumeLoadStale(targetId)) return false
        if (prefetched != null) {
            if (renderVolume(prefetched.volume, prefetched.text, targetId, cached = true)) return true
            if (isVolumeLoadStale(targetId)) return false
        }
        val response = mVm.getCatalogueOnce(mPathWord, targetId).toDataNullable()
        if (isVolumeLoadStale(targetId)) return false
        if (response == null) return false
        if (response.mCode != 200) return false
        val volume = response.mResults.volume ?: return false
        val text =
            cachedText?.takeIf { cachedVolume == null } ?: run {
                val address = volume.txtAddr?.takeIf { it.isNotBlank() } ?: return false
                val fetched = textFetcher.fetchTextResult(address).first?.takeIf { it.isNotBlank() }
                if (isVolumeLoadStale(targetId)) return false
                fetched ?: return false
            }
        if (isVolumeLoadStale(targetId)) return false
        return renderVolume(volume, text, targetId, cached = false)
    }

    private suspend fun renderVolume(
        volume: Volume,
        text: String,
        targetId: String,
        cached: Boolean,
    ): Boolean {
        if (isVolumeLoadStale(targetId)) return false
        val chapters =
            withContext(Dispatchers.Default) {
                val lines = text.split('\n')
                volume.contents.mapNotNull { entry ->
                    val start = (entry.startLines ?: 0).coerceIn(0, lines.size)
                    val end = entry.endLines.coerceIn(start, lines.size)
                    val body = novelBodyParagraphs(lines, start, end)
                    if (body.isEmpty()) null else ChapterSlice(entry.name.trim(), body)
                }
            }
        if (isVolumeLoadStale(targetId)) return false
        val bookmarkGuard = mBookmarkJumpGuard
        if (bookmarkGuard != null) {
            val guardJump = mActiveJump
            val guardMatches =
                guardJump != null &&
                    guardJump.volumeId == targetId &&
                    targetId == bookmarkGuard.volumeId &&
                    guardJump.progress == bookmarkGuard.progress
            if (guardMatches) {
                // 章节为空时保留校验标记，让后续网络重试继续校验；已有正文才判定位置有效
                if (chapters.isNotEmpty()) {
                    mBookmarkJumpGuard = null
                    val location = bookmarkGuard.progress.location
                    val paragraphs = location?.let { chapters.getOrNull(it.chapterIndex)?.mParagraphs }
                    val locationValid =
                        location != null &&
                            location.chapterIndex == bookmarkGuard.progress.chapterIndex &&
                            paragraphs != null &&
                            location.validIn(paragraphs) != null
                    if (!locationValid) {
                        toast(getString(R.string.book_bookmarks_invalid_location))
                        // 返回 true 终止本次加载链，避免继续缓存/网络重试后误落到旧字段
                        return true
                    }
                }
            } else if (targetId == bookmarkGuard.volumeId) {
                mBookmarkJumpGuard = null
            }
        }
        if (chapters.isEmpty() || !accountMatches()) return false
        if (!cached) {
            // 写入失败不影响已经拿到的正文，错误的目录或空章节也不能污染已有缓存。
            withContext(Dispatchers.IO) {
                try {
                    NovelDownloadStore.save(
                        context = this@NovelReaderActivity,
                        pathword = mPathWord,
                        volumeId = targetId,
                        text = text,
                        meta = volumeJson.encodeToString(Volume.serializer(), volume),
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    trace("cache failed: ${failure.javaClass.simpleName}")
                }
            }
            if (isVolumeLoadStale(targetId)) return false
        }
        if (!accountMatches()) return false
        if (bookUuid.isBlank()) bookUuid = volume.bookId.orEmpty()
        val index = mVolumeIds.indexOf(targetId)
        volumeName =
            volume.name.ifBlank {
                mVolumeNames.getOrNull(index) ?: intent.getStringExtra(EXTRA_VOLUME_NAME).orEmpty()
            }
        fromCache = cached
        recorded = false
        val switching = targetId != mVolumeId
        if (switching) {
            mPagedKeyHandler = null
            mKeyScroll = null
            mVolumeId = targetId
            mInitialIndex = 0
            intent.putExtra(EXTRA_VOLUME_ID, targetId)
            intent.putExtra(EXTRA_CHAPTER_INDEX, 0)
        }
        nextVolumePrefetcher.onTargetChanged()
        // 翻页目标依赖新卷的实际章节数，等正文就绪再解析，手动选卷仍从卷首开始。
        val jump = mActiveJump
        val saved =
            resolveNovelVolumePageTurnProgress(jump, targetId, chapters.size, currentMode())
                ?: resolveNovelJumpProgress(
                    jump = jump,
                    targetVolumeId = targetId,
                    switching = switching,
                ) {
                    NovelProgressStore.load(mPathWord, targetId, readerAccount)
                }
        val target = (saved?.chapterIndex ?: mInitialIndex).coerceIn(0, chapters.lastIndex)
        mChapters = chapters
        val location = saved?.location?.takeIf { it.chapterIndex == target }?.validIn(chapters[target].mParagraphs)
        val restoreProgress =
            saved
                ?.takeIf { it.chapterIndex == target }
                ?.copy(location = location)
        val jumped = jump != null && jump.volumeId == targetId && jump.progress != null
        val restore =
            when {
                restoreProgress != null -> restoreProgress
                switching || jumped -> startProgress(target)
                else -> null
            }
        commitPosition(target, restore, location, cancelSwitch = false)
        // 只有真正落到目标卷后才写入记录来源或消费返回点，取消、失败、无效进度或被覆盖时保留旧来源
        mReturnSource =
            resolveNovelReturnSourceAfterRender(
                current = mReturnSource,
                jump = jump,
                targetVolumeId = targetId,
                progressValid = restoreProgress != null,
            )
        setResult(RESULT_OK, android.content.Intent().putExtra(EXTRA_VOLUME_ID, targetId))
        return true
    }

    /** 所有主动定位统一失效旧预取与待恢复进度，取消会覆盖本次定位的换卷。 */
    private fun commitPosition(
        chapter: Int,
        restore: NovelProgressStore.Progress?,
        location: NovelLocation? = null,
        cancelSwitch: Boolean = true,
    ) {
        stopAutoScroll()
        if (cancelSwitch && (mLoadTarget != null || mPendingTarget != null)) cancelVolumeLoad()
        nextVolumePrefetcher.onTargetChanged()
        mCurrentIndex = chapter
        mCurrentLocation = location
        mLastSettledSource = null
        mConsumedRestore = null
        mPendingRestore = restore
    }

    private fun move(
        delta: Int,
        pageTurn: Boolean = true,
    ) {
        if (!accountMatches() || mChapters.isEmpty() || (delta != -1 && delta != 1)) return
        if (pageTurn && mLoading) {
            val jump = if (mPendingTarget != null) mPendingJump else mActiveJump
            if (reversesNovelVolumeTurn(jump, delta)) cancelVolumeLoad()
            return
        }
        val progress = novelChapterStep(mCurrentIndex, mChapters.size, delta, pageTurn, currentMode())
        if (progress != null) {
            commitPosition(progress.chapterIndex, progress)
            return
        }
        // 连续跨卷以最新待切目标为基准，反向回卷由 load 撤销旧切换。
        val adjacent = adjacentVolumeId(delta)
        if (adjacent != null) {
            load(adjacent, if (pageTurn) novelVolumePageTurnJump(adjacent, delta) else null)
        } else {
            toast(if (delta < 0) getString(R.string.book_first_chapter) else getString(R.string.book_last_chapter))
        }
    }

    private fun currentMode(): Int = if (mPaged) NovelProgressStore.MODE_PAGED else NovelProgressStore.MODE_SCROLL

    /**
     * 进度拖动条的 Activity 统一跳转入口（后续入口复用同一套落位流程）。
     *
     * 先校验加载状态、当前卷回调、拖动所属章节与目标章节边界，再写入待恢复进度；
     * 同章跳转也覆盖旧的待恢复请求，由正文组件落位并消费后再统一落盘，拖动过程不预写位置。
     */
    private fun seekTo(target: NovelSeekTarget) {
        if (!accountMatches() || mChapters.isEmpty()) return
        val progress =
            novelSeekProgress(
                target = target,
                currentChapter = mCurrentIndex,
                chapterCount = mChapters.size,
                paged = mPaged,
                paragraphCount = mChapters.getOrNull(target.chapterIndex)?.mParagraphs?.size ?: 0,
            ) ?: return
        jumpTo(mVolumeId, progress, recordReturn = true)
    }

    private fun accountMatches(): Boolean = readerAccount == MangaXPreferencesConfig.mCopyName

    /** 待落位期间旧落位快照已不代表当前位置，返回 null 避免据此覆盖已有来源。 */
    private fun settledSourceProgress(): NovelProgressStore.Progress? =
        if (mPendingRestore == null) {
            mLastSettledSource?.takeIf { it.volumeId == mVolumeId }?.progress
        } else {
            null
        }

    /**
     * 统一跳转入口：同卷直接写入待恢复进度，跨卷交给现有串行 load 与 renderVolume。
     *
     * 仅有效且位置变化的跳转记录来源；返回操作传 [consumeReturn] 为 true，自身不再记录，
     * 同卷成功落位即消费，跨卷等目标卷匹配并真正恢复时才消费。后续书签跨卷跳转复用此入口。
     */
    private fun jumpTo(
        targetVolumeId: String,
        progress: NovelProgressStore.Progress,
        recordReturn: Boolean,
        consumeReturn: Boolean = false,
    ): Boolean {
        if (!accountMatches()) return false
        if (targetVolumeId.isBlank() || progress.chapterIndex < 0) return false
        if (targetVolumeId == mVolumeId) {
            if (mChapters.isEmpty()) return false
            val chapter = progress.chapterIndex
            if (chapter !in mChapters.indices) return false
            val paragraphs = mChapters[chapter].mParagraphs
            val normalized = normalizeNovelJumpProgress(progress, paragraphs)
            val settled = settledSourceProgress()
            val samePlace =
                isNovelJumpSamePlace(
                    current = settled,
                    target = normalized,
                    sameVolume = true,
                    paragraphCount = paragraphs.size,
                    lastParagraphLength = paragraphs.lastOrNull()?.length ?: 0,
                )
            if (recordReturn) {
                mReturnSource =
                    updateNovelReturnSource(
                        current = mReturnSource,
                        settled = settled,
                        volumeId = mVolumeId,
                        accountMatches = true,
                        samePlace = samePlace,
                    )
            }
            if (consumeReturn) {
                mReturnSource = consumeNovelReturnSource(mReturnSource, targetVolumeId, progress)
            }
            commitPosition(chapter, normalized)
            return true
        }
        if (mVolumeIds.isNotEmpty() && targetVolumeId !in mVolumeIds) return false
        // 来源随请求携带，等 renderVolume 真正切到目标卷才写入
        val origin =
            if (recordReturn && mPendingRestore == null) {
                novelReturnOrigin(
                    settled = settledSourceProgress(),
                    volumeId = mVolumeId,
                    accountMatches = true,
                    samePlace = false,
                )
            } else {
                null
            }
        load(
            targetVolumeId,
            NovelVolumeJump(
                volumeId = targetVolumeId,
                progress = progress,
                consumeReturn = consumeReturn,
                origin = origin,
            ),
        )
        return true
    }

    /** 返回会话保存的最近一次跳转来源；失败或取消后来源保留，可再次点击重试。 */
    private fun returnToOriginal() {
        if (!accountMatches()) return
        val source = mReturnSource ?: return
        val targetVolumeId = source.volumeId
        if (targetVolumeId.isBlank()) return
        if (targetVolumeId == mVolumeId) {
            if (mLoading || mChapters.isEmpty()) return
            if (source.progress.chapterIndex !in mChapters.indices) return
        } else if (mVolumeIds.isNotEmpty() && targetVolumeId !in mVolumeIds) {
            return
        }
        jumpTo(
            targetVolumeId = targetVolumeId,
            progress = source.progress,
            recordReturn = false,
            consumeReturn = true,
        )
    }

    private fun currentBookmarkKey(): String = novelBookmarkStorageKey(readerAccount, mPathWord)

    /** 仅在面板打开时按需读取书签；同一账号与作品已加载成功后不重复读盘，失败后可重试。 */
    private fun openBookmarks() {
        stopAutoScroll()
        if (!accountMatches()) return
        if (mPathWord.isBlank()) return
        mBookmarksVisible = true
        val key = currentBookmarkKey()
        if (mBookmarkLoadedKey == key && !mBookmarkLoadFailed) return
        loadBookmarks()
    }

    /**
     * 读取与写入共用同一互斥锁串行执行；失败时保留内存列表且不标记已加载，
     * 防止把损坏数据当成空列表，后续新增或删除也不会覆盖旧数据。
     */
    private fun loadBookmarks() {
        if (!accountMatches() || mPathWord.isBlank()) return
        if (mBookmarkLoading || mBookmarkSaving) return
        val key = currentBookmarkKey()
        val account = readerAccount
        val pathWord = mPathWord
        mBookmarkLoading = true
        mBookmarkLoadFailed = false
        lifecycleScope.launch {
            try {
                val loaded =
                    withContext(Dispatchers.IO) {
                        mBookmarkIoMutex.withLock {
                            try {
                                loadNovelBookmarks(account, pathWord)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                // 坏数据不进入日志，只转为失败状态提示重试。
                                null
                            }
                        }
                    }
                if (account == readerAccount && pathWord == mPathWord && key == currentBookmarkKey()) {
                    if (loaded != null) {
                        mBookmarks = loaded
                        mBookmarkLoadedKey = key
                        mBookmarkLoadFailed = false
                    } else {
                        mBookmarkLoadFailed = true
                    }
                }
            } finally {
                mBookmarkLoading = false
            }
        }
    }

    /** 写操作前统一检查：加载失败或尚未成功加载时禁止新增/删除，避免覆盖旧数据。 */
    private fun bookmarkReadyForEdit(): Boolean =
        !mBookmarkLoading &&
            !mBookmarkSaving &&
            !mBookmarkLoadFailed &&
            mBookmarkLoadedKey == currentBookmarkKey()

    /** 只用当前账号、作品、卷真实落位进度与统一位置生成书签，相同位置不重复添加。 */
    private fun addBookmarkAtCurrent() {
        if (!accountMatches()) return
        if (!mBookmarksVisible) return
        if (!bookmarkReadyForEdit()) return
        if (mLoading || mChapters.isEmpty() || mPendingRestore != null) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        val settled = settledSourceProgress()
        val location =
            settled?.location?.takeIf { it.chapterIndex == mCurrentIndex }
                ?: mCurrentLocation?.takeIf { it.chapterIndex == mCurrentIndex }
        if (settled == null || location == null) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        val chapter = mChapters.getOrNull(location.chapterIndex)
        if (chapter == null) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        val bookmark =
            createNovelBookmark(
                volumeId = mVolumeId,
                volumeName = currentVolumeName(),
                chapterName = chapter.mName,
                progress = settled,
                location = location,
                paragraphs = chapter.mParagraphs,
            )
        if (bookmark == null) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        addBookmark(bookmark)
    }

    /** 选区可能来自相邻章，必须使用正文传来的章节和原文偏移。 */
    private fun addBookmarkFromSelection(
        location: NovelLocation,
        selected: String,
    ) {
        if (!accountMatches() || selected.isBlank()) return
        if (mBookmarkLoading || mBookmarkSaving || mLoading || mPendingRestore != null) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        val chapter = mChapters.getOrNull(location.chapterIndex)
        if (chapter == null) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        val progress =
            NovelProgressStore.Progress(
                chapterIndex = location.chapterIndex,
                index = if (mPaged) 0 else location.paragraphIndex + 1,
                offset = 0,
                mode = currentMode(),
                location = location,
            )
        val bookmark =
            createNovelBookmark(
                volumeId = mVolumeId,
                volumeName = currentVolumeName(),
                chapterName = chapter.mName,
                progress = progress,
                location = location,
                paragraphs = chapter.mParagraphs,
            )?.copy(excerpt = novelBookmarkExcerpt(listOf(selected), NovelLocation(0, 0, 0)))
        if (bookmark == null) {
            toast(getString(R.string.book_bookmarks_invalid_location))
            return
        }
        addBookmark(bookmark)
    }

    private fun addBookmark(bookmark: NovelBookmark) {
        persistBookmarkChange(
            change = { addNovelBookmark(it, bookmark).bookmarks },
            successRes = R.string.book_bookmarks_added,
            failureRes = R.string.book_bookmarks_save_failed,
            unchangedRes = R.string.book_bookmarks_duplicate,
        )
    }

    private fun deleteBookmark(bookmark: NovelBookmark) {
        if (!accountMatches()) return
        if (!mBookmarksVisible) return
        if (!bookmarkReadyForEdit()) return
        persistBookmarkChange(
            change = { removeNovelBookmark(it, bookmark) },
            successRes = R.string.book_bookmarks_deleted,
            failureRes = R.string.book_bookmarks_delete_failed,
        )
    }

    /** 跳转前校验卷与位置，复用 jumpTo(recordReturn = true) 完成跨卷、返回原位与重排。 */
    private fun jumpToBookmark(bookmark: NovelBookmark) {
        if (!accountMatches()) return
        if (bookmark.volumeId == mVolumeId && mChapters.isEmpty()) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        val status =
            checkNovelBookmarkJump(
                bookmark = bookmark,
                currentVolumeId = mVolumeId,
                volumeIds = mVolumeIds,
                currentChapters = mChapters.map { it.mParagraphs },
            )
        when (status) {
            NovelBookmarkJumpStatus.VOLUME_UNAVAILABLE -> {
                toast(getString(R.string.book_bookmarks_volume_unavailable))
                return
            }
            NovelBookmarkJumpStatus.INVALID_LOCATION -> {
                toast(getString(R.string.book_bookmarks_invalid_location))
                return
            }
            NovelBookmarkJumpStatus.OK -> Unit
        }
        val progress = bookmark.toProgress()
        mBookmarkJumpGuard =
            if (bookmark.volumeId == mVolumeId) {
                null
            } else {
                NovelBookmarkJumpGuard(bookmark.volumeId, progress)
            }
        val jumped = jumpTo(bookmark.volumeId, progress, recordReturn = true)
        if (!jumped) {
            mBookmarkJumpGuard = null
            toast(getString(R.string.book_bookmarks_jump_failed))
            return
        }
        mBookmarksVisible = false
    }

    /** 正文搜索命中跳转：先校验账号、当前卷、非加载与目标段落，成功后才收起目录并记录返回点。 */
    private fun jumpToBodySearchHit(
        targetVolumeId: String,
        hit: NovelBodySearchHit,
    ) {
        if (!accountMatches()) return
        if (mChapters.isEmpty()) return
        if (targetVolumeId.isBlank() || targetVolumeId != mVolumeId) return
        val chapter = mChapters.getOrNull(hit.chapterIndex) ?: return
        val paragraph = chapter.mParagraphs.getOrNull(hit.paragraphIndex) ?: return
        if (hit.charOffset < 0 || hit.matchLength <= 0) return
        if (hit.charOffset > paragraph.length - hit.matchLength) return
        val jumped =
            jumpTo(
                mVolumeId,
                NovelProgressStore.Progress(
                    chapterIndex = hit.chapterIndex,
                    index = 0,
                    offset = 0,
                    mode = currentMode(),
                    location = NovelLocation(hit.chapterIndex, hit.paragraphIndex, hit.charOffset),
                ),
                recordReturn = true,
            )
        if (jumped) mChaptersVisible = false
    }

    private fun currentVolumeName(): String {
        val index = mVolumeIds.indexOf(mVolumeId)
        return volumeName
            .ifBlank { mVolumeNames.getOrNull(index).orEmpty() }
            .ifBlank { intent.getStringExtra(EXTRA_VOLUME_NAME).orEmpty() }
            .ifBlank { mVolumeId }
    }

    /**
     * 新增/删除才触发写入，与读取共用互斥锁串行并放到 IO；
     * 仅写盘成功后在主线程更新列表和成功提示，失败保留原状态并提示重试。
     */
    private fun persistBookmarkChange(
        change: (List<NovelBookmark>) -> List<NovelBookmark>,
        successRes: Int,
        failureRes: Int,
        unchangedRes: Int? = null,
    ) {
        if (!accountMatches() || mPathWord.isBlank()) return
        if (mBookmarkSaving || mBookmarkLoading) {
            toast(getString(R.string.book_bookmarks_position_not_ready))
            return
        }
        val key = currentBookmarkKey()
        val account = readerAccount
        val pathWord = mPathWord
        mBookmarkSaving = true
        lifecycleScope.launch {
            try {
                val result =
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) {
                            mBookmarkIoMutex.withLock {
                                try {
                                    val existing = loadNovelBookmarks(account, pathWord)
                                    val updated = change(existing)
                                    val changed = updated != existing
                                    if (!changed || saveNovelBookmarks(account, pathWord, updated)) {
                                        updated to changed
                                    } else {
                                        null
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        }
                    }
                if (account == readerAccount && pathWord == mPathWord && key == currentBookmarkKey()) {
                    if (result != null) {
                        mBookmarks = result.first
                        mBookmarkLoadedKey = key
                        mBookmarkLoadFailed = false
                        if (result.second) {
                            successFeedback(getString(successRes))
                        } else if (unchangedRes != null) {
                            toast(getString(unchangedRes))
                        }
                    } else {
                        toast(getString(failureRes))
                    }
                }
            } finally {
                mBookmarkSaving = false
            }
        }
    }

    private fun startProgress(target: Int): NovelProgressStore.Progress = novelChapterStart(target, currentMode())

    /**
     * 把存储层进度转换成正文组件可消费的恢复请求。
     *
     * 统一位置优先，因此新进度可以跨字号/行高/横竖屏/双栏/滚动与逐页模式恢复；
     * 旧进度保留原字段：同模式按旧条目下标/像素偏移或旧页号恢复，跨模式时滚动条目下标
     * 可换算到段落起点，旧逐页页号缺少旧版式信息则退到章首。
     */
    private fun buildRestore(progress: NovelProgressStore.Progress?): NovelRestore? {
        if (progress == null) return null
        val chapter = progress.chapterIndex
        if (progress.index == NovelProgressStore.AT_END) {
            return NovelRestore(chapterIndex = chapter, location = null, atEnd = true)
        }
        val mode = currentMode()
        val location = progress.location
        if (location != null) {
            return NovelRestore(
                chapterIndex = chapter,
                location = location,
                atEnd = false,
                legacyScrollItemIndex =
                    if (progress.mode == NovelProgressStore.MODE_SCROLL) progress.index else null,
                legacyScrollOffset =
                    if (progress.mode == NovelProgressStore.MODE_SCROLL) progress.offset else 0,
                legacyPageIndex =
                    if (progress.mode == NovelProgressStore.MODE_PAGED) progress.index else null,
            )
        }
        if (progress.mode == mode) {
            return if (mode == NovelProgressStore.MODE_PAGED) {
                NovelRestore(
                    chapterIndex = chapter,
                    location = null,
                    legacyPageIndex = progress.index,
                )
            } else {
                NovelRestore(
                    chapterIndex = chapter,
                    location = null,
                    legacyScrollItemIndex = progress.index,
                    legacyScrollOffset = progress.offset,
                )
            }
        }
        return when {
            mode == NovelProgressStore.MODE_PAGED &&
                progress.mode == NovelProgressStore.MODE_SCROLL -> {
                val paragraph = (progress.index - 1).coerceAtLeast(0)
                NovelRestore(chapterIndex = chapter, location = NovelLocation(chapter, paragraph, 0))
            }
            else -> NovelRestore(chapterIndex = chapter, location = NovelLocation(chapter, 0, 0))
        }
    }

    /** Debug-only trace; the device harness filters on this tag. */
    private fun trace(message: String) {
        if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxNovel", message)
    }

    companion object {
        const val EXTRA_PATH_WORD = "path_word"
        const val EXTRA_BOOK_NAME = "book_name"
        const val EXTRA_VOLUME_ID = "volume_id"
        const val EXTRA_BOOK_UUID = "book_uuid"
        const val EXTRA_VOLUME_NAME = "volume_name"
        const val EXTRA_NEXT = "next_volume"
        const val EXTRA_PREV = "previous_volume"
        const val EXTRA_VOLUME_IDS = "novel_volume_ids"
        const val EXTRA_VOLUME_NAMES = "novel_volume_names"
        const val EXTRA_OFFLINE_ONLY = "novel_offline_only"
        const val EXTRA_CHAPTER_INDEX = "chapter_index"
    }
}

internal fun selectNovelVolumeDirectory(
    response: NovelChapterResp,
    currentVolumeId: String,
    cached: List<Pair<String, String>>,
): List<Pair<String, String>>? {
    if (response.mOffset != 0) return null
    val total = response.mTotal
    if (total != null && total != 0 && total != response.mList.size) return null
    val pairs =
        response.mList
            .mapNotNull { chapter ->
                val id = chapter.id.orEmpty()
                if (id.isBlank()) {
                    null
                } else {
                    id to chapter.name.orEmpty().ifBlank { id }
                }
            }.distinctBy { it.first }
    if (pairs.none { it.first == currentVolumeId }) return null
    val validCache = cached.takeIf { entries -> entries.any { it.first == currentVolumeId } }
    if (validCache != null && pairs.size < validCache.size) return null
    return pairs
}

internal enum class NovelVolumeLoadAction {
    IGNORE,
    CLEAR_PENDING,
    CANCEL_SWITCH,
    CANCEL_AND_LOAD,
    LOAD_NOW,
    QUEUE_PENDING,
}

/**
 * 计算翻卷/跨章请求应执行的动作。
 *
 * 当前卷可读时选回当前卷表示撤销在切/待切切换；目录选中在切目标会清除待切目标；
 * 其余新目标在已有加载时进入单槽待切覆盖，避免并发请求与无限队列。
 */
internal fun decideNovelVolumeLoadAction(
    targetId: String?,
    currentVolumeId: String,
    activeTargetId: String?,
    pendingTargetId: String?,
    currentReadable: Boolean,
): NovelVolumeLoadAction {
    if (targetId.isNullOrBlank()) return NovelVolumeLoadAction.IGNORE
    if (targetId == currentVolumeId && currentReadable) {
        return if (activeTargetId != null || pendingTargetId != null) {
            NovelVolumeLoadAction.CANCEL_SWITCH
        } else {
            NovelVolumeLoadAction.IGNORE
        }
    }
    if (activeTargetId != null && targetId == activeTargetId) {
        return if (pendingTargetId != null) {
            NovelVolumeLoadAction.CLEAR_PENDING
        } else {
            NovelVolumeLoadAction.IGNORE
        }
    }
    if (pendingTargetId != null && targetId == pendingTargetId) {
        return NovelVolumeLoadAction.IGNORE
    }
    if (targetId == currentVolumeId) {
        return if (activeTargetId != null || pendingTargetId != null) {
            NovelVolumeLoadAction.CANCEL_AND_LOAD
        } else {
            NovelVolumeLoadAction.LOAD_NOW
        }
    }
    return if (activeTargetId != null || pendingTargetId != null) {
        NovelVolumeLoadAction.QUEUE_PENDING
    } else {
        NovelVolumeLoadAction.LOAD_NOW
    }
}

/**
 * 以最新待切目标优先、其次在切目标、最后当前卷作为基准计算相邻卷。
 * 反向返回当前卷时由加载动作负责撤销切换。
 */
internal fun resolveAdjacentNovelVolumeId(
    volumeIds: List<String>,
    currentVolumeId: String,
    activeTargetId: String?,
    pendingTargetId: String?,
    delta: Int,
): String? {
    val baseId =
        pendingTargetId?.takeIf { it.isNotBlank() }
            ?: activeTargetId?.takeIf { it.isNotBlank() }
            ?: currentVolumeId
    val index = volumeIds.indexOf(baseId)
    if (index < 0) return null
    return volumeIds.getOrNull(index + delta)
}

/** 加载结果是否已被更新的待切目标取代；被取代的结果不得落位或写入进度。 */
internal fun isNovelVolumeLoadSuperseded(
    targetId: String,
    pendingTargetId: String?,
): Boolean = pendingTargetId != null && pendingTargetId != targetId
