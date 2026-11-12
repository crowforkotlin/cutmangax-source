
package com.crow.module_book.ui.fragment.novel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.module_book.databinding.BookInfoFragmentNovelBinding
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toDataNullable
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.model.resp.novel_catelogue.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.compose.BookCoverState
import com.crow.module_book.ui.compose.BookDescState
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.fragment.BookInfoViews
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.ui.compose.ChapterItemCard
import com.crow.module_book.ui.compose.ChapterItemState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.crow.module_book.ui.compose.NovelInfoScreen
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.crow.mangax.tools.extensions.navigateBack

class NovelInfoFragment : BookInfoFragment<BookInfoFragmentNovelBinding>() {

    override fun getViewBinding(inflater: LayoutInflater) = BookInfoFragmentNovelBinding.inflate(inflater)

    override val mViews: BookInfoViews get() = object : BookInfoViews {
        override val bookInfoTopBar get() = mBinding.bookInfoTopbar
        override val bookInfoCover get() = mBinding.bookInfoCover
        override val bookInfoMeta get() = mBinding.bookInfoMeta
        override val bookInfoActions get() = mBinding.bookInfoActions
        override val bookInfoDesc get() = mBinding.bookInfoDesc
        override val comicInfoErrorTips get() = mBinding.comicInfoErrorTips
        override val bookInfoRefresh get() = mBinding.bookInfoRefresh
        override val moreTabLayout get() = mBinding.moreTabLayout
        override val chapterTabLayout get() = mBinding.chapterTabLayout
        override val chapterList get() = mBinding.chapterList
    override val chapterCount get() = mChapterItems.size

        override val baseChild get() = mBinding.baseChild
    }

    /** 序列化卷信息写入缓存；忽略未知字段，避免服务端加字段时写失败。 */
    private val volumeJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Regist FlowBus
     *
     * 2023-06-24 23:45:12 周六 下午
     */
    init {
        FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).register(this) {
            mVm.updateBookChapterOnDB(it)
        }
    }

    /**
     * 轻小说章节Rv
     *
     * 2023-06-15 22:57:42 周四 下午
     */
    /** 章节（卷）列表数据：Compose 直接渲染 */
    private var mChapterItems by mutableStateOf<List<NovelChapterResult>>(emptyList())

    /** 下拉刷新状态：由 Compose 的 PullToRefreshBox 驱动 */
    private var mIsRefreshing by mutableStateOf(false)

    /** 整屏错误：章节一条都没有时才盖提示 */
    private var mIsError by mutableStateOf(false)

    /** 最近读到的一章，用于列表高亮 */
    private var mReadChapter by mutableStateOf<String?>(null)

    /** 章节目录（即卷列表）；每项自带卷 id，供点击阅读与下载使用。 */
    private var mVolumes: List<NovelChapterResult> = emptyList()

    /**
     * 显示轻小说信息页面
     *
     * 2023-06-15 22:57:28 周四 下午
     */
    private fun showNovelInfoPage() {
        val novelInfoPage = mVm.mNovelInfoPage?.mNovel ?: return
        // 访问详情时也补齐旧下载的作品信息，不重新下载卷正文。
        val context = requireContext().applicationContext
        val pathword = mPathword
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            NovelDownloadStore.writeBookInfo(context, pathword, novelInfoPage.mName, novelInfoPage.mCover)
        }
        mVm.findReadedBookChapterOnDB(novelInfoPage.mUuid.orEmpty(), BookType.NOVEL)
        val cover = getImageUrlByProxy(novelInfoPage.mCover)
        // 封面加载（进度 / 失败 / 占位）交给 BookCoverCard，页面只给 URL
        mCoverState = BookCoverState(cover = cover)
        // 元信息块改走 Compose 状态：作者 / 热度 / 更新一次写入，状态与最新章节按是否做简繁转换分两路
        mMetaState = mMetaState.copy(
            author = getString(R.string.book_author, novelInfoPage.mAuthor.joinToString { it.mName }),
            hot = getString(R.string.book_hot, formatHotValue(novelInfoPage.mPopular)),
            update = getString(R.string.book_update, novelInfoPage.mDatetimeUpdated),
        )
        // 旧实现把状态文案包成 SpannableString 再 toString()，颜色在转换时就被丢掉了
        val status = when (novelInfoPage.mStatus.mValue) {
            Status.LOADING, Status.FINISH -> getString(R.string.BookComicStatus, novelInfoPage.mStatus.mDisplay)
            else -> ". . ."
        }
        if (mChineseConvert) {
            lifecycleScope.launch {
                mMetaState = mMetaState.copy(
                    chapter = MangaXChineseConverter.convert(getString(R.string.book_new_chapter, novelInfoPage.mLastChapter.mName)),
                    status = MangaXChineseConverter.convert(status),
                )
                mTitle = MangaXChineseConverter.convert(novelInfoPage.mName)
                // 简介与主题标签一起进状态：标签文字同样要转换，分开写会让两处转换结果不一致
                mDescState = BookDescState(
                    desc = MangaXChineseConverter.convert(novelInfoPage.mBrief.removeWhiteSpace()),
                    themes = novelInfoPage.mTheme.map { MangaXChineseConverter.convert(it.mName) },
                )
            }
        } else {
            mMetaState = mMetaState.copy(
                chapter = getString(R.string.book_new_chapter, novelInfoPage.mLastChapter.mName),
                status = status,
            )
            mTitle = novelInfoPage.mName
            mDescState = BookDescState(
                desc = novelInfoPage.mBrief.removeWhiteSpace(),
                themes = novelInfoPage.mTheme.map { it.mName },
            )
        }
    }

    /**
     * 处理添加轻小说至 书架意图
     *
     * 2023-06-15 22:57:55 周四 下午
     */
    private fun processAddNovelIntent(intent: BookIntent.AddNovelToBookshelf) {
        intent.mViewState
            .doOnLoading { mIsRefreshing = true }
            .doOnError { _, _ ->
                mIsRefreshing = false
                toast(getString(com.crow.mangax.R.string.mangax_unknow_error))
            }
            .doOnSuccess {
                mIsRefreshing = false
                if (intent.isCollect == 1) {
                    toast(getString(R.string.book_add_success))
                    setButtonRemoveFromBookshelf()
                } else {
                    toast(getString(R.string.book_remove_success))
                    setButtonAddToBookshelf()
                }
            }
    }

    /**
     * 显示章节页面
     *
     * 2023-06-15 22:57:13 周四 下午
     */
    private fun notifyChapterPageShowNow(novelChapterResp: NovelChapterResp, isChangeGroup: Boolean?) {
        // 添加章节选择器
        addBookChapterSlector(null, novelChapterResp, isChangeGroup)

        // 开启协程 数据交给适配器去做出调整
        viewLifecycleOwner.lifecycleScope.launch {
            mChapterItems = novelChapterResp.mList
        }
    }

    /**
     * 初始化数据
     *
     * 2023-06-15 22:58:06 周四 下午
     */
    override fun onInitData() {

        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mVm.input(BookIntent.GetNovelBrowserHistory(mPathword))

        if (mVm.mNovelInfoPage == null) mVm.input(BookIntent.GetNovelInfoPage(mPathword))
        // 章节列表本身就来自 /volumes（GetNovelInfoPage 成功后会发 GetNovelChapter）。
        // 原先这里再单独请求一次 /volumes 并去取目录，两条并发请求会撞服务端限流，
        // 先弹一次「加载失败」再被成功结果覆盖，表现为错误提示一闪而过。
    }


    /**
     * 处理章节
     *
     * 2023-06-15 22:58:25 周四 下午
     */
    override fun <T> showChapterPage(chapterResp: T?, invalidResp: String?, isChangeGroup: Boolean?) {
        if (chapterResp == null) {
            processChapterFailureResult(invalidResp)
            return
        }

        if (chapterResp is NovelChapterResp) {

            mIsRefreshing = false

            mIsError = false

            if (!mBinding.baseChild.isVisible)  mBinding.baseChild.animateFadeIn()

            if (!mBinding.chapterList.isVisible) mBinding.chapterList.animateFadeIn()


            // 记录下来供「开始阅读」「下载」使用：首项即第一卷。
            mVolumes = chapterResp.mList
            notifyChapterPageShowNow(chapterResp, isChangeGroup)
        }
    }

    /**
     * 刷新
     *
     * 2023-06-24 23:45:01 周六 下午
     */
    override fun onRefresh() {

        if (mVm.mNovelInfoPage == null) {
            mVm.input(BookIntent.GetNovelInfoPage(mPathword))
        }
        mVm.input(BookIntent.GetNovelChapter(mPathword))
    }

    /**
     * 初始化视图
     *
     * 2023-06-24 23:44:56 周六 下午
     */
    /** 章节（卷）列表（Compose）：数据来自 mChapterItems，高亮最近读到的一章 */
    @Composable
    private fun ChapterListContent() {
        val items = mChapterItems
        val read = mReadChapter
        val listState = rememberLazyListState()
        // 列表不在顶部时关掉下拉刷新：否则向下的手势会被 SmartRefreshLayout 抢去当刷新，
        // Compose 列表不参与 View 的嵌套滚动，它不知道内容还能不能上滑。
        LaunchedEffect(listState) {
            snapshotFlow { listState.canScrollBackward }.collect { canScrollBackward ->
                mBinding.bookInfoRefresh.setEnableRefresh(!canScrollBackward)
            }
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(items) { index, novelChapter ->
                ChapterItemCard(
                    state = ChapterItemState(
                        name = novelChapter.name,
                        // 卷没有发布时间，旧实现同样固定显示 "--"
                        time = "--",
                        isRead = read != null && novelChapter.name == read,
                        showBottomDivider = index == items.lastIndex,
                    ),
                    onClick = {
                        // 章节列表就是卷列表：每项自带卷 id，阅读器再用它去取本卷正文
                        val volumeId = novelChapter.id.orEmpty()
                        if (volumeId.isBlank()) {
                            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
                        } else {
                            openReader(novelChapter, novelChapter.index)
                        }
                    },
                )
            }
        }
    }
    override fun initView(savedInstanceState: Bundle?) {

        // 初始化父View
        super.initView(savedInstanceState)


        // 章节列表：Compose 的 LazyColumn 直接渲染 mChapterItems
        mBinding.chapterList.setContent {
            MangaXTheme { ChapterListContent() }
        }

        // 新骨架：整页由 NovelInfoScreen 渲染（旧 XML 骨架保留并隐藏）
        mBinding.novelComposeRoot.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mBinding.novelComposeRoot.setContent {
            MangaXTheme {
                NovelInfoScreen(
                    title = mTitle,
                    isRefreshing = mIsRefreshing,
                    isError = mIsError,
                    errorText = mErrorText,
                    coverState = mCoverState,
                    metaState = mMetaState,
                    actionState = mActionState,
                    descState = mDescState,
                    fontScale = mDetailFontScale,
                    chapterTabLabels = mChapterTabLabels,
                    chapterTabSelected = mChapterTabSelected,
                    volumes = mChapterItems,
                    readChapter = mReadChapter,
                    onBack = { navigateBack() },
                    onRefresh = { mIsRefreshing = true; onRefresh() },
                    onRetry = { mIsError = false; mIsRefreshing = true; onRefresh() },
                    onCoverClick = { onCoverClick() },
                    onCollect = { onCollectClick() },
                    onDownload = { onDownloadClick() },
                    onComment = { onCommentClick() },
                    onReadNow = { onReadNowClick() },
                    onChapterTabSelect = { onChapterTabSelected(it) },
                    onVolumeClick = { volume -> openReader(volume, volume.index) },
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * 初始化观察者
     *
     * 2023-06-24 23:44:47 周六 下午
     */
    override fun initObserver(savedInstanceState: Bundle?) {
        super.initObserver(savedInstanceState)

        mVm.mChapterEntity.onCollect(this) { chapter ->
            // 本地数据库才是真实阅读进度：服务端浏览历史会滞后。
            // 小说没有阅读器写入来源，这里多数时候拿到 null（不做事），但只要有记录就优先。
            chapter?.let { mActionState = mActionState.copy(readChapter = fixEncodingIfNeeded(it.mChapterName)) }
            if (mBaseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) == null && chapter != null && mBaseEvent.getBoolean(
                    HIDDEN_CHANED
                ) != true) {
                mReadChapter = chapter.mChapterName
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetNovelChapter -> doOnBookPageChapterIntent<NovelChapterResp>(intent)
                is BookIntent.GetNovelInfoPage -> doOnBookPageIntent(intent) { showNovelInfoPage() }
                is BookIntent.AddNovelToBookshelf -> { processAddNovelIntent(intent) }
                is BookIntent.GetNovelBrowserHistory -> {
                    intent.mViewState
                        .doOnSuccess() {
                            intent.novelBrowser!!.apply {
                                // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                                if (mCollect == null || mCollect <= 0) setButtonAddToBookshelf() else setButtonRemoveFromBookshelf()
                                // 本地有真实进度时服务端历史整体让位：按钮与列表高亮都不写，
                                // 否则会出现"按钮写本地那一章、列表高亮服务端旧章节"的错位。
                                if (mActionState.readChapter != null) return@doOnSuccess
                                val chapterName = fixEncodingIfNeeded(mBrowse?.chapterName ?: return@doOnSuccess)
                                mBaseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
                                mReadChapter = chapterName
                                mActionState = mActionState.copy(readChapter = chapterName)
                            }
                        }
                }

            }
        }
    }

    /**
     * 初始化监听器
     *
     * 2023-06-24 23:44:28 周六 下午
     */
    override fun initListener() {
        super.initListener()
    }

    /**
     * 封面点击。
     *
     * 本页由 NovelActivity 直接托管，那里没有 NavController（轻小说详情不走导航图，
     * 见 NovelActivity 的类注释）。直接调 navigate() 会抛 "does not have a NavController set"，
     * 所以这里先确认有控制器再跳，没有就提示。
     */
    override fun onCoverClick() {
        val nav = runCatching { androidx.navigation.fragment.NavHostFragment.findNavController(this) }.getOrNull()
        if (nav == null) {
            toast(getString(R.string.book_cover_preview_unavailable))
            return
        }
        nav.navigate(
            com.crow.mangax.R.id.appImageFragment,
            bundleOf(
                MangaXStrings.IMAGE_URL to mVm.mNovelInfoPage?.mNovel?.mCover,
                MangaXStrings.NAME to mVm.mNovelInfoPage?.mNovel?.mName
            )
        )
    }

    /** 收藏 / 取消收藏 */
    override fun onCollectClick() {
        if (mVm.mNovelInfoPage == null) return
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(getString(R.string.book_add_invalid))
            return
        }
        mVm.input(BookIntent.AddNovelToBookshelf(mVm.mUuid ?: return, if (isCollected) 0 else 1))
    }

    /** 下载第一卷 */
    override fun onDownloadClick() {
        downloadCurrentVolume()
    }

    /** 开始阅读 */
    override fun onReadNowClick() {
        startReading()
    }

    /**
     * 下载第一卷整卷正文到本地，供离线阅读。
     *
     * 下载粒度是卷：服务端一个卷就是一个正文文件，阅读器按每章行区间切片，
     * 所以整卷存下来即可覆盖该卷所有章节。正文地址只在章节目录（`/volume/{id}`）里，
     * 点击时按需取一次，不在进入页面时预取。
     */
    private fun downloadCurrentVolume() {
        val volumeId = mVolumes.firstOrNull()?.id.orEmpty()
        if (volumeId.isBlank()) {
            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
            return
        }

        if (NovelDownloadStore.isDownloaded(mContext, mPathword, volumeId)) {
            // 已缓存时再点视为删除，避免重复下载占空间。
            NovelDownloadStore.delete(mContext, mPathword, volumeId)
            toast(getString(R.string.book_download_removed))
            return
        }

        toast(getString(R.string.book_download_started))
        viewLifecycleOwner.lifecycleScope.launch {
            val catalogue = runCatching { mVm.getCatalogueOnce(mPathword, volumeId).toDataNullable() }.getOrNull()
            val volume = catalogue?.mResults?.volume
            val address = volume?.txtAddr.orEmpty()
            if (volume == null || address.isBlank()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                return@launch
            }
            // 正文在 CDN 上，用与阅读器相同的取文本通道，编码回退逻辑一致。
            val (text, reason) = withContext(Dispatchers.IO) {
                ComicDownloader(mContext.applicationContext).fetchTextResult(address)
            }
            if (text.isNullOrEmpty()) {
                toast(getString(com.crow.mangax.R.string.mangax_loading_error))
                if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxNovel", "download failed: $reason")
                return@launch
            }
            val context = requireContext().applicationContext
            val pathword = mPathword
            val book = mVm.mNovelInfoPage?.mNovel
            val saved = withContext(Dispatchers.IO) {
                if (book != null) NovelDownloadStore.writeBookInfo(context, pathword, book.mName, book.mCover)
                NovelDownloadStore.save(
                    context = context,
                    pathword = pathword,
                    volumeId = volumeId,
                    text = text,
                    meta = volumeJson.encodeToString(Volume.serializer(), volume)
                )
            }
            toast(getString(if (saved) R.string.book_download_success else com.crow.mangax.R.string.mangax_unknow_error))
        }
    }

    /**
     * 从第一卷第一章开始阅读。
     *
     * 章节列表就是卷列表，每项自带卷 id；阅读器再用该 id 去取本卷正文。
     */
    private fun startReading() {
        val volume = mVolumes.firstOrNull()
        if (volume == null || volume.id.isNullOrBlank()) {
            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
            return
        }
        openReader(volume, 0)
    }

    /**
     * 打开阅读器。
     *
     * 打开前先把「读到哪一章」写进本机章表：小说阅读器不发 UPDATE_CHAPTER 事件
     * （只有漫画阅读器发），而历史页的小说 Tab 读的正是这张表，不登记的话本地段永远是空的。
     * 只写章级：页级进度要阅读器逐页上报，不在本次改动范围内。
     */
    private fun openReader(chapter: NovelChapterResult, chapterIndex: Int) {
        recordReadingProgress(chapter)
        startActivity(
            Intent(mContext, NovelReaderActivity::class.java).apply {
                putExtra(NovelReaderActivity.EXTRA_PATH_WORD, mPathword)
                putExtra(NovelReaderActivity.EXTRA_BOOK_NAME, mVm.mNovelInfoPage?.mNovel?.mName.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, chapter.id.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_CHAPTER_INDEX, chapterIndex)
            }
        )
    }

    /**
     * 登记本机阅读记录（章级）。
     *
     * 小说接口里一章就是一个卷：`/volumes` 的列表项既是目录行也是阅读器定位正文的单位，
     * 卷内章节没有独立 uuid，所以 uuid 列记卷 id。
     * 写入复用 `mVm.updateBookChapterOnDB` 的 viewModelScope，不另开线程池。
     */
    private fun recordReadingProgress(chapter: NovelChapterResult) {
        val novel = mVm.mNovelInfoPage?.mNovel ?: return
        val bookUuid = novel.mUuid.orEmpty()
        // 没有作品 uuid 的行历史页没法跟服务端记录对齐（历史页按它去重），写进去只是脏数据
        if (bookUuid.isBlank()) return
        mVm.updateBookChapterOnDB(
            MangaXChapterEntity(
                mBookUuid = bookUuid,
                mBookName = novel.mName,
                mChapterType = BookType.NOVEL,
                mChapterName = chapter.name,
                mChapterCurrentUuid = chapter.id.orEmpty(),
                // 卷列表里的 next/prev 是相邻卷 id；首卷/末卷是空串，落库按 null 存
                mChapterNextUuid = chapter.next.takeIf { it.isNotBlank() },
                mChapterPrevUuid = chapter.prev.takeIf { it.isNotBlank() },
            )
        )
    }

    /**
     * Lifecycle onStop
     *
     * 2023-06-24 23:33:11 周六 下午
     */
    override fun onStop() {
        super.onStop()
        mBaseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED)
    }

    /**
     * Lifecycle onDestroyView
     *
     * 2023-06-24 23:44:12 周六 下午
     */
    override fun onDestroyView() {
        super.onDestroyView()

        // 轻小说适配器置空
        mChapterItems = emptyList()
        mReadChapter = null
    }
}
