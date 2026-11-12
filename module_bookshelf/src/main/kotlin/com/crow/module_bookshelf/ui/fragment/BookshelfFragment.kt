package com.crow.module_bookshelf.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.addCallback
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
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.MangaXUiScale
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.attachToRecyclerView
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_bookshelf.R
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.ui.compose.BookshelfScreen
import com.crow.module_bookshelf.ui.compose.BookshelfUiState
import com.crow.module_bookshelf.ui.viewmodel.BookshelfViewModel
import com.scwang.smart.refresh.header.MaterialHeader
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.navigation.koinNavGraphViewModel
import org.koin.androidx.viewmodel.ext.android.getViewModel
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.module_bookshelf.ui.compose.BookshelfCard
import com.crow.module_bookshelf.ui.compose.BookshelfCardUiState
import com.crow.module_bookshelf.model.bean.MangaAdapterBean

/**
 * 书架（漫画 / 小说共用一页）。
 *
 * 外层框架（顶栏、切换与排序菜单、下拉刷新、空态与错误提示）由 [BookshelfScreen] 绘制；
 * 列表仍然是 RecyclerView + PagingDataAdapter，用 AndroidView 承载，分页、页脚重试、
 * 网格列数与字号倍率都留在原来的位置。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [BookshelfViewModel.output]。
 */
open class BookshelfFragment : Fragment() {

    private companion object {

        /** 导航图上的参数：上次停在漫画还是小说 */
        const val ARG_IS_COMIC = "currentIsComic"
    }

    /** 书架VM：挂在底栏那层导航图上，和其它底栏页共用同一份 */
    private val mVm by koinNavGraphViewModel<BookshelfViewModel>(mangaR.id.app_main_fragment_nav)

    /** 全局VM：底栏双击事件与账号缓存都挂在这里 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    private var mState by mutableStateOf(BookshelfUiState())

    /** 分页刷新入口（Compose 侧注册） */
    private var mRefreshAction: (() -> Unit)? = null

    /** 回到顶部（Compose 侧注册，按当前模式滚对应的列表） */
    private var mScrollToTop: (() -> Unit)? = null

    /** 当前已加载条数：空态与整屏错误判断用 */
    private var mItemCount = 0

    /** 刷新超时任务 */
    private var mRefreshJob: Job? = null

    /** 下拉刷新容器：手势与指示器都在 View 层，不依赖 Compose 嵌套滚动 */

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 首帧之前就要有文案：顶栏标题与副标题都从状态里取，晚一步会先闪一下空标题
        mState = stateWithMode(isComicMode(), 0, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    BookshelfScreen(
                        state = mState,
                        onRetry = { retry() },
                        onToggleMode = { toggleMode() },
                        onSortByAdd = { changeOrder("-datetime_modifier") },
                        onSortByUpdate = { changeOrder("-datetime_updated") },
                        onSortByRead = { changeOrder("-datetime_browse") },
                        list = { ListHost() },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // VM 里已经有上次的总数时直接显示，避免副标题从 "0 / 999" 跳一下
        mState = stateWithMode(isComicMode(), mVm.mComicTotal, mVm.mNovelTotal)

        // 返回键：书架是底栏第一层，连按两次才退出
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            appEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                    toast(getString(baseR.string.base_exit_app))
                }

                override fun onIntervalFailure(gapTime: Long) {
                    requireActivity().finish()
                    exitProcess(0)
                }
            })
        }

        // 意图观察者：成功 / 失败都只影响当前模式对应的那个列表
        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    is BookshelfIntent.GetComic -> onMode(isComic = true) {
                        intent.mViewState
                            .doOnSuccess { onLoadDataSuccess(comicTotal = intent.bookshelfComicResp?.mTotal ?: 0) }
                            .doOnError { _, _ -> onLoadDataError() }
                    }

                    is BookshelfIntent.GetNovel -> onMode(isComic = false) {
                        intent.mViewState
                            .doOnSuccess { onLoadDataSuccess(novelTotal = intent.bookshelfNovelResp?.mTotal ?: 0) }
                            .doOnError { _, _ -> onLoadDataError() }
                    }
                }
            }
        }

        // 双击底栏回到列表顶部
        repeatOnLifecycle {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP &&
                    event.second is Int &&
                    event.second == mangaR.id.main_menu_bookshelf
                ) {
                    mScrollToTop?.invoke()
                    refresh()
                }
            }
        }

        // 放在观察者注册之后：首次进入的请求与分页流的收集都要有人接住
        toCollectBookshelfState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mRefreshJob?.cancel()
        mRefreshJob = null
        mRefreshAction = null
        mScrollToTop = null
        mItemCount = 0
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mState = mState.copy(isRefreshing = false)
    }

    /**
     * 列表宿主：Compose 的 LazyVerticalGrid / LazyColumn + PullToRefreshBox。
     *
     * 迁移前是 AndroidView 包 RecyclerView + SmartRefreshLayout：卡片本身已经是 Compose，
     * 列表容器还是 View，下拉刷新只能靠 View 的头部，颜色跟 Compose 主题脱节。
     * 两种模式各用一份分页源，切换时只换数据源，滚动状态各自 remember，切回来位置还在。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ListHost() {
        val isComic = mState.isComic
        val pager = if (isComic) mVm.mComicFlowPager else mVm.mNovelFlowPager
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val gridState = rememberLazyGridState()
        val listState = rememberLazyListState()
        val columns = MangaXGrid.resolveColumns(LocalContext.current)
        val scope = rememberCoroutineScope()

        // 把滚动与刷新入口交给 Fragment 侧（底栏双击、错误重试、空态判断）
        SideEffect {
            mRefreshAction = { lazyItems.refresh() }
            mItemCount = lazyItems.itemCount
            mScrollToTop = {
                scope.launch {
                    if (isComic) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0)
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = mState.isRefreshing,
            onRefresh = { refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (isComic) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    items(count = lazyItems.itemCount) { index ->
                        val item = lazyItems[index]
                        if (item != null) {
                            BookshelfItem(item) {
                                openComicInfo(item.mName.orEmpty(), item.mPathword.orEmpty())
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { BookshelfFooterContent(lazyItems) }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    items(count = lazyItems.itemCount) { index ->
                        val item = lazyItems[index]
                        if (item != null) {
                            BookshelfItem(item) {
                                openNovelInfo(item.mName.orEmpty(), item.mPathword.orEmpty())
                            }
                        }
                    }
                    item { BookshelfFooterContent(lazyItems) }
                }
            }
        }
    }

    /** 书架卡片：未登录没有"已读"信息，角标一律不显示；登录后读过最新话的也不显示 */
    @Composable
    private fun BookshelfItem(item: MangaAdapterBean, onClick: () -> Unit) {
        val showNew = MangaXPreferencesConfig.mCopyToken.isNotEmpty() &&
            item.mLastBrowerName != item.mLastChapterName
        BookshelfCard(
            state = BookshelfCardUiState(
                name = item.mName.orEmpty(),
                time = item.mDatetimeUpdated.orEmpty(),
                cover = item.mCover.orEmpty(),
                showNew = showNew,
            ),
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    /** 分页页脚：加载中转圈 / 失败重试；没有加载中或失败时什么都不画 */
    @Composable
    private fun BookshelfFooterContent(items: LazyPagingItems<MangaAdapterBean>) {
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

    private fun isComicMode(): Boolean = arguments?.getBoolean(ARG_IS_COMIC, true) ?: true

    /** 把当前模式写回 arguments：从别的页面回来时还停在同一半 */
    private fun setCurrentMode(isComic: Boolean) {
        if (arguments == null) arguments = Bundle()
        arguments?.putBoolean(ARG_IS_COMIC, isComic)
    }

    /**
     * 顶栏三段文案都由「当前模式 + 两个总数」决定，集中在这里生成，避免各处手拼出不一致的标题。
     */
    private fun stateWithMode(isComic: Boolean, comicTotal: Int, novelTotal: Int): BookshelfUiState {
        val total = if (isComic) comicTotal else novelTotal
        return mState.copy(
            isComic = isComic,
            comicTotal = comicTotal,
            novelTotal = novelTotal,
            title = getString(R.string.bookshelf_name) + "x" +
                getString(if (isComic) R.string.bookshelf_comic else R.string.bookshelf_novel),
            subtitle = "$total / 999",
            switchLabel = getString(if (isComic) R.string.bookshelf_novel else R.string.bookshelf_comic),
        )
    }

    /** 只在当前模式与意图一致时处理结果，避免另一半的回包把这一半的状态改掉 */
    private inline fun onMode(isComic: Boolean, block: () -> Unit) {
        if (isComic == mState.isComic) block()
    }

    /**
     * 切换漫画 / 小说。
     *
     * 两个列表的数据都在首次进入时就请求过了，这里只换可见性与顶栏文案，不重新请求。
     */
    private fun toggleMode() {
        BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                val isComic = !mState.isComic
                setCurrentMode(isComic)
                // 空态直接用收藏总数判断：列表条数由 Compose 侧注册，切换瞬间还拿不到新的一半
                val total = if (isComic) mVm.mComicTotal else mVm.mNovelTotal
                mState = stateWithMode(isComic, mVm.mComicTotal, mVm.mNovelTotal).copy(
                    isEmpty = total == 0,
                    isError = false,
                )
            }

            override fun onIntervalFailure(gapTime: Long) = Unit
        })
    }

    /**
     * 换排序。
     *
     * 换排序等于换了一份分页源，旧数据必须先清掉，否则新旧两批条目会在同一个列表里交替出现。
     * 排序只对漫画那一半生效（`sendGetBookshelfInent` 只发 GetComic），小说列表要等下一次
     * 重新加载才按新顺序排列——这是原来就有的行为，这里没有顺手改。
     */
    private fun changeOrder(order: String) {
        BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                mVm.sendGetBookshelfInent(order)
                viewLifecycleOwner.lifecycleScope.launch {
                    // 等动画让出一帧再清数据，否则列表会先白一下再重新出现
                    delay(BASE_ANIM_100L)
                    toCollectBookshelfState()
                }
            }

            override fun onIntervalFailure(gapTime: Long) = Unit
        })
    }

    private fun refresh() {
        // 尚未登录时刷新接口必然 401，直接说明原因，不要转一圈再报错
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(getString(R.string.bookshelf_identity_expired))
            mState = mState.copy(isRefreshing = false)
            return
        }

        mState = mState.copy(isRefreshing = true, isError = false, isEmpty = false)
        mRefreshJob?.cancel()
        mRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
            // 请求迟迟不回时把指示器收起来，否则下拉圈会一直转
            delay(BaseEvent.BASE_FLAG_TIME_1000 shl 2)
            mState = mState.copy(isRefreshing = false)
        }
        mRefreshAction?.invoke()
    }

    /** 整屏错误时的重试：与下拉刷新同一条路径（同样有兜底计时器） */
    private fun retry() {
        mState = mState.copy(isError = false, isEmpty = false)
        refresh()
    }

    /** 首次进入 / 换排序后重新绑定分页流 */
    private fun toCollectBookshelfState() {
        val isComicFlowPageEmpty = mVm.mComicFlowPager == null
        val isNovelFlowPageEmpty = mVm.mNovelFlowPager == null

        if (isComicFlowPageEmpty || mVm.mComicTotal == 0) mVm.input(BookshelfIntent.GetComic())
        if (isNovelFlowPageEmpty || mVm.mNovelTotal == 0) mVm.input(BookshelfIntent.GetNovel())
        if (isComicFlowPageEmpty || isNovelFlowPageEmpty) mState = mState.copy(isRefreshing = true)

        // 分页流由 Compose 侧的 collectAsLazyPagingItems 收集，这里不再手动 submitData
    }

    private fun onLoadDataSuccess(comicTotal: Int? = null, novelTotal: Int? = null) {
        mRefreshJob?.cancel()
        mState = stateWithMode(
            isComic = mState.isComic,
            comicTotal = comicTotal ?: mState.comicTotal,
            novelTotal = novelTotal ?: mState.novelTotal,
        ).copy(
            isRefreshing = false,
            isError = false,
            isEmpty = false,
        )
        // 收藏为空时不显示空列表，改为说明"还没有收藏"
        val total = if (mState.isComic) mState.comicTotal else mState.novelTotal
        if (total == 0 && mItemCount == 0) {
            mState = mState.copy(isEmpty = true)
        }
    }

    private fun onLoadDataError() {
        mRefreshJob?.cancel()
        mState = mState.copy(isRefreshing = false)

        // 未登录时接口一律 401：这不是"加载失败"，说明原因比给一个必然失败的重试更有用
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(getString(R.string.bookshelf_identity_expired))
            if (mItemCount == 0) mState = mState.copy(isError = false, isEmpty = true)
            return
        }

        // 已有内容时保留列表，只在一条数据都没有时整屏报错
        if (mItemCount == 0) mState = mState.copy(isError = true, isEmpty = false)
    }

    private fun openComicInfo(name: String, pathword: String) {
        if (name.isEmpty() || pathword.isEmpty()) return
        requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
        )
    }

    private fun openNovelInfo(name: String, pathword: String) {
        if (name.isEmpty() || pathword.isEmpty()) return
        requireActivity().navigate(
            resId = mangaR.id.appNovelInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
        )
    }
}
