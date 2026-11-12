package com.crow.module_anime.ui.fragment

import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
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
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.MangaXStrings.URL.HotManga
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_anime.R
import com.crow.module_anime.databinding.AnimeLayoutSiteBinding
import com.crow.module_anime.databinding.AnimeTipsTokenLayoutBinding
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.tools.AnimeDiag
import com.crow.module_anime.ui.adapter.AnimeAdapterSearchPageAdapter
import com.crow.module_anime.ui.adapter.AnimeSiteRvAdapter
import com.crow.module_anime.ui.compose.AnimeDiscoverScreen
import com.crow.module_anime.ui.compose.AnimeDiscoverUiState
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * 番剧发现页。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [AnimeViewModel.output]。
 *
 * 顶栏（年份 / 搜索 / 排序 / 站点）、错误提示、下拉刷新、搜索层与年份弹窗由
 * [AnimeDiscoverScreen] 绘制；列表仍是 RecyclerView + PagingDataAdapter ——
 * 分页、加载页脚、双击底栏滚回顶部都依附于它。站点弹窗与番剧初始化弹窗仍是 XML：
 * 它们各自是独立窗口，里面还有 RadioGroup / RecyclerView，迁到 Compose 只会多一层转接。
 */
class AnimeFragment : Fragment() {

    private companion object {
        /**
         * 番剧初始化自动重试上限。
         *
         * 每轮重试会换一个番剧域名，列表里共 7 个后端，所以上限取 6：
         * 加上首次尝试刚好把 7 个域名都走一遍。没有上限时一次网络抖动会让弹窗
         * 无限转圈，用户只能等或强杀进程。
         */
        const val MAX_TOKEN_RETRY = 6

        /** 刷新兜底时长：回包一直不来时也要把头部收回去 */
        const val REFRESH_TIMEOUT_MS = 6000L
    }

    /** 番剧 ViewModel */
    private val mVm by koinNavGraphViewModel<AnimeViewModel>(mangaR.id.app_main_fragment_nav)

    /** 全局VM：底栏双击事件挂在这里 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    /** 发现页适配器 */
    /** 分页刷新入口（Compose 侧注册） */
    private var mRefreshAction: (() -> Unit)? = null

    /** 主列表已加载条数：整屏错误与空态判断用 */
    private var mItemCount = 0

    /** 搜索页适配器 */

    /** 列表本体：底栏双击要滚回顶部，只能拿到 RecyclerView 实例 */

    /** 页面状态；副标题初值即"全部"，与旧实现一致 */
    private var mState by mutableStateOf(
        AnimeDiscoverUiState(subtitle = app.applicationContext.getString(mangaR.string.mangax_all))
    )

    /** 番剧初始化提示窗口 */
    private var mTipDialog: AlertDialog? = null

    /** 是否取消 token 提示窗口 */
    private var mIsCancelTokenDialog: Boolean = false

    /** 本轮番剧初始化已经自动重试的次数 */
    private var mRetryCount: Int = 0

    /** 站点弹窗的 VB */
    private var mSiteBinding: AnimeLayoutSiteBinding? = null

    /** 站点弹窗 */
    private var mSiteDialog: AlertDialog? = null

    /** 番剧站点列表加载任务 */
    private var mAnimeSiteJob: Job? = null

    /** 主列表下拉刷新容器：手势与指示器都在 View 层，不依赖 Compose 嵌套滚动 */

    /** 搜索结果列表的下拉刷新容器 */

    /** 刷新兜底计时器 */
    /** 回到顶部（Compose 侧注册） */
    private var mScrollToTop: (() -> Unit)? = null

    /** 搜索结果已加载条数：搜索提示与空态判断用 */
    private var mSearchItemCount = 0

    private var mRefreshTimeout: Job? = null

    /** 搜索刷新兜底计时器 */
    private var mSearchRefreshTimeout: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    AnimeDiscoverScreen(
                        state = mState,
                        onRetry = { retryAnime() },
                        onYearClick = { openYearDialog() },
                        onSearchClick = { openSearch() },
                        onSortByUpdate = { toggleOrder(isUpdate = true) },
                        onSortByPopular = { toggleOrder(isUpdate = false) },
                        onSiteClick = { openSiteDialog() },
                        onSearchQueryChange = { mState = mState.copy(searchQuery = it) },
                        onSearchSubmit = { submitSearch() },
                        onSearchBack = { mState = mState.copy(searchOpen = false) },
                        onYearPick = { index, label -> pickYear(index, label) },
                        onYearDismiss = { mState = mState.copy(yearDialogVisible = false) },
                        list = { DiscoverList() },
                        searchList = { SearchList() },
                    )
                }
            }
        }
    }

    /**
     * 主列表宿主：Compose 的 LazyVerticalGrid + PullToRefreshBox。
     *
     * 迁移前是 AndroidView 包 RecyclerView + SmartRefreshLayout：卡片读 XML 固定色、
     * 下拉刷新走 View 头部，颜色与 Compose 主题脱节。现在列表与刷新指示器都走 Compose，
     * 与漫画/书架页一致。分页数据仍由适配器收集（搜索列表暂时还是 View），
     * 这里只是把同一份分页源用 Compose 渲染。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun DiscoverList() {
        val pager = mVm.mAnimePagerFlow
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val gridState = rememberLazyGridState()
        val columns = MangaXGrid.resolveColumns(LocalContext.current)
        val scope = rememberCoroutineScope()

        // 滚动动画必须在带 MonotonicFrameClock 的作用域里跑
        SideEffect {
            mScrollToTop = { scope.launch { gridState.animateScrollToItem(0) } }
            mRefreshAction = { lazyItems.refresh() }
            mItemCount = lazyItems.itemCount
        }

        PullToRefreshBox(
            isRefreshing = mState.isRefreshing,
            onRefresh = { refreshAnime() },
            modifier = Modifier.fillMaxSize(),
        ) {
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
                        ComicListCard(
                            state = ComicCardUiState(
                                name = item.mName.orEmpty(),
                                hot = formatHotValue(item.mPopular),
                                time = item.mDatetimeUpdated.orEmpty(),
                                cover = item.mCover.orEmpty(),
                            ),
                            onClick = { navigateImageInfo(item.mPathWord, item.mName) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 分页页脚：加载中 / 失败重试，独占一整行
                val append = lazyItems.loadState.append
                if (append is LoadState.Loading || append is LoadState.Error) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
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
                                is LoadState.Error -> TextButton(onClick = { lazyItems.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 搜索结果列表宿主：单列 LazyColumn + PullToRefreshBox。
     *
     * 与主列表同一套写法：分页走 collectAsLazyPagingItems，下拉刷新走 Compose 指示器，
     * 卡片复用共享的 ComicListCard（搜索结果显示的是年份，塞在时间那一行）。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SearchList() {
        val pager = mVm.mSearchPageFlow
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val listState = rememberLazyListState()

        SideEffect { mSearchItemCount = lazyItems.itemCount }

        PullToRefreshBox(
            isRefreshing = mState.searchRefreshing,
            onRefresh = { refreshSearch() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = lazyItems.itemCount) { index ->
                    val item = lazyItems[index]
                    if (item != null) {
                        ComicListCard(
                            state = ComicCardUiState(
                                name = item.mName.orEmpty(),
                                hot = formatHotValue(item.mPopular),
                                time = item.mYears,
                                cover = item.mCover.orEmpty(),
                            ),
                            onClick = { navigateImageInfo(item.mPathWord, item.mName) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 分页页脚：加载中 / 失败重试
                val append = lazyItems.loadState.append
                if (append is LoadState.Loading || append is LoadState.Error) {
                    item {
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
                                is LoadState.Error -> TextButton(onClick = { lazyItems.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 适配器在组合之前就位：AndroidView 的 factory 只执行一次，那时再建适配器
        // 的话，之后拿到的分页数据就没有地方可以提交。视图重建时必须跟着重建：
        // 适配器持有 viewLifecycleOwner 的作用域，复用旧实例会让繁简转换永远停在原文。

        // 返回键：搜索层展开时先收起，否则连按两次退出应用
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            if (mState.searchOpen) {
                mState = mState.copy(searchOpen = false)
                return@addCallback
            }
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

        // 意图观察者
        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    is AnimeIntent.DiscoverPageIntent -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                finishRefresh()
                                if (!mVm.mIsLogin) {
                                    mVm.mAccount?.apply { mVm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                                }
                                // 一条数据都没有时才整屏报错；已有内容就只提示，不盖掉列表
                                if (mItemCount == 0) {
                                    mState = mState.copy(isRefreshing = false, isError = true)
                                } else {
                                    mState = mState.copy(isRefreshing = false)
                                    toast(getString(mangaR.string.mangax_loading_error_need_refresh))
                                }
                            }
                            .doOnSuccess {
                                finishRefresh()
                                if (!mVm.mIsLogin) {
                                    mVm.mAccount?.apply { mVm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                                }
                                mState = mState.copy(isRefreshing = false, isError = false)
                            }
                    }

                    is AnimeIntent.RegIntent -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                                onRetryError()
                            }
                            .doOnSuccess {
                                if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                                // 注册成功才有 user，接着换登录；失败或响应解析不出来都走重试。
                                // 原先只有 failureResp 非空才重试，解析失败会静默卡在弹窗上。
                                if (intent.user != null) {
                                    mVm.input(AnimeIntent.LoginIntent(intent.reg.mUsername, intent.reg.mPassword))
                                } else {
                                    onRetryError()
                                }
                            }
                    }

                    is AnimeIntent.LoginIntent -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                                onRetryError()
                            }
                            .doOnSuccess {
                                if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                                if (MangaXPreferencesConfig.mHotToken.isNotEmpty()) {
                                    AnimeDiag.log("init OK token len=${MangaXPreferencesConfig.mHotToken.length}")
                                    mVm.finishHotInit()
                                    mTipDialog?.let { dialog ->
                                        dialog.cancel()
                                        toast(getString(R.string.anime_token_ok))
                                    }
                                    mTipDialog = null
                                } else {
                                    // 登录拿到了 HTTP 200 但内容是业务错误（或 token 为空）：
                                    // 原先这里什么都不做，弹窗会永远停在那，看起来就是"初始化卡住"。
                                    onRetryError()
                                }
                            }
                    }

                    is AnimeIntent.AnimeSiteIntent -> {
                        intent.mViewState
                            .doOnLoading {
                                mSiteBinding?.let { binding ->
                                    if (binding.loading?.isGone == true) {
                                        binding.loading.animateFadeIn()
                                    }
                                }
                            }
                            .doOnError { _, _ ->
                                mSiteBinding?.let { binding ->
                                    if (binding.loading?.isVisible == true) {
                                        binding.loading.animateFadeOutGone()
                                        binding.list.animateFadeOut()
                                        binding.reload.animateFadeIn()
                                    }
                                }
                            }
                            .doOnSuccess {
                                mSiteDialog?.let { dialog ->
                                    mSiteBinding?.let { binding ->
                                        val sites = (intent.siteResp?.mApi?.flatMap { it.map { site -> site } } ?: return@doOnSuccess).toMutableList()
                                        if (binding.list.isInvisible) {
                                            binding.list.animateFadeIn()
                                        }
                                        binding.list.adapter = AnimeSiteRvAdapter { _, site ->
                                            MangaXStrings.URL.setHotMangaUrl(site)
                                            dialog.cancel()
                                        }
                                            .also { adapter ->
                                                mAnimeSiteJob = lifecycleScope.launch {
                                                    binding.loading?.isGone = true
                                                    adapter.doNotify(sites, BASE_ANIM_100L shl 1)
                                                }
                                            }
                                    }
                                }
                            }
                    }

                    is AnimeIntent.AnimeSearchIntent -> {
                        intent.mViewState
                            .doOnLoading { mState = mState.copy(searchRefreshing = true) }
                            .doOnError { _, _ ->
                                finishSearchRefresh()
                                mState = mState.copy(
                                    searchRefreshing = false,
                                    searchTip = mSearchItemCount == 0,
                                )
                            }
                            .doOnSuccess {
                                finishSearchRefresh()
                                mState = mState.copy(
                                    searchRefreshing = false,
                                    searchTip = mSearchItemCount == 0,
                                )
                            }
                    }

                    else -> {}
                }
            }
        }

        // 双击底栏回到列表顶部
        repeatOnLifecycle {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP &&
                    event.second is Int &&
                    event.second == mangaR.id.main_menu_anime
                ) {
                    mScrollToTop?.invoke()
                    refreshAnime()
                }
            }
        }

        // 导航图带 initSearchView 参数进来时直接展开搜索层
        if (arguments?.getBoolean("initSearchView", false) == true) {
            mState = mState.copy(searchOpen = true)
            }

        // 放在观察者注册之后：首次进入的请求与分页流的收集都要有人接住
        toCollectAnimeState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        finishRefresh()
        finishSearchRefresh()
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mState = mState.copy(isRefreshing = false, searchRefreshing = false)
        mRefreshAction = null
        mItemCount = 0
        mSearchItemCount = 0
        mScrollToTop = null
        mAnimeSiteJob?.cancel()
        mAnimeSiteJob = null
        mSiteBinding = null
        mSiteDialog = null
        mTipDialog = null
    }

    /**
     * 下拉刷新：点亮头部并让分页源重拉第一页，不清空已展示的内容。
     *
     * 成功 / 失败 / 超时三条路径都会把 isRefreshing 置回 false，
     * 列表宿主的 LaunchedEffect 据此收起头部。
     */
    private fun refreshAnime() {
        mState = mState.copy(isRefreshing = true, isError = false)
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mState = mState.copy(isRefreshing = false)
        }
        mRefreshAction?.invoke()
    }

    /** 整屏错误时的重试：与下拉刷新同一条路径 */
    private fun retryAnime() {
        refreshAnime()
    }

    /**
     * 搜索结果下拉刷新。
     *
     * 头部在松手时已经进入刷新态，这里只负责重新发起搜索并挂兜底：
     * 没有关键词时没有可刷新的内容，直接收起头部。
     */
    private fun refreshSearch() {
        if (mState.searchQuery.trim().isEmpty()) {
            mState = mState.copy(searchTip = true)
            return
        }
        // 同步置位：不依赖 AnimeSearchIntent 的 Loading 回包，收尾时一定能观察到变化
        mState = mState.copy(searchRefreshing = true, searchTip = false)
        mSearchRefreshTimeout?.cancel()
        mSearchRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mState = mState.copy(searchRefreshing = false)
        }
        submitSearch()
    }

    /** 主列表收尾：取消兜底计时器（状态由调用点置 false，列表宿主的 LaunchedEffect 收回头部） */
    private fun finishRefresh() {
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
    }

    /** 搜索列表收尾 */
    private fun finishSearchRefresh() {
        mSearchRefreshTimeout?.cancel()
        mSearchRefreshTimeout = null
    }

    private fun openYearDialog() {
        mState = mState.copy(yearDialogVisible = true)
    }

    /**
     * 选中年份。
     *
     * 副标题显示的就是年份本身，"全部"要把年份参数清空，否则接口会按字面值去过滤。
     */
    private fun pickYear(index: Int, label: String) {
        val all = getString(mangaR.string.mangax_all)
        mState = mState.copy(yearDialogVisible = false, yearSelected = index, subtitle = label)
        mVm.setYear(if (label == all) "" else label)
        updateAnime()
    }

    private fun openSearch() {
        mState = mState.copy(searchOpen = true)
    }

    /**
     * 搜索。
     *
     * 关键词为空时只回到引导文案，不发请求：空查询在接口侧等于按空串搜索，
     * 会返回一大串无关结果。
     */
    private fun submitSearch() {
        val query = mState.searchQuery.trim()
        if (query.isEmpty()) {
            mState = mState.copy(searchTip = true)
            return
        }
        mState = mState.copy(searchTip = false)
        mVm.input(AnimeIntent.AnimeSearchIntent(query))
    }

    /**
     * 更新时间 / 热度两个排序在正序与倒序之间来回切，顺序状态记在全局事件里。
     *
     * 放在 BaseEvent 而不是 Fragment 字段：切到别的 Tab 再回来时排序要能接上。
     */
    private fun toggleOrder(isUpdate: Boolean) {
        val instance = BaseEvent.getSIngleInstance()
        if (isUpdate) {
            if (instance.getBoolean("ANIME_FRAGMENT_UPDATE_ORDER") == true) {
                instance.setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", false)
                mVm.setOrder("-datetime_updated")
            } else {
                instance.setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", true)
                mVm.setOrder("datetime_updated")
            }
        } else {
            if (instance.getBoolean("ANIME_FRAGMENT_POPULAR_ORDER") == true) {
                instance.setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", false)
                mVm.setOrder("-popular")
            } else {
                instance.setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", true)
                mVm.setOrder("popular")
            }
        }
        updateAnime()
    }

    /**
     * 点击站点。
     *
     * 弹窗仍是 XML：里面是 RadioGroup + RecyclerView，静态站点与接口返回的动态站点
     * 各占一块，用 Compose 重画只会多一层状态同步。
     */
    private fun openSiteDialog() {
        lifecycleScope.launch {
            mSiteBinding = AnimeLayoutSiteBinding.inflate(layoutInflater)
            mSiteBinding?.apply {
                val siteList: List<String> = mVm.getSiteList()
                val currentSite: String = Base64.encodeToString(HotManga.substring(8, HotManga.length).toByteArray(), Base64.NO_WRAP)
                siteList.onEachIndexed { index, site ->
                    if (currentSite.contentEquals(site)) {
                        when (index) {
                            0 -> siteMain.isChecked = true
                            1 -> siteOne.isChecked = true
                            2 -> siteTwo.isChecked = true
                            3 -> siteThree.isChecked = true
                            4 -> siteFour.isChecked = true
                            5 -> siteFive.isChecked = true
                            6 -> siteSix.isChecked = true
                        }
                    }
                }

                mVm.input(AnimeIntent.AnimeSiteIntent())

                close.setClickListener { mSiteDialog?.cancel() }
                reload.setClickListener {
                    reload.animateFadeOut()
                    mVm.input(AnimeIntent.AnimeSiteIntent())
                }
                mSiteDialog = requireContext().newMaterialDialog {
                    it.setView(root)
                    it.setOnCancelListener {
                        mAnimeSiteJob?.cancel()
                        mAnimeSiteJob = null
                        mSiteDialog = null
                        mSiteBinding = null
                    }
                }

                staticGroup.setOnCheckedChangeListener { _, checkedId ->
                    when (checkedId) {
                        R.id.site_main -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(0) ?: return@setOnCheckedChangeListener) }
                        R.id.site_one -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(1) ?: return@setOnCheckedChangeListener) }
                        R.id.site_two -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(2) ?: return@setOnCheckedChangeListener) }
                        R.id.site_three -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(3) ?: return@setOnCheckedChangeListener) }
                        R.id.site_four -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(4) ?: return@setOnCheckedChangeListener) }
                        R.id.site_five -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(5) ?: return@setOnCheckedChangeListener) }
                        R.id.site_six -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(6) ?: return@setOnCheckedChangeListener) }
                    }
                    MangaXPreferencesConfig.saveHotMangaSite(HotManga)
                    mSiteDialog?.cancel()
                }
            }
        }
    }

    /** 请求失败重试 */
    private fun onRetryError() {
        // 弹窗已经不在了（用户关掉或 view 重建）：结束本轮，别让进行中标记一直挂着。
        if (mTipDialog?.isShowing != true) {
            mVm.finishHotInit()
            return
        }

        if (mRetryCount >= MAX_TOKEN_RETRY) {
            AnimeDiag.log("init FAILED after $mRetryCount retries, host=${mVm.currentHotHost}")
            mVm.finishHotInit()
            toast(getString(R.string.anime_token_retry_tips))
            return
        }

        launchDelay(BaseEvent.BASE_FLAG_TIME_1000) {
            if (mTipDialog?.isShowing != true) {
                mVm.finishHotInit()
                return@launchDelay
            }
            mRetryCount++

            // 只有还没注册成功时才换域名。账号是注册在那个后端上的，
            // 登录换域名必然「账户不存在」；这一步只能对"注册都没成功"有意义。
            val username = mVm.mRegisteredUsername
            val password = mVm.mRegisteredPassword
            if (username == null || password == null) {
                mVm.rotateHotHost()
            }

            // 注册成功过就复用凭据直接登录。原先无条件调 genReg()，
            // 生成的是全新用户名，等于重新注册一个账号，每次失败白多一次往返。
            if (username != null && password != null) {
                mVm.input(AnimeIntent.LoginIntent(username, password))
            } else {
                mVm.input(AnimeIntent.RegIntent(mVm.genReg()))
            }
            toast(getString(R.string.anime_token_retrying))
        }
    }

    /** Flow 收集状态 */
    private fun toCollectAnimeState() {
        if (mVm.mAnimePagerFlow == null || mVm.mAnimeTotalCount == 0) {
            mVm.input(AnimeIntent.DiscoverPageIntent())
            mState = mState.copy(isRefreshing = true)
        }
    }

    /**
     * 更新番剧列表。
     *
     * 换筛选条件 / 换排序都要把旧分页清掉，否则新旧数据会在同一个列表里交替出现。
     */
    private fun updateAnime() {
        viewLifecycleOwner.lifecycleScope.launch {
                mVm.input(AnimeIntent.DiscoverPageIntent())
            toCollectAnimeState()
        }
    }

    /** 导航至动漫信息页面 */
    private fun navigateImageInfo(pathword: String, name: String) {
        if (!checkAccountState()) {
            requireActivity().navigate(
                resId = mangaR.id.appAnimeInfoFragment,
                args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
                navOptions = buildDefaultNavOption()
            )
        }
    }

    /**
     * 检查番剧账户状态。
     *
     * 提示弹窗仍是 XML：里面有进度条与一段说明文案，迁到 Compose 只会多一层转接。
     */
    private fun checkAccountState(): Boolean {
        val tokenEmpty = MangaXPreferencesConfig.mHotToken.isEmpty()
        if (tokenEmpty) {
            if (mTipDialog == null) {
                val binding = AnimeTipsTokenLayoutBinding.inflate(layoutInflater)
                mTipDialog = requireContext().newMaterialDialog { dialog ->
                    dialog.setView(binding.root)
                    dialog.setCancelable(false)
                }
                binding.close.setClickListener {
                    mIsCancelTokenDialog = true
                    // 用户主动关掉：结束本轮初始化，否则标记一直挂着，
                    // 下次点卡片不会再发起初始化。
                    mVm.finishHotInit()
                    mTipDialog?.cancel()
                }
            } else {
                // 用户又点进来了：允许重新尝试一轮，否则关过一次就再也不弹初始化。
                mIsCancelTokenDialog = false
                mTipDialog?.show()
            }
            // 同一轮初始化只发起一次：原先每点一次番剧卡片就再注册一遍，
            // 每次都是注册+登录两次往返，连着点几下会让等待时间成倍叠加。
            if (!mIsCancelTokenDialog && !mVm.mHotInitInFlight) {
                mVm.mHotInitInFlight = true
                mRetryCount = 0
                AnimeDiag.log("init start host=${mVm.currentHotHost} tokenEmpty=$tokenEmpty")
                mVm.input(AnimeIntent.RegIntent(mVm.genReg()))
            } else {
                AnimeDiag.log("init skip inFlight=${mVm.mHotInitInFlight} cancel=$mIsCancelTokenDialog")
            }
        }
        return tokenEmpty
    }
}
