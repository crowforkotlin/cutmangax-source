package com.crow.module_anime.ui.compose

import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.MangaXStrings.URL.HotManga
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.module_anime.R
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.discover.DiscoverPageResult
import com.crow.module_anime.model.resp.search.SearchResult
import com.crow.module_anime.tools.AnimeDiag
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.crow.mangax.tools.extensions.StabilizeGridScroll

/**
 * 番剧初始化自动重试上限。
 *
 * 每轮重试会换一个番剧域名，上限取 6 是为了让候选后端各走一遍后停下：
 * 没有上限时一次网络抖动会让弹窗无限转圈，用户只能干等或强杀进程。
 */
private const val MAX_TOKEN_RETRY = 6

/** 刷新兜底时长：回包一直不来时也要把头部收回去，否则下拉指示器会一直转。 */
private const val REFRESH_TIMEOUT_MS = 6000L

/**
 * 列表宿主回填给 Route 的两个值。
 *
 * 分页源只有列表宿主才能收集（`collectAsLazyPagingItems` 是 Composable），
 * 但下拉刷新入口与"列表里已有多少条"要留在 Route：整屏错误只在一条数据都没有时出现。
 * 用普通字段而不是 Compose 状态 —— 这两个值不参与绘制，写它们不该引起重组。
 */
private class AnimePagerHost {
    /** 让分页源重拉第一页；列表还没组合出来时为 null */
    var refresh: (() -> Unit)? = null
    var itemCount: Int = 0
}

/**
 * 番剧发现页目的地。
 *
 * 对应原来的 [com.crow.module_anime.ui.fragment.AnimeFragment]：页面状态与 ViewModel 输出从
 * Fragment 搬到这里，界面仍由 [AnimeDiscoverScreen] 与 [AnimeSiteDialog]、[AnimeTokenDialog] 绘制。
 * 两个分页列表的宿主也一并搬过来 —— 它们只依赖 [AnimeViewModel] 的分页源，留在 Fragment 里
 * 只会逼着 Compose 侧再套一层 AndroidView。
 *
 * 宿主形态变了，生命周期语义不变：观察者与兜底计时器挂在 [LaunchedEffect] /
 * [rememberCoroutineScope] 上，离开目的地时随之取消，等价于原来 onDestroyView 里的清理；
 * 页面状态用 [remember] 持有，目的地被回收后重建时归零，也与 Fragment 重建视图一致。
 *
 * 返回键连按退出应用、底栏双击回顶部属于施工说明第 6 步（外壳统一处理），这里不接。
 *
 * @param onAnimeInfo 跳番剧详情。这里不持有 NavController，导航目标由外壳决定，
 *   页面逻辑因此不依赖具体导航图。
 */
@Composable
fun AnimeRoute(
    onAnimeInfo: (pathword: String, name: String) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val vm: AnimeViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 副标题初值即"全部"：选过年份之后再选"全部"要能回到这个文案
    var state by remember {
        mutableStateOf(AnimeDiscoverUiState(subtitle = context.getString(mangaR.string.mangax_all)))
    }

    // 两个弹窗都是独立窗口：状态留在 Route 上，弹窗自己只负责画
    var siteDialogState by remember { mutableStateOf(AnimeSiteDialogUiState()) }
    var tokenDialogVisible by remember { mutableStateOf(false) }

    // 用户是否主动关掉过令牌弹窗。真正挡住重复注册的是 mHotInitInFlight，
    // 这个标记每次重新进入都清零，避免"关过一次就再也不能初始化"。
    var cancelTokenDialog by remember { mutableStateOf(false) }

    // 本轮初始化已经自动重试的次数，上限见 MAX_TOKEN_RETRY
    var retryCount by remember { mutableStateOf(0) }

    // 分页列表的刷新入口与条数由列表宿主回填，见 AnimePagerHost
    val discoverHost = remember { AnimePagerHost() }
    val searchHost = remember { AnimePagerHost() }

    // 刷新兜底计时器；不存下来就没法在回包到达时取消，指示器会一直转到超时
    var refreshTimeout by remember { mutableStateOf<Job?>(null) }
    var searchRefreshTimeout by remember { mutableStateOf<Job?>(null) }

    /** 主列表收尾：取消兜底计时器；isRefreshing 由调用点置 false，列表宿主据此收回头部 */
    fun finishRefresh() {
        refreshTimeout?.cancel()
        refreshTimeout = null
    }

    /** 搜索列表收尾 */
    fun finishSearchRefresh() {
        searchRefreshTimeout?.cancel()
        searchRefreshTimeout = null
    }

    /**
     * 首次进入 / 换筛选条件后的分页源准备。
     *
     * 只有分页源不存在或总数未知时才重新拉：切 Tab 回来时分页源还活着，
     * 再发一次会让列表闪一下并丢掉滚动位置。
     */
    fun toCollectAnimeState() {
        if (vm.mAnimePagerFlow == null || vm.mAnimeTotalCount == 0) {
            vm.input(AnimeIntent.DiscoverPageIntent())
            state = state.copy(isRefreshing = true)
        }
    }

    /** 换筛选条件或排序：旧分页必须整体丢掉，否则新旧数据会在同一个列表里交替出现 */
    fun updateAnime() {
        vm.input(AnimeIntent.DiscoverPageIntent())
        toCollectAnimeState()
    }

    /**
     * 下拉刷新：点亮头部并让分页源重拉第一页，不清空已展示的内容。
     *
     * 成功 / 失败 / 超时三条路径都要把 isRefreshing 置回 false。回包可能永远不来，
     * 所以除了输出观察者，还要挂一个兜底计时器。
     */
    fun refreshAnime() {
        state = state.copy(isRefreshing = true, isError = false)
        refreshTimeout?.cancel()
        refreshTimeout = scope.launch {
            delay(REFRESH_TIMEOUT_MS)
            state = state.copy(isRefreshing = false)
        }
        discoverHost.refresh?.invoke()
    }

    /** 整屏错误时的重试与下拉刷新是同一条路径 */
    fun retryAnime() {
        refreshAnime()
    }

    /**
     * 搜索。
     *
     * 空关键词只回到引导文案，不发请求：接口把空串当关键词时会返回一大串无关结果。
     */
    fun submitSearch() {
        val query = state.searchQuery.trim()
        if (query.isEmpty()) {
            state = state.copy(searchTip = true)
            return
        }
        state = state.copy(searchTip = false)
        vm.input(AnimeIntent.AnimeSearchIntent(query))
    }

    /**
     * 搜索结果下拉刷新。
     *
     * 头部在松手时已经进入刷新态，这里只负责重新发起搜索并挂兜底；
     * 没有关键词时没有可刷新的内容，直接给引导文案。
     */
    fun refreshSearch() {
        if (state.searchQuery.trim().isEmpty()) {
            state = state.copy(searchTip = true)
            return
        }
        // 同步置位：不依赖 AnimeSearchIntent 的 Loading 回包，收尾时一定能观察到变化
        state = state.copy(searchRefreshing = true, searchTip = false)
        searchRefreshTimeout?.cancel()
        searchRefreshTimeout = scope.launch {
            delay(REFRESH_TIMEOUT_MS)
            state = state.copy(searchRefreshing = false)
        }
        submitSearch()
    }

    fun openYearDialog() {
        state = state.copy(yearDialogVisible = true)
    }

    /**
     * 选中年份。
     *
     * 副标题显示的就是年份本身；选"全部"要把年份参数清空，否则接口会按字面值去过滤。
     */
    fun pickYear(index: Int, label: String) {
        val all = context.getString(mangaR.string.mangax_all)
        state = state.copy(yearDialogVisible = false, yearSelected = index, subtitle = label)
        vm.setYear(if (label == all) "" else label)
        updateAnime()
    }

    fun openSearch() {
        state = state.copy(searchOpen = true)
    }

    /**
     * 更新时间 / 热度两个排序在正序与倒序之间来回切。
     *
     * 顺序状态记在 BaseEvent 而不是页面状态里：切到别的 Tab 再回来时排序要能接上。
     */
    fun toggleOrder(isUpdate: Boolean) {
        val instance = BaseEvent.getSIngleInstance()
        if (isUpdate) {
            if (instance.getBoolean("ANIME_FRAGMENT_UPDATE_ORDER") == true) {
                instance.setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", false)
                vm.setOrder("-datetime_updated")
            } else {
                instance.setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", true)
                vm.setOrder("datetime_updated")
            }
        } else {
            if (instance.getBoolean("ANIME_FRAGMENT_POPULAR_ORDER") == true) {
                instance.setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", false)
                vm.setOrder("-popular")
            } else {
                instance.setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", true)
                vm.setOrder("popular")
            }
        }
        updateAnime()
    }

    /**
     * 打开站点弹窗。
     *
     * 弹窗已经是 Compose（[AnimeSiteDialog]）：这里只把内置站点、当前站点写进状态，
     * 再请求一次动态站点列表，加载 / 失败 / 结果都由状态驱动。
     */
    fun openSiteDialog() {
        val siteList = vm.getSiteList()
        // 内置站点列表与当前地址都是 base64 形态，比较前要把当前地址转成同样的形态
        val currentSite = Base64.encodeToString(
            HotManga.substring(8, HotManga.length).toByteArray(),
            Base64.NO_WRAP,
        )
        siteDialogState = AnimeSiteDialogUiState(
            visible = true,
            staticSites = siteList,
            currentSite = currentSite,
            loading = true,
        )
        vm.input(AnimeIntent.AnimeSiteIntent())
    }

    /** 选中内置站点：写入地址并保存设置，下次启动直接用这个后端 */
    fun pickStaticSite(index: Int) {
        MangaXStrings.URL.setHotMangaUrl(vm.getSite(index) ?: return)
        MangaXPreferencesConfig.saveHotMangaSite(HotManga)
        siteDialogState = siteDialogState.copy(visible = false)
    }

    /** 选中接口返回的站点：只对本次会话生效，不写设置（动态站点每次都可能变） */
    fun pickDynamicSite(url: String) {
        MangaXStrings.URL.setHotMangaUrl(url)
        siteDialogState = siteDialogState.copy(visible = false)
    }

    /**
     * 初始化失败后的重试。
     *
     * 每次重试先换一个后端域名，再用已注册成功的凭据登录；没有凭据才重新注册。
     * 账号是注册在某个后端上的，登录换域名必然"账户不存在"，所以换域名只对
     * "注册都没成功"有意义。
     */
    fun onRetryError() {
        // 弹窗已经不在了（用户关掉或离开页面）：结束本轮，别让进行中标记一直挂着
        if (!tokenDialogVisible) {
            vm.finishHotInit()
            return
        }

        if (retryCount >= MAX_TOKEN_RETRY) {
            AnimeDiag.log("init FAILED after $retryCount retries, host=${vm.currentHotHost}")
            vm.finishHotInit()
            toast(context.getString(R.string.anime_token_retry_tips))
            return
        }

        scope.launch {
            delay(BaseEvent.BASE_FLAG_TIME_1000)
            if (!tokenDialogVisible) {
                vm.finishHotInit()
                return@launch
            }
            retryCount++

            val username = vm.mRegisteredUsername
            val password = vm.mRegisteredPassword
            if (username == null || password == null) {
                vm.rotateHotHost()
            }

            // 注册成功过就复用凭据直接登录。无条件调 genReg() 会生成全新用户名，
            // 等于重新注册一个账号，每次失败白多一次往返。
            if (username != null && password != null) {
                vm.input(AnimeIntent.LoginIntent(username, password))
            } else {
                vm.input(AnimeIntent.RegIntent(vm.genReg()))
            }
            toast(context.getString(R.string.anime_token_retrying))
        }
    }

    /**
     * 检查番剧账户状态。
     *
     * token 为空说明这台设备还没在当前后端初始化过番剧账号：弹窗说明进度，
     * 同时发起注册 → 登录。返回 true 表示调用方不要继续跳转。
     */
    fun checkAccountState(): Boolean {
        val tokenEmpty = MangaXPreferencesConfig.mHotToken.isEmpty()
        if (tokenEmpty) {
            // 重复进入时清零"用户已取消"标记，允许重新尝试一轮；
            // 真正挡住重复请求的是 mHotInitInFlight。
            cancelTokenDialog = false
            tokenDialogVisible = true
            if (!cancelTokenDialog && !vm.mHotInitInFlight) {
                vm.mHotInitInFlight = true
                retryCount = 0
                AnimeDiag.log("init start host=${vm.currentHotHost} tokenEmpty=$tokenEmpty")
                vm.input(AnimeIntent.RegIntent(vm.genReg()))
            } else {
                AnimeDiag.log("init skip inFlight=${vm.mHotInitInFlight} cancel=$cancelTokenDialog")
            }
        }
        return tokenEmpty
    }

    /** 进入番剧详情：账号没初始化先走初始化流程，初始化完成后用户再点一次才跳 */
    fun openAnimeInfo(pathword: String, name: String) {
        if (!checkAccountState()) onAnimeInfo(pathword, name)
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.output，协程随组合树起落。
    // 必须放在下面的首屏请求之前，否则首屏那次请求的回包没人接。
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is AnimeIntent.DiscoverPageIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            finishRefresh()
                            if (!vm.mIsLogin) {
                                vm.mAccount?.apply { vm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                            }
                            // 一条数据都没有时才整屏报错；已有内容就只提示，不盖掉列表
                            if (discoverHost.itemCount == 0) {
                                state = state.copy(isRefreshing = false, isError = true)
                            } else {
                                state = state.copy(isRefreshing = false)
                                toast(context.getString(mangaR.string.mangax_loading_error_need_refresh))
                            }
                        }
                        .doOnSuccess {
                            finishRefresh()
                            if (!vm.mIsLogin) {
                                vm.mAccount?.apply { vm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                            }
                            state = state.copy(isRefreshing = false, isError = false)
                        }
                }

                is AnimeIntent.RegIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (!tokenDialogVisible) cancelTokenDialog = false
                            onRetryError()
                        }
                        .doOnSuccess {
                            if (!tokenDialogVisible) cancelTokenDialog = false
                            // 注册成功才有 user，接着换登录；失败或响应解析不出来都走重试，
                            // 否则会静默卡在弹窗上
                            if (intent.user != null) {
                                vm.input(AnimeIntent.LoginIntent(intent.reg.mUsername, intent.reg.mPassword))
                            } else {
                                onRetryError()
                            }
                        }
                }

                is AnimeIntent.LoginIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (!tokenDialogVisible) cancelTokenDialog = false
                            onRetryError()
                        }
                        .doOnSuccess {
                            if (!tokenDialogVisible) cancelTokenDialog = false
                            if (MangaXPreferencesConfig.mHotToken.isNotEmpty()) {
                                AnimeDiag.log("init OK token len=${MangaXPreferencesConfig.mHotToken.length}")
                                vm.finishHotInit()
                                if (tokenDialogVisible) toast(context.getString(R.string.anime_token_ok))
                                tokenDialogVisible = false
                            } else {
                                // 登录拿到 HTTP 200 但内容是业务错误（或 token 为空）：
                                // 不重试的话弹窗会永远停在那，看起来就是"初始化卡住"
                                onRetryError()
                            }
                        }
                }

                is AnimeIntent.AnimeSiteIntent -> {
                    intent.mViewState
                        .doOnLoading {
                            siteDialogState = siteDialogState.copy(loading = true, error = false)
                        }
                        .doOnError { _, _ ->
                            siteDialogState = siteDialogState.copy(loading = false, error = true)
                        }
                        .doOnSuccess {
                            val sites = intent.siteResp?.mApi?.flatMap { it.map { site -> site } }.orEmpty()
                            siteDialogState = siteDialogState.copy(
                                loading = false,
                                error = false,
                                dynamicSites = sites,
                            )
                        }
                }

                is AnimeIntent.AnimeSearchIntent -> {
                    intent.mViewState
                        .doOnLoading { state = state.copy(searchRefreshing = true) }
                        .doOnError { _, _ ->
                            finishSearchRefresh()
                            state = state.copy(
                                searchRefreshing = false,
                                searchTip = searchHost.itemCount == 0,
                            )
                        }
                        .doOnSuccess {
                            finishSearchRefresh()
                            state = state.copy(
                                searchRefreshing = false,
                                searchTip = searchHost.itemCount == 0,
                            )
                        }
                }

                else -> Unit
            }
        }
    }

    // 首屏：分页源还没准备好时拉一次并转圈
    LaunchedEffect(vm) {
        toCollectAnimeState()
    }

    AnimeDiscoverScreen(
        state = state,
        onRetry = { retryAnime() },
        onYearClick = { openYearDialog() },
        // 搜索改成独立目的地（打开新标签页），不再在本页展开覆盖层
        onSearchClick = onOpenSearch,
        onSortByUpdate = { toggleOrder(isUpdate = true) },
        onSortByPopular = { toggleOrder(isUpdate = false) },
        onSiteClick = { openSiteDialog() },
        onSearchQueryChange = { state = state.copy(searchQuery = it) },
        onSearchSubmit = { submitSearch() },
        onSearchBack = { state = state.copy(searchOpen = false) },
        onYearPick = { index, label -> pickYear(index, label) },
        onYearDismiss = { state = state.copy(yearDialogVisible = false) },
        list = {
            AnimeDiscoverList(
                pager = vm.mAnimePagerFlow,
                isRefreshing = state.isRefreshing,
                onRefresh = { refreshAnime() },
                onItemClick = { pathword, name -> openAnimeInfo(pathword, name) },
                host = discoverHost,
            )
        },
        searchList = {
            AnimeSearchList(
                pager = vm.mSearchPageFlow,
                isRefreshing = state.searchRefreshing,
                onRefresh = { refreshSearch() },
                onItemClick = { pathword, name -> openAnimeInfo(pathword, name) },
                host = searchHost,
            )
        },
    )

    // 令牌弹窗：首次进入番剧页且本地没有 token 时出现，说明初始化进度
    AnimeTokenDialog(
        visible = tokenDialogVisible,
        onClose = {
            cancelTokenDialog = true
            // 用户主动关掉：结束本轮初始化，否则"进行中"标记一直挂着，
            // 下次点卡片不会再发起注册
            vm.finishHotInit()
            tokenDialogVisible = false
        },
    )

    // 站点弹窗：加载 / 失败 / 结果都由 AnimeSiteDialog 自己画
    AnimeSiteDialog(
        state = siteDialogState,
        onPickStatic = { pickStaticSite(it) },
        onPickDynamic = { pickDynamicSite(it) },
        onReload = { vm.input(AnimeIntent.AnimeSiteIntent()) },
        onDismiss = { siteDialogState = siteDialogState.copy(visible = false) },
    )
}

/**
 * 主列表宿主：LazyVerticalGrid + PullToRefreshBox。
 *
 * 分页源来自 [AnimeViewModel]，列数沿用共享的 [MangaXGrid]：番剧与漫画/书架用同一套
 * 列数规则，切页时不会出现一边三列一边两列。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimeDiscoverList(
    pager: Flow<PagingData<DiscoverPageResult>>?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onItemClick: (pathword: String, name: String) -> Unit,
    host: AnimePagerHost,
) {
    // 分页源要等第一次 DiscoverPageIntent 回包才有，没有之前先占位
    if (pager == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val lazyItems = pager.collectAsLazyPagingItems()

    // 刷新入口与条数回填给 Route；SideEffect 保证在每次成功组合后写入，
    // 这样点"重试"时拿到的一定是当前这一份分页源
    SideEffect {
        host.refresh = { lazyItems.refresh() }
        host.itemCount = lazyItems.itemCount
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        val gridState = rememberLazyGridState()
        StabilizeGridScroll(
            state = gridState,
            itemCount = lazyItems.itemCount,
            keyAt = { index -> lazyItems.peek(index)?.mPathWord },
        )
        LazyVerticalGrid(
            columns = MangaXGrid.resolveCells(LocalConfiguration.current),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            items(count = lazyItems.itemCount, key = { index -> lazyItems.peek(index)?.mPathWord ?: "placeholder-$index" }) { index ->
                val item = lazyItems[index]
                if (item != null) {
                    ComicListCard(
                        state = ComicCardUiState(
                            name = item.mName.orEmpty(),
                            hot = formatHotValue(item.mPopular),
                            time = item.mDatetimeUpdated.orEmpty(),
                            cover = item.mCover.orEmpty(),
                        ),
                        onClick = { onItemClick(item.mPathWord, item.mName) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // 分页页脚：加载中 / 失败重试，独占一整行
            val append = lazyItems.loadState.append
            if (append is LoadState.Loading || append is LoadState.Error) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PagingFooter(append = append, onRetry = { lazyItems.retry() })
                }
            }
        }
    }
}

/**
 * 搜索结果列表宿主：单列 LazyColumn + PullToRefreshBox。
 *
 * 与主列表同一套写法；搜索结果显示的是年份，塞在卡片时间那一行。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimeSearchList(
    pager: Flow<PagingData<SearchResult>>?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onItemClick: (pathword: String, name: String) -> Unit,
    host: AnimePagerHost,
) {
    if (pager == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val lazyItems = pager.collectAsLazyPagingItems()

    SideEffect {
        host.refresh = { lazyItems.refresh() }
        host.itemCount = lazyItems.itemCount
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            items(count = lazyItems.itemCount, key = { index -> lazyItems.peek(index)?.mPathWord ?: "placeholder-$index" }) { index ->
                val item = lazyItems[index]
                if (item != null) {
                    ComicListCard(
                        state = ComicCardUiState(
                            name = item.mName.orEmpty(),
                            hot = formatHotValue(item.mPopular),
                            time = item.mYears,
                            cover = item.mCover.orEmpty(),
                        ),
                        onClick = { onItemClick(item.mPathWord, item.mName) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // 分页页脚：加载中 / 失败重试
            val append = lazyItems.loadState.append
            if (append is LoadState.Loading || append is LoadState.Error) {
                item {
                    PagingFooter(append = append, onRetry = { lazyItems.retry() })
                }
            }
        }
    }
}

/**
 * 分页页脚：追加加载时转圈，失败时给重试入口。
 *
 * 主列表与搜索结果共用：两边只关心"下一页还在不在加载"，文案与尺寸没有差别。
 */
@Composable
private fun PagingFooter(append: LoadState, onRetry: () -> Unit) {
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

            is LoadState.Error -> TextButton(onClick = onRetry) {
                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
            }

            else -> Unit
        }
    }
}
