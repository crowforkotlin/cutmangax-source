package com.crow.module_book.ui.fragment.comic

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toJson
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
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.MangaXUiScale
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.module_book.databinding.BookInfoFragmentComicBinding
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.ui.compose.BookCoverState
import com.crow.module_book.ui.compose.BookDescState
import com.crow.module_book.ui.fragment.BookInfoFragment
import com.crow.module_book.ui.fragment.BookInfoViews
import kotlinx.coroutines.launch
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.crow.module_book.ui.compose.ChapterItemCard
import com.crow.module_book.ui.compose.ChapterItemState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crow.mangax.ui.compose.theme.MangaXTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.crow.module_book.ui.compose.ComicInfoScreen
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.crow.mangax.tools.extensions.navigateBack

class ComicInfoFragment : BookInfoFragment<BookInfoFragmentComicBinding>() {

    override fun getViewBinding(inflater: LayoutInflater) = BookInfoFragmentComicBinding.inflate(inflater)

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

    /** 漫画页有评论入口 */
    override val mShowCommentEntry: Boolean get() = true

    /** 漫画页会给整棵视图树套字号倍率（见 initView），Compose 块要乘同一个值 */
    override val mDetailFontScale: Float
        get() = MangaXPreferencesConfig.mFontScaleDetail.coerceIn(MangaXUiScale.MIN, MangaXUiScale.MAX)

    /** 缓存详情反序列化用；与写入端保持一致的宽松策略。 */
    private val bookInfoJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    /**
     * Regist FlowBus
     *
     * 2023-06-24 23:45:12 周六 下午
     */
    init {
        FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER).register(this) { chapterEntity ->
            mVm.updateBookChapterOnDB(chapterEntity)
        }
    }

    /**
     * 漫画章节Rv
     *
     * 2023-06-15 23:00:16 周四 下午
     */
    /** 章节列表数据：Compose 直接渲染，不再经过适配器 */
    private var mChapterItems by mutableStateOf<List<ComicChapterResult>>(emptyList())

    /** 下拉刷新状态：由 Compose 的 PullToRefreshBox 驱动 */
    private var mIsRefreshing by mutableStateOf(false)

    /** 整屏错误：章节一条都没有时才盖提示 */
    private var mIsError by mutableStateOf(false)

    /** 最近读到的一话，用于列表高亮 */
    private var mReadChapter by mutableStateOf<String?>(null)

    /**
     * 显示漫画信息页面
     *
     * 2023-06-15 23:00:25 周四 下午
     */
    private fun showComicInfoPage() {
        val comicInfoPage = mVm.mComicInfoPage ?: return
        val comic = comicInfoPage.mComic ?: return

        addBookMoreSelector(comicInfoPage.mGroups)

        // 在DB中查找已读章节
        mVm.findReadedBookChapterOnDB(comic.mUuid.orEmpty(), BookType.COMIC)

        val cover = getImageUrlByProxy(comic.mCover)

        // 封面加载（进度 / 失败 / 占位）整体交给 BookCoverCard：它在组合里自己注册进度监听，
        // 条目销毁时随 DisposableEffect 注销，页面这边只负责给出 URL
        mCoverState = BookCoverState(cover = cover)

        // 元信息块改走 Compose 状态：作者 / 热度 / 更新一次写入，状态与最新章节按是否做简繁转换分两路
        mMetaState = mMetaState.copy(
            author = getString(R.string.book_author, comic.mAuthor.joinToString { it.mName }),
            hot = getString(R.string.book_hot, formatHotValue(comic.mPopular)),
            update = getString(R.string.book_update, comic.mDatetimeUpdated),
        )
        // 旧实现把状态文案包成 SpannableString 再 toString()，颜色在转换时就被丢掉了，
        // 这里直接用纯文本，颜色交给 Compose 主题统一决定
        val status = when (comic.mStatus.mValue) {
            Status.LOADING, Status.FINISH -> getString(R.string.BookComicStatus, comic.mStatus.mDisplay)
            else -> ". . ."
        }
        if (mChineseConvert) {
            lifecycleScope.launch {
                mMetaState = mMetaState.copy(
                    chapter = MangaXChineseConverter.convert(getString(R.string.book_new_chapter, comic.mLastChapter.mName)),
                    status = MangaXChineseConverter.convert(status),
                )
                mTitle = MangaXChineseConverter.convert(comic.mName)
                // 简介与主题标签一起进状态：标签文字同样要转换，分开写会让两处转换结果不一致
                mDescState = BookDescState(
                    desc = MangaXChineseConverter.convert(comic.mBrief.removeWhiteSpace()),
                    themes = comic.mTheme.map { MangaXChineseConverter.convert(it.mName) },
                )
            }
        } else {
            mMetaState = mMetaState.copy(
                chapter = getString(R.string.book_new_chapter, comic.mLastChapter.mName),
                status = status,
            )
            mTitle = comic.mName
            mDescState = BookDescState(
                desc = comic.mBrief.removeWhiteSpace(),
                themes = comic.mTheme.map { it.mName },
            )
        }
    }

    /**
     * 处理添加漫画至书架 意图
     *
     * 2023-06-15 23:01:04 周四 下午
     */
    private fun processAddComicIntent(intent: BookIntent.AddComicToBookshelf) {
        intent.mViewState
            .doOnLoading { mIsRefreshing = true }
            .doOnError { _, _ ->
                mIsRefreshing = false
                toast(getString(mangaR.string.mangax_unknow_error))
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
     * 通知章节页面 显示出来
     *
     * 2023-06-15 23:00:49 周四 下午
     */
    private fun notifyChapterPageShowNow(comicChapterResp: ComicChapterResp, isChangeGroup: Boolean?) {

        // 添加章节选择器
        addBookChapterSlector(comicChapterResp, null, isChangeGroup)

        // 开启协程 数据交给适配器去做出调整
        mChapterItems = comicChapterResp.mList
    }

    /**
     * 处理章节
     *
     * 2023-06-15 23:01:51 周四 下午
     */
    /**
     * 详情页的文字层级。
     *
     * 两级就够：标题与可点元素用最高级强调色（colorPrimary），
     * 作者/热度/更新时间/简介这类"读一眼即可"的信息用中级（colorSecondary，中等鲜艳）。
     * 全部用同一种前景色会让页面没有主次，全部用强调色又会糊成一片。
     *
     * 书名现在也在 Compose 顶栏里，颜色由 BookInfoTopBar 直接取配色方案的主色，
     * 不再需要在 Fragment 里 resolveAttribute + setTextColor。
     */

    override fun <T> showChapterPage(chapterResp: T?, invalidResp: String?, isChangeGroup: Boolean?) {
        trace("showChapterPage resp=${chapterResp?.let { it::class.java.simpleName }} " +
            "invalid=${invalidResp?.take(40)} items=${mChapterItems.size} " +
            "read=${mReadChapter}")
        if (chapterResp == null) {
            processChapterFailureResult(invalidResp)
            return
        }

        if (chapterResp is ComicChapterResp) {

            mIsRefreshing = false

            mIsError = false

            if (!mBinding.baseChild.isVisible) mBinding.baseChild.animateFadeIn()

            if (!mBinding.chapterList.isVisible) { mBinding.chapterList.animateFadeIn() }

            notifyChapterPageShowNow(chapterResp, isChangeGroup)
        }
    }

    /**
     * 下拉刷新
     *
     * 2023-06-15 23:02:55 周四 下午
     */
    override fun onRefresh() {
        // 下载页进入时只读本地，不请求详情与章节。
        if (mOfflineOnly) { mIsRefreshing = false; return }
        if (mVm.mComicInfoPage == null) {
            mVm.input(BookIntent.GetComicInfoPage(mPathword))
        }
        mVm.input(BookIntent.GetComicChapter(mPathword))
    }

    /**
     * 初始化数据
     *
     * 2023-06-15 23:01:37 周四 下午
     */
    override fun onInitData() {
        // 下载页进入时只读本地：不请求详情，因此也不会连带请求章节
        // （GetComicInfoPage 成功后会自动发 GetComicChapter，见父类实现）。
        if (mOfflineOnly) { loadCachedInfo(); return }

        mVm.input(BookIntent.GetComicInfoPage(mPathword))
    }

    /**
     * 只用本地缓存的详情渲染页面。
     *
     * 缓存由下载时写入（[ComicDownloadStore.writeInfo]）；没有缓存说明这作品是别处下载的旧数据，
     * 保持空白并提示，而不是偷偷发一次网络请求。
     */
    /**
     * 从章节名里取出话数，用于升序排列。
     *
     * 兼容「第01话」「第01話」「第12.5话」这类写法：取名称里第一个数字（含小数）。
     * 取不到数字时返回 null，排序时统一排在后面，避免把「番外」之类挤到最前。
     */
    private fun chapterOrderOf(chapterName: String): Double? =
        Regex("[0-9]+(?:\\.[0-9]+)?").find(chapterName)?.value?.toDoubleOrNull()

    private fun loadCachedInfo() {
        val uuid = ComicDownloadStore.bookUuidByPathWord(requireContext(), mPathword)
        val json = uuid?.let { ComicDownloadStore.readInfo(requireContext(), it) }
        val info = json?.let {
            runCatching { bookInfoJson.decodeFromString(ComicInfoResp.serializer(), it) }.getOrNull()
        }
        if (info == null) {
            toast(getString(R.string.book_download_detail_unavailable))
            return
        }
        mVm.applyCachedComicInfo(info)
        showComicInfoPage()

        // 章节列表只列本地已下载的话：离线时没有完整目录，把没下载的也列出来点了会失败。
        val bookUuid = uuid ?: return
        // listChapters() 返回的是文件系统遍历顺序，不是话数顺序；详情页要按第01、第02……排列，
        // 所以从章节名里取数字当排序键，解析不出来的排在最后。
        val downloaded = ComicDownloadStore.listChapters(requireContext(), bookUuid)
            .map { chapterUuid ->
                val chapterName = ComicDownloadStore.readChapterName(requireContext(), bookUuid, chapterUuid)
                    .orEmpty().ifBlank { chapterUuid }
                Triple(chapterUuid, chapterName, chapterOrderOf(chapterName))
            }
            .sortedWith(compareBy<Triple<String, String, Double?>> { it.third == null }.thenBy { it.third ?: Double.MAX_VALUE }.thenBy { it.second })
            .mapIndexed { position, (chapterUuid, chapterName, _) ->
                ComicChapterResult(
                    comicId = bookUuid,
                    comicPathWord = mPathword,
                    uuid = chapterUuid,
                    name = chapterName,
                    index = position,
                    size = ComicDownloadStore.pageCount(requireContext(), bookUuid, chapterUuid)
                )
            }
        if (downloaded.isEmpty()) {
            processChapterFailureResult(getString(R.string.book_download_local_chapters_empty))
            return
        }
        if (!mBinding.baseChild.isVisible) mBinding.baseChild.animateFadeIn()
        if (!mBinding.chapterList.isVisible) mBinding.chapterList.animateFadeIn()
        mChapterItems = downloaded
        showComicInfoPage()
    }

    override fun onResume() {
        super.onResume()
        // 离线入口不查阅读历史：那同样是一次网络请求。
        if (!mOfflineOnly && MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mVm.input(BookIntent.GetComicBrowserHistory(mPathword))
    }

    /**
     * 初始化视图
     *
     * 2023-06-15 23:03:06 周四 下午
     */
    /** 章节列表（Compose）：数据来自 mChapterItems，高亮最近读到的一话 */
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
            itemsIndexed(items) { index, comic ->
                ChapterItemCard(
                    state = ChapterItemState(
                        name = comic.name,
                        time = comic.datetimeCreated.orEmpty(),
                        isRead = read != null && comic.name == read,
                        showBottomDivider = index == items.lastIndex,
                    ),
                    onClick = {
                        startComicActivity(
                            comic.name.orEmpty(),
                            comic.comicPathWord.orEmpty(),
                            comic.comicId.orEmpty(),
                            comic.uuid.orEmpty(),
                            comic.prev,
                            comic.next,
                        )
                    },
                )
            }
        }
    }
    override fun initView(savedInstanceState: Bundle?) {
        MangaXUiScale.apply(mBinding.root, MangaXPreferencesConfig.mFontScaleDetail)


        // 初始化父View
        super.initView(savedInstanceState)

        // 章节列表：Compose 的 LazyColumn 直接渲染 mChapterItems
        mBinding.chapterList.setContent {
            MangaXTheme { ChapterListContent() }
        }

        // 新骨架：整页由 ComicInfoScreen 渲染（旧的 XML 骨架保留并隐藏，等验证通过再删）
        mBinding.comicComposeRoot.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        mBinding.comicComposeRoot.setContent {
            MangaXTheme {
                ComicInfoScreen(
                    title = mTitle,
                    isRefreshing = mIsRefreshing,
                    isError = mIsError,
                    errorText = mErrorText,
                    coverState = mCoverState,
                    metaState = mMetaState,
                    actionState = mActionState,
                    descState = mDescState,
                    fontScale = mDetailFontScale,
                    moreTabLabels = mMoreTabLabels,
                    moreTabSelected = mMoreTabSelected,
                    chapterTabLabels = mChapterTabLabels,
                    chapterTabSelected = mChapterTabSelected,
                    chapters = mChapterItems,
                    readChapter = mReadChapter,
                    onBack = { navigateBack() },
                    onRefresh = { mIsRefreshing = true; onRefresh() },
                    onRetry = { mIsError = false; mIsRefreshing = true; onRefresh() },
                    onCoverClick = { onCoverClick() },
                    onCollect = { onCollectClick() },
                    onDownload = { onDownloadClick() },
                    onComment = { onCommentClick() },
                    onReadNow = { onReadNowClick() },
                    onMoreTabSelect = { onMoreTabSelected(it) },
                    onChapterTabSelect = { onChapterTabSelected(it) },
                    onChapterClick = { comic ->
                        startComicActivity(
                            comic.name.orEmpty(),
                            comic.comicPathWord.orEmpty(),
                            comic.comicId.orEmpty(),
                            comic.uuid.orEmpty(),
                            comic.prev,
                            comic.next,
                        )
                    },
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
     * 2023-06-15 23:07:45 周四 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {

        mVm.mChapterEntity.onCollect(this) { chapter ->
            // 本地库才是真实阅读进度：阅读器每翻到新的一话就整行 upsert（经 UPDATE_CHAPTER），
            // 服务端浏览历史是异步写的，常停在上一次读的那一话。
            // 这里必须无条件覆盖，不能因为"登录了"就跳过：否则按钮写着服务端旧章节，
            // 而「继续阅读」实际按 mVm.mChapterEntity 从本地那一话开始，两处对不上。
            // 本地没有记录（chapter == null）时才什么都不做，让服务端历史兜底。
            if (chapter == null) return@onCollect
            val readChapter = fixEncodingIfNeeded(chapter.mChapterName)
            mActionState = mActionState.copy(readChapter = readChapter)
            // 列表高亮仍尊重"已经设置过"的标记：阅读器加载失败返回时，用户看到的是刚点的那一话，
            // 不该被库里的旧记录顶掉（该标记由阅读器出错分支置位，服务端历史不再置位，
            // 因为本地进度优先，服务端回包已经不再决定高亮）。
            if (mBaseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) != null) return@onCollect
            mReadChapter = readChapter
        }

        mVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetComicChapter -> doOnBookPageChapterIntent<ComicChapterResp>(intent)
                is BookIntent.GetComicInfoPage -> doOnBookPageIntent(intent) { showComicInfoPage() }
                is BookIntent.AddComicToBookshelf -> processAddComicIntent(intent)
                is BookIntent.GetComicBrowserHistory -> {
                    intent.mViewState
                        .doOnSuccess {
                            intent.comicBrowser?.apply {
                                // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                                if (mCollectId == null || mCollectId <= 0) setButtonAddToBookshelf() else setButtonRemoveFromBookshelf()
                                // 服务端历史只补"本地没有记录"的情况。它通常在 onResume 就发出，
                                // 而本地查询要等详情回包之后才发，所以它常常先到——先到可以，
                                // 但不能盖掉本地已经读出的真实进度。
                                if (mActionState.readChapter != null) return@doOnSuccess
                                val chapterName = fixEncodingIfNeeded(mBrowse?.chapterName ?: return@doOnSuccess)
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
     * 2023-06-15 23:08:01 周四 下午
     */
    override fun initListener() {
        super.initListener()
    }

    /**
     * 封面点击：跳转大图。
     *
     * 按钮行的四个点击都写成重写方法而不是 setClickListener：
     * 按钮由 Compose 渲染，回调里没有 Fragment 接收者，navigate / toast 只能在 Fragment 侧调用。
     */
    override fun onCoverClick() {
        navigate(
            resId =  mangaR.id.appImageFragment,
            args = bundleOf(
                MangaXStrings.IMAGE_URL to mVm.mComicInfoPage?.mComic?.mCover,
                MangaXStrings.NAME to mVm.mComicInfoPage?.mComic?.mName
            )
        )
    }

    /** 添加到书架 / 取消收藏 */
    override fun onCollectClick() {
        if (mVm.mComicInfoPage == null) return
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(getString(R.string.book_add_invalid))
            return
        }
        mVm.input(BookIntent.AddComicToBookshelf(mVm.mUuid ?: return, if (isCollected) 0 else 1))
    }

    /** 评论 */
    override fun onCommentClick() {
        navigateComment()
    }

    /** 立即阅读 */
    override fun onReadNowClick() {
        if (mChapterItems.isEmpty() || mVm.mComicInfoPage == null) return
        val chapter = mVm.mChapterEntity.value
        if (chapter == null) {
            val comic = mChapterItems.first()
            val brwoser = mVm.mComicBrowser
            if (brwoser == null) {
                startComicActivity(comic.name.orEmpty(), comic.comicPathWord.orEmpty(), comic.comicId.orEmpty(), comic.uuid.orEmpty(), comic.prev, comic.next)
            } else {
                startComicActivity(brwoser.chapterName.orEmpty(), brwoser.pathWord.orEmpty(), brwoser.comicId.orEmpty(), brwoser.chapterId.orEmpty(), null, null)
            }
        } else {
            val pathword = mVm.mComicInfoPage?.mComic?.mPathWord ?: return
            startComicActivity(chapter.mChapterName, pathword, chapter.mBookUuid, chapter.mChapterCurrentUuid, chapter.mChapterPrevUuid, chapter.mChapterNextUuid)
        }
    }

    /** 下载 */
    override fun onDownloadClick() {
        // The download screen fetches and stores pages itself, so it only needs the
        // comic's identity plus the group list from the detail payload. Passing the
        // id as well keeps the stored folder per comic rather than per chapter.
        val groups = mVm.mComicInfoPage?.mGroups
        val comic = mVm.mComicInfoPage?.mComic
        if (groups.isNullOrEmpty() || comic == null) {
            toast(getString(com.crow.mangax.R.string.mangax_loading_error_need_refresh))
            return
        }
        navigate(
            resId = mangaR.id.appComicDownloadFragment,
            args = bundleOf(
                MangaXStrings.VALUE to toJson(
                    Download(groups, chapterTabCount)
                ),
                "book_uuid" to comic.mUuid.orEmpty(),
                "book_name" to comic.mName.orEmpty(),
                "path_word" to comic.mPathWord.orEmpty()
            )
        )
    }

    private fun startComicActivity(chapterName: String, pathword: String, comicUuid: String, uuid: String, prev: String?, next: String?) {
        mContext.startActivity<ComicActivity> {
            putExtra(ComicActivity.INFO, toJson(ComicActivityInfo(
                mTitle = mName,
                mSubTitle = chapterName,
                mPathword = pathword,
                mComicUuid = comicUuid,
                mChapterCurrentUuid = uuid,
                mChapterNextUuid = next.orEmpty(),
                mChapterPrevUuid = prev.orEmpty()
            )))
        }
        if (Build.VERSION.SDK_INT >= 34) {
            requireActivity().overrideActivityTransition(AppCompatActivity.OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            requireActivity().overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) mReadChapter = chapterName
    }

    /**
     * Lifecycle onDestoryView
     *
     * 2023-06-15 23:08:14 周四 下午
     */
    override fun onDestroyView() {
        super.onDestroyView()

        // 漫画适配器置空
        mChapterItems = emptyList()
        mReadChapter = null
    }

    /**
     * Lifectcle onStop
     *
     * 2023-06-24 23:32:57 周六 下午
     */
    override fun onStop() {
        super.onStop()
        mBaseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED)
    }
}

/** Debug-only trace; the tag is what the device harness filters on. */
private fun trace(message: String) {
    if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxChapter", message)
}
