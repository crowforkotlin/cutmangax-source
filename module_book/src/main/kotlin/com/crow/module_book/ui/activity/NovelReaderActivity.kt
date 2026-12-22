package com.crow.module_book.ui.activity

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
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
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.compose.theme.MangaXThemeHost
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.reader.novel.NovelAppearance
import com.crow.module_book.reader.novel.NovelChapterSheet
import com.crow.module_book.reader.novel.NovelPalette
import com.crow.module_book.reader.novel.NovelReaderScreen
import com.crow.module_book.reader.novel.NovelSettingsSheet
import com.crow.module_book.reader.novel.NovelTypography
import com.crow.module_book.reader.novel.scrollByDistance
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingSync
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** 序列化卷信息写入缓存；与 baseJson 一致地忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson =
        kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val mVm by viewModel<BookViewModel>()

    private var mPathWord: String = ""
    private var mBookName: String = ""
    private var mVolumeId: String = ""
    private var mInitialIndex: Int = 0

    /** Plain HTTP for the volume text file; the API client cannot reach CDN hosts. */
    private val textFetcher by lazy { ComicDownloader(applicationContext) }

    // ---- Compose 状态 ----
    private var mChapters by mutableStateOf<List<ChapterSlice>>(emptyList())
    private var mCurrentIndex by mutableIntStateOf(0)
    private var mLoading by mutableStateOf(true)
    private var mSettingsVisible by mutableStateOf(false)
    private var mChaptersVisible by mutableStateOf(false)
    private var mFontId by mutableStateOf(ReaderSetting.mNovelFontId)
    private var mFontSize by mutableIntStateOf(ReaderSetting.mNovelFontSize)
    private var mBackground by mutableIntStateOf(ReaderSetting.mNovelBackground)
    private var mReaderTheme by mutableIntStateOf(ReaderSetting.mNovelTheme)
    private var mLineHeight by mutableIntStateOf(ReaderSetting.mNovelLineHeight)
    private var mParagraphSpacing by mutableIntStateOf(ReaderSetting.mNovelParagraphSpacing)
    private var mSidePadding by mutableIntStateOf(ReaderSetting.mNovelSidePadding)
    private var mFirstLineIndent by mutableStateOf(ReaderSetting.mNovelFirstLineIndent)
    private var mJustify by mutableStateOf(ReaderSetting.mNovelJustify)
    private var mBackgroundUri by mutableStateOf(ReaderSetting.mNovelBackgroundUri)
    private var mBackgroundDim by mutableIntStateOf(ReaderSetting.mNovelBackgroundDim)
    private var mTapPage by mutableStateOf(ReaderSetting.mNovelTapPage)
    private var mVolumeKeyPage by mutableStateOf(ReaderSetting.mNovelVolumeKeyPage)
    private var mPageLines by mutableIntStateOf(ReaderSetting.mNovelPageLines)
    private var mPaged by mutableStateOf(ReaderSetting.mNovelPaged)
    private var mDualColumn by mutableStateOf(ReaderSetting.mNovelDualColumn)

    /** 逐页模式的当前页与总页数，由正文组件回填 */
    private var mPageIndex by mutableIntStateOf(0)
    private var mPageCount by mutableIntStateOf(0)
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

    private data class ChapterSlice(
        val mName: String,
        val mParagraphs: List<String>,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        // 主题要在 super.onCreate（内部 setContentView）之前定下来
        ReaderSetting.sync()
        MangaXThemeHost.applyTo(this)
        super.onCreate(savedInstanceState)
    }

    override fun getView(): View {
        mPathWord = intent.getStringExtra(EXTRA_PATH_WORD).orEmpty()
        mBookName = intent.getStringExtra(EXTRA_BOOK_NAME).orEmpty()
        mVolumeId = intent.getStringExtra(EXTRA_VOLUME_ID).orEmpty()
        mInitialIndex = intent.getIntExtra(EXTRA_CHAPTER_INDEX, 0)
        mFontId = ReaderSetting.mNovelFontId
        mFontSize = ReaderSetting.mNovelFontSize
        mBackground = ReaderSetting.mNovelBackground
        mReaderTheme = ReaderSetting.mNovelTheme
        mLineHeight = ReaderSetting.mNovelLineHeight
        mParagraphSpacing = ReaderSetting.mNovelParagraphSpacing
        mSidePadding = ReaderSetting.mNovelSidePadding
        mFirstLineIndent = ReaderSetting.mNovelFirstLineIndent
        mJustify = ReaderSetting.mNovelJustify
        mBackgroundUri = ReaderSetting.mNovelBackgroundUri
        mBackgroundDim = ReaderSetting.mNovelBackgroundDim
        mTapPage = ReaderSetting.mNovelTapPage
        mVolumeKeyPage = ReaderSetting.mNovelVolumeKeyPage
        mPageLines = ReaderSetting.mNovelPageLines
        mPaged = ReaderSetting.mNovelPaged
        mDualColumn = ReaderSetting.mNovelDualColumn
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
                    val chapter = mChapters.getOrNull(mCurrentIndex)
                    val scope = rememberCoroutineScope()
                    val listState =
                        androidx.compose.foundation.lazy
                            .rememberLazyListState()

                    // 把「翻一屏」的滚动入口交给 Activity：音量键在 dispatchKeyEvent 里
                    // 只负责翻译方向，真正的滚动要拿 Compose 的 LazyListState
                    androidx.compose.runtime.LaunchedEffect(listState, mViewportHeight) {
                        mKeyScroll = { direction ->
                            scope.launch { scrollByDistance(listState, mScrollDistance, direction) }
                        }
                    }

                    Surface(modifier = Modifier.fillMaxSize()) {
                        NovelReaderScreen(
                            bookName = mBookName,
                            chapterTitle = chapter?.mName.orEmpty(),
                            chapterIndex = mCurrentIndex,
                            chapterCount = mChapters.size,
                            paragraphs = chapter?.mParagraphs.orEmpty(),
                            loading = mLoading,
                            typography =
                                NovelTypography(
                                    fontFamily = fontFamily,
                                    fontSize = mFontSize,
                                    lineHeightPercent = mLineHeight,
                                    paragraphSpacing = mParagraphSpacing,
                                    sidePadding = mSidePadding,
                                    firstLineIndent = mFirstLineIndent,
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
                            initialPage = mPendingRestore?.takeIf { it.chapterIndex == mCurrentIndex }?.index ?: 0,
                            dualColumn = mDualColumn,
                            // 相邻章正文用于空闲预分页与换章页预渲染
                            prevParagraphs = mChapters.getOrNull(mCurrentIndex - 1)?.mParagraphs.orEmpty(),
                            nextParagraphs = mChapters.getOrNull(mCurrentIndex + 1)?.mParagraphs.orEmpty(),
                            onPageChanged = changed@{ page, total ->
                                if (mLoading || mChapters.isEmpty() || total <= 0) return@changed
                                mPageIndex = page
                                mPageCount = total
                                NovelProgressStore.save(
                                    mPathWord,
                                    mVolumeId,
                                    NovelProgressStore.Progress(
                                        mCurrentIndex,
                                        page,
                                        0,
                                        NovelProgressStore.MODE_PAGED,
                                    ),
                                    account = readerAccount,
                                )
                            },
                            onRegisterKeyHandler = { handler -> mPagedKeyHandler = handler },
                            onBack = { finish() },
                            onPrevChapter = { move(-1) },
                            onNextChapter = { move(1) },
                            onOpenChapters = { mChaptersVisible = true },
                            onOpenSettings = { mSettingsVisible = true },
                            onToggleNight = { mReaderTheme = toggleNight(mReaderTheme, darkTheme) },
                            onViewportHeightChanged = { mViewportHeight = it },
                            onScrollDistanceChanged = { mScrollDistance = it },
                            // 章内位置由 Screen 在换章那一次统一处理（恢复或回段首），
                            // 这里只把值递进去，避免两个 effect 抢着滚动
                            restore =
                                mPendingRestore
                                    ?.takeIf { it.chapterIndex == mCurrentIndex }
                                    ?.let {
                                        com.crow.module_book.reader.novel
                                            .NovelRestore(it.index, it.offset)
                                    },
                            onRestoreConsumed = { mPendingRestore = null },
                            onScrollSettled = { itemIndex, offset ->
                                // 还没恢复完就别记：首帧的 settle 回调会把位置写成 0|0，
                                // 万一进程在这之间被杀，上次的进度就被清零了
                                if (!mLoading && mChapters.isNotEmpty() && mPendingRestore == null) {
                                    NovelProgressStore.save(
                                        mPathWord,
                                        mVolumeId,
                                        NovelProgressStore.Progress(
                                            mCurrentIndex,
                                            itemIndex,
                                            offset,
                                            NovelProgressStore.MODE_SCROLL,
                                        ),
                                        account = readerAccount,
                                    )
                                }
                            },
                            listState = listState,
                        )

                        NovelChapterSheet(
                            visible = mChaptersVisible,
                            chapters = mChapters.map { it.mName },
                            currentIndex = mCurrentIndex,
                            onDismiss = { mChaptersVisible = false },
                            onPick = { index ->
                                mCurrentIndex = index.coerceIn(0, mChapters.lastIndex.coerceAtLeast(0))
                            },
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
                            justify = mJustify,
                            backgroundUri = mBackgroundUri,
                            backgroundDim = mBackgroundDim,
                            tapPage = mTapPage,
                            volumeKeyPage = mVolumeKeyPage,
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
                            onPageLinesChange = { value ->
                                ReaderSetting.saveNovelPageLines(value)
                                mPageLines = ReaderSetting.mNovelPageLines
                                mPaged = ReaderSetting.mNovelPaged
                                mDualColumn = ReaderSetting.mNovelDualColumn
                            },
                            onPagedChange = { value ->
                                ReaderSetting.saveNovelPaged(value)
                                mPaged = value
                            },
                            dualColumn = mDualColumn,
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
                    }
                }
            }
        }
    }

    override fun initData(savedInstanceState: Bundle?) = load()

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
        if (isVolume && mVolumeKeyPage && !mSettingsVisible && !mChaptersVisible && canTurn) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                // 上键往回翻、下键往后翻，与系统音量键的方向一致
                val direction = if (code == KeyEvent.KEYCODE_VOLUME_UP) -1 else 1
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

    /** 由 Compose 侧注册的滚动入口；Activity 只负责把按键翻译成方向。 */
    private var mKeyScroll: ((Int) -> Unit)? = null

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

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

    /** Fetches the volume, decodes its text file and slices every chapter. */
    private fun load() {
        lifecycleScope.launch {
            mLoading = true
            // 先看本地：已缓存的卷连目录接口都不用请求，断网也能读。
            // 章节行区间随正文一起存在 meta 里（NovelDownloadStore.save 时写入），所以这里能离线还原
            val cachedText =
                withContext(Dispatchers.IO) {
                    NovelDownloadStore.readText(this@NovelReaderActivity, mPathWord, mVolumeId)
                }
            if (cachedText != null) {
                val cachedVolume =
                    withContext(Dispatchers.IO) {
                        NovelDownloadStore
                            .readMeta(this@NovelReaderActivity, mPathWord, mVolumeId)
                            ?.let { meta -> runCatching { volumeJson.decodeFromString(Volume.serializer(), meta) }.getOrNull() }
                    }
                if (cachedVolume != null) {
                    trace("offline: using cached volume length=${cachedText.length}")
                    if (readerAccount == MangaXPreferencesConfig.mCopyName) mVm.syncNovelReadProgress(mPathWord, mVolumeId)
                    renderVolume(cachedVolume, cachedText)
                    return@launch
                }
            }
            // 本次在线目录请求本身会记录进度，避免稍后补传上次离线阅读的旧卷。
            val catalogue =
                runCatching {
                    val resp = mVm.getCatalogueOnce(mPathWord, mVolumeId).toDataNullable()
                    if (resp == null || resp.mCode != 200) {
                        mLoading = false
                        trace("catalogue code=${resp?.mCode} message=${resp?.mMessage?.take(80)}")
                        toast(
                            resp?.mMessage?.takeIf { it.isNotBlank() }
                                ?: getString(com.crow.mangax.R.string.mangax_loading_error),
                        )
                        return@launch
                    }
                    if (readerAccount == MangaXPreferencesConfig.mCopyName) ReadingSync.supersedeNovel(mPathWord)
                    resp.mResults
                }.getOrNull() ?: run {
                    trace("catalogue unavailable")
                    mLoading = false
                    toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                    return@launch
                }

            val volume = catalogue.volume
            if (volume == null) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            val address = volume.txtAddr.orEmpty()
            if (address.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            // 先看本地：已缓存的卷不再走网络，断网也能读。
            val cached = cachedText
            if (cached != null) {
                trace("using cached volume text, length=${cached.length}")
                renderVolume(volume, cached)
                return@launch
            }

            // One file per volume; each chapter is a line range inside it.
            val (text, reason) = textFetcher.fetchTextResult(address)
            trace("text length=${text?.length ?: -1} reason=$reason")
            if (text.isNullOrEmpty()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                mLoading = false
                return@launch
            }

            // 首次在线阅读即落盘，下次进入同一卷直接读本地。
            val saved =
                withContext(Dispatchers.IO) {
                    NovelDownloadStore.save(
                        context = this@NovelReaderActivity,
                        pathword = mPathWord,
                        volumeId = mVolumeId,
                        text = text,
                        // 卷信息随正文一起存：章节行区间都在里面，离线时不必再请求目录接口。
                        meta = volumeJson.encodeToString(Volume.serializer(), volume),
                    )
                }
            trace("cached volume saved=$saved")

            renderVolume(volume, text)
        }
    }

    /** 把卷正文按各章行区间切片并渲染。 */
    private suspend fun renderVolume(
        volume: Volume,
        text: String,
    ) {
        val chapters =
            withContext(Dispatchers.Default) {
                val lines = text.split('\n')
                volume.contents.mapNotNull { entry ->
                    val start = (entry.startLines ?: 0).coerceIn(0, lines.size)
                    val end = entry.endLines.coerceIn(start, lines.size)
                    val body =
                        lines
                            .subList(start, end)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                    if (body.isEmpty()) null else ChapterSlice(entry.name.trim(), body)
                }
            }
        mLoading = false
        if (chapters.isEmpty()) {
            trace("no chapters after slicing: contents=${volume.contents.size}")
            toast(getString(com.crow.mangax.R.string.mangax_loading_error))
            return
        }

        // 章内进度优先于 intent 里的章序号：从详情页点「继续阅读」时两者通常一致，
        // 但直接点某一卷进来时应该落在上次读到的位置
        val saved = NovelProgressStore.load(mPathWord, mVolumeId, readerAccount)
        val target =
            saved?.chapterIndex?.coerceIn(0, chapters.lastIndex)
                ?: mInitialIndex.coerceIn(0, chapters.lastIndex)
        mChapters = chapters
        mCurrentIndex = target
        // 换过阅读模式就不要再拿旧模式的字段去定位：滚动模式的段序号当页号用会落到错误位置
        val sameMode = saved != null && saved.mode == if (mPaged) NovelProgressStore.MODE_PAGED else NovelProgressStore.MODE_SCROLL
        mPendingRestore = saved?.takeIf { it.chapterIndex == target && sameMode }
    }

    private fun move(delta: Int) {
        val target = mCurrentIndex + delta
        if (target !in mChapters.indices) {
            toast(
                if (delta < 0) {
                    getString(R.string.book_first_chapter)
                } else {
                    getString(R.string.book_last_chapter)
                },
            )
            return
        }
        mCurrentIndex = target
        // 往回翻落在上一章末尾：读者是从下一章开头退回来的，接着读的应该是上一章的结尾。
        // 往后翻则从头开始，不需要恢复位置。
        mPendingRestore =
            if (delta < 0) {
                NovelProgressStore.Progress(
                    chapterIndex = target,
                    index = NovelProgressStore.AT_END,
                    offset = 0,
                    mode = if (mPaged) NovelProgressStore.MODE_PAGED else NovelProgressStore.MODE_SCROLL,
                )
            } else {
                null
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
        const val EXTRA_CHAPTER_INDEX = "chapter_index"
    }
}
