package com.crow.module_main.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.paging.filter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.view.MangaXScrollingRecyclerView
import com.crow.module_book.model.entity.BookType
import com.crow.module_main.model.intent.MainIntent
import com.crow.module_main.ui.compose.history.HistoryScreen
import com.crow.module_main.ui.compose.history.HistoryUiState
import com.crow.module_main.ui.compose.history.LocalHistoryItem
import com.crow.module_main.ui.viewmodel.HistoryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.module_main.ui.compose.history.HistoryCard
import com.crow.module_main.ui.compose.history.HistoryCardUiState
import com.crow.module_main.ui.compose.history.LocalHistoryCard
import com.crow.module_book.R as bookR
import com.crow.module_bookshelf.R as bookshelfR

/**
 * 浏览历史（漫画 / 轻小说两个 Tab）。
 *
 * 数据来自两处，合并展示：
 * - 服务端分页（`/api/v3/member/browse/comics` 与 `/books`）：只到「章」，且不含本 app 内的阅读；
 * - 本机两张表：`copymanga_comic_reader_table` 精确到页（阅读器每次翻页都写），
 *   `copymanga_book_chapter_table` 是章级记录（写入时带上时间戳）。
 *
 * 合并规则：按作品 uuid 去重、本机优先（本机那条带页码，信息更全），
 * 两侧各自按时间倒序；服务端分页不打断，本机段固定在上方。
 * 只增不删：任何一方缺某本书都只代表"这边没有记录"，不隐藏另一边。
 *
 * 外层框架（顶栏、Tab、下拉刷新、错误提示）由 [HistoryScreen] 绘制；列表仍然是
 * RecyclerView + PagingDataAdapter，用 AndroidView 承载，分页页脚与重试留在原来的位置。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [HistoryViewModel.output]。
 */
class HistoryFragment : Fragment() {

    private companion object {

        /** 旋转屏幕后要停在原来那个 Tab */
        const val ARG_TAB = "history_selected_tab"

        /** 刷新兜底时长：回包一直不来时也要把头部收回去 */
        const val REFRESH_TIMEOUT_MS = 6000L
    }

    private val mVm by viewModel<HistoryViewModel>()

    private var mState by mutableStateOf(HistoryUiState())
    /** Local history rows, rendered directly by Compose (no adapter). */
    private var mLocalComicItems by mutableStateOf<List<LocalHistoryItem>>(emptyList())
    private var mLocalNovelItems by mutableStateOf<List<LocalHistoryItem>>(emptyList())

    /** Refresh entry registered by the Compose list host. */
    private var mRefreshAction: (() -> Unit)? = null

    /** Loaded server row count, used for the empty/error decision. */
    private var mItemCount = 0

    /** Local record uuids, used to filter duplicated server rows. */
    @Volatile private var mLocalComicUuids: Set<String> = emptySet()
    @Volatile private var mLocalNovelUuids: Set<String> = emptySet()

    /** Refresh fallback timer. */
    private var mRefreshTimeout: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    HistoryScreen(
                        state = mState,
                        onBack = { goBack() },
                        onTabSelected = { selectTab(it) },
                        onRetry = { refresh() },
                        list = { ListHost() },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 原来 TabLayout 自己会保存选中项，换成 Compose 的 TabRow 后要手动接住
        savedInstanceState?.getInt(ARG_TAB, 0)?.let { if (it != 0) mState = mState.copy(selectedTab = it) }

        // 本页挂在 Activity 级导航图上，系统栏内边距没有外层容器负责，只能自己加
        immersionPadding(view)

        // 首帧直接转圈，等第一条数据或错误回包再停
        mState = mState.copy(isRefreshing = true)

        repeatOnLifecycle {
            mVm.output { intent ->
                if (intent !is MainIntent.GetComicHistory) return@output
                intent.mViewState
                    .doOnError { code, msg -> onLoadError(code, msg) }
                    .doOnSuccess { onLoadSuccess() }
            }
        }

        // 先读本机记录、再开分页：服务端第一页要按本机 uuid 去重，
        // 顺序反了同一本书会先出现一次再从列表里消失。
        loadLocalRecords(startPagingAfter = true)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        mRefreshAction = null
        mItemCount = 0
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mState = mState.copy(isRefreshing = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(ARG_TAB, mState.selectedTab)
    }

    /**
     * 列表宿主：两个 Tab 各一个 Compose 列表（本机记录 + 服务端分页拼在一起）。
     *
     * 迁移前是 AndroidView 包 RecyclerView + ConcatAdapter + SmartRefreshLayout：
     * 卡片本来就是 Compose 画的，容器却是 View，下拉刷新只能靠 View 头部、颜色跟主题脱节。
     * 现在与其它列表页一致：LazyColumn + PullToRefreshBox。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ListHost() {
        if (mState.selectedTab == 0) {
            val pager = mVm.mComicHistoryFlowPager
            if (pager == null) {
                Box(modifier = Modifier.fillMaxSize())
                return
            }
            val lazyItems = pager.collectAsLazyPagingItems()
            SideEffect {
                mRefreshAction = { lazyItems.refresh() }
                mItemCount = lazyItems.itemCount
            }
            PullToRefreshBox(
                isRefreshing = mState.isRefreshing,
                onRefresh = { refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                ) {
                    items(mLocalComicItems, key = { "local-${it.mUuid}" }) { item ->
                        LocalHistoryCard(item = item, onClick = { openLocalComic(item) })
                    }
                    items(count = lazyItems.itemCount) { index ->
                        val item = lazyItems[index]
                        if (item != null) {
                            val comic = item.mComic
                            HistoryCard(
                                state = HistoryCardUiState(
                                    name = comic.mName,
                                    author = stringResource(
                                        bookR.string.book_author,
                                        comic.mAuthor.joinToString { it.mName },
                                    ),
                                    hot = stringResource(
                                        bookR.string.book_hot,
                                        formatHotValue(comic.mPopular),
                                    ),
                                    time = stringResource(
                                        bookR.string.book_update,
                                        comic.mDatetimeUpdated.orEmpty(),
                                    ),
                                    readed = stringResource(
                                        bookR.string.book_readed_chapter,
                                        fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                                    ),
                                    lastest = stringResource(
                                        bookR.string.book_new_chapter,
                                        comic.mLastChapterName.orEmpty(),
                                    ),
                                    cover = comic.mCover.orEmpty(),
                                ),
                                onClick = { openComic(comic.mName, comic.mPathWord) },
                            )
                        }
                    }
                    item { HistoryFooter(lazyItems) }
                }
            }
        } else {
            val pager = mVm.mNovelHistoryFlowPager
            if (pager == null) {
                Box(modifier = Modifier.fillMaxSize())
                return
            }
            val lazyItems = pager.collectAsLazyPagingItems()
            SideEffect {
                mRefreshAction = { lazyItems.refresh() }
                mItemCount = lazyItems.itemCount
            }
            PullToRefreshBox(
                isRefreshing = mState.isRefreshing,
                onRefresh = { refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                ) {
                    items(mLocalNovelItems, key = { "local-${it.mUuid}" }) { item ->
                        LocalHistoryCard(item = item, onClick = { openLocalNovel(item) })
                    }
                    items(count = lazyItems.itemCount) { index ->
                        val item = lazyItems[index]
                        if (item != null) {
                            val novel = item.mBook
                            HistoryCard(
                                state = HistoryCardUiState(
                                    name = novel.mName.orEmpty(),
                                    author = stringResource(
                                        bookR.string.book_author,
                                        novel.mAuthor.joinToString { it.mName },
                                    ),
                                    hot = stringResource(
                                        bookR.string.book_hot,
                                        formatHotValue(novel.mPopular),
                                    ),
                                    time = stringResource(
                                        bookR.string.book_update,
                                        novel.mDatetimeUpdated.orEmpty(),
                                    ),
                                    readed = stringResource(
                                        bookR.string.book_readed_chapter,
                                        fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                                    ),
                                    lastest = stringResource(
                                        bookR.string.book_new_chapter,
                                        novel.mLastChapterName.orEmpty(),
                                    ),
                                    cover = novel.mCover.orEmpty(),
                                ),
                                onClick = { openNovel(novel.mName.orEmpty(), novel.mPathWord) },
                            )
                        }
                    }
                    item { HistoryFooter(lazyItems) }
                }
            }
        }
    }

    /** 分页页脚：加载中转圈 / 失败重试 */
    @Composable
    private fun HistoryFooter(items: LazyPagingItems<*>) {
        val append = items.loadState.append
        if (append !is LoadState.Loading && append !is LoadState.Error) return
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
            contentAlignment = Alignment.Center,
        ) {
            when (append) {
                is LoadState.Loading -> CircularProgressIndicator(
                    modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                )
                is LoadState.Error -> TextButton(onClick = { items.retry() }) {
                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                }
                else -> Unit
            }
        }
    }

    /**
     * 收服务端分页。
     *
     * 与本机记录重复的书要从服务端列表里去掉：本机那条带页码，保留服务端那条反而丢信息。
     * 过滤放在 PagingData 层做（列表适配器不在本次改动范围内），按作品 uuid 判断。
     * 注意过滤发生在每页插入时，所以必须先有本机 uuid 再开始收分页。
     */
    private fun startPaging() {
        mVm.input(MainIntent.GetComicHistory()) {
            mVm.mComicHistoryFlowPager
                ?.map { paging ->
                    paging.filter { result ->
                        val uuid = result.mComic.mUUID
                        uuid == null || uuid !in mLocalComicUuids
                    }
                }
        }
        mVm.input(MainIntent.GetNovelHistory()) {
            mVm.mNovelHistoryFlowPager
                ?.map { paging ->
                    paging.filter { result ->
                        val uuid = result.mBook.mUUID
                        uuid == null || uuid !in mLocalNovelUuids
                    }
                }
        }
    }

    /**
     * 读本机阅读记录并刷新本机段。
     *
     * @param startPagingAfter 首次进入时为 true：本机记录就绪后才允许开始收服务端分页。
     */
    private fun loadLocalRecords(startPagingAfter: Boolean = false) {
        viewLifecycleOwner.lifecycleScope.launch {
            // 读库失败不该让整页停在下拉刷新状态，退化成"没有本机记录"
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { readLocalRecords() }.getOrNull()
            }
            if (snapshot != null) {
                mLocalComicUuids = snapshot.mComicUuids
                mLocalNovelUuids = snapshot.mNovelUuids
                mLocalComicItems = snapshot.mComics
                mLocalNovelItems = snapshot.mNovels
            }
            if (startPagingAfter) startPaging()
        }
    }

    /** 本机记录的一次读取结果 */
    private data class LocalHistorySnapshot(
        val mComics: List<LocalHistoryItem>,
        val mNovels: List<LocalHistoryItem>,
    ) {
        val mComicUuids: Set<String> get() = mComics.mapTo(mutableSetOf()) { it.mUuid }
        val mNovelUuids: Set<String> get() = mNovels.mapTo(mutableSetOf()) { it.mUuid }
    }

    /**
     * 读本机阅读记录。必须在 IO 线程调用：Room 这里是同步接口。
     *
     * 漫画用 `reader_table`（页级 + 精确时间），书名/章节名从章表补；
     * 小说只有章表（阅读器不写 reader_table），时间用章表新增的 `update_at`。
     * 注意不要在这里逐行去下载目录反查 pathword：那要扫每本书的每章目录，
     * 行数一多整页都会卡，跳转时再查一次就够了。
     */
    private fun readLocalRecords(): LocalHistorySnapshot {
        // 章表里既有书名也有章节名，reader_table 只有 uuid，展示时要靠它补
        val chapters = appMangaXDatabase.mChapterDao.getAll().associateBy { it.mBookUuid }
        val comics = appMangaXDatabase.mComicDao
            .getComicsByAccountOrdered(MangaXPreferencesConfig.mCopyName)
            .map { reader ->
                val book = chapters[reader.mComicUUID]
                // 章名只有在本机章表记的正是这一章时才对得上；对不上就只显示页码，
                // 免得把「第 N 页」配到别的章节名上
                val chapterName = if (book != null && book.mChapterCurrentUuid == reader.mChapterUUID) {
                    book.mChapterName
                } else {
                    ""
                }
                LocalHistoryItem(
                    mUuid = reader.mComicUUID,
                    mName = book?.mBookName?.takeIf { it.isNotBlank() } ?: shortUuid(reader.mComicUUID),
                    mChapterName = chapterName,
                    mPage = reader.mChapterPagePosition,
                    mUpdatedAt = reader.mUpdatedAt.time,
                )
            }
        val novels = chapters.values
            .filter { it.mChapterType == BookType.NOVEL }
            .sortedByDescending { it.mUpdatedAt.time }
            .map { chapter ->
                LocalHistoryItem(
                    mUuid = chapter.mBookUuid,
                    mName = chapter.mBookName.ifBlank { shortUuid(chapter.mBookUuid) },
                    mChapterName = chapter.mChapterName,
                    // 小说只有章级记录，没有页级进度
                    mPage = -1,
                    mUpdatedAt = chapter.mUpdatedAt.time,
                )
            }
        return LocalHistorySnapshot(mComics = comics, mNovels = novels)
    }

    /** 书名缺失时退化用 uuid 前几位，不让整行消失 */
    private fun shortUuid(uuid: String): String = if (uuid.length > 8) "${uuid.take(8)}…" else uuid

    private fun selectTab(index: Int) {
        if (mState.selectedTab == index) return
        mState = mState.copy(selectedTab = index)
    }

    private fun refresh() {
        mState = mState.copy(isRefreshing = true, isError = false)
        // 兜底：回包一直不来也要把头部收回去
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mState = mState.copy(isRefreshing = false)
        }
        // 用 refresh() 而不是 retry()：retry() 只在分页源处于失败态时才会重拉，
        // 列表正常时下拉会被静默忽略（只能等兜底计时器收圈，内容并没有刷新）。
        mRefreshAction?.invoke()
        // 本机记录也要重读：这期间可能又读了新章节
        loadLocalRecords()
    }

    private fun onLoadSuccess() {
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        mState = mState.copy(isRefreshing = false, isError = false)
    }

    private fun onLoadError(code: Int, msg: String?) {
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        // 已有内容时保留列表，只在一条数据都没有时整屏报错；本机记录也算内容
        val isEmpty = if (mState.selectedTab == 0) {
            mItemCount + mLocalComicItems.size == 0
        } else {
            mItemCount + mLocalNovelItems.size == 0
        }
        mState = mState.copy(isRefreshing = false, isError = isEmpty)
        // Token 失效时后端把原因放在响应体里，交给统一的弹窗去引导重新登录
        requireView().processTokenError(code, msg) {
            requireActivity().navigate(
                resId = mangaR.id.appMineLoginFragment,
                args = null,
                navOptions = buildDefaultNavOption(),
            )
        }
    }

    private fun goBack() {
        navigateBack()
    }

    private fun openComic(name: String, pathword: String) {
        requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
            navOptions = buildDefaultNavOption(),
        )
    }

    private fun openNovel(name: String, pathword: String) {
        requireActivity().navigate(
            resId = mangaR.id.appNovelInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
            navOptions = buildDefaultNavOption(),
        )
    }

    /**
     * 点本机漫画记录。
     *
     * 本机表只有 uuid，详情页按 pathword 取数据；只有下载目录里存过 pathword 才跳得过去。
     * 查目录要扫每章清单，放到 IO 线程，点一下不会卡主线程。
     */
    private fun openLocalComic(item: LocalHistoryItem) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val pathword = withContext(Dispatchers.IO) {
                ComicDownloadStore.readPathWord(appContext, item.mUuid)
            }
            if (pathword.isNullOrBlank()) {
                toast("「${item.mName}」缺少作品链接，暂时无法打开")
            } else {
                openComic(item.mName, pathword)
            }
        }
    }

    /** 点本机小说记录：小说缓存按 pathword 分目录，本机表反查不到，先只提示 */
    private fun openLocalNovel(item: LocalHistoryItem) {
        toast("「${item.mName}」缺少作品链接，暂时无法打开")
    }
}
