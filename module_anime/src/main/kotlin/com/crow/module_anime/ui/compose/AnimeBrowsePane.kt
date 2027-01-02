package com.crow.module_anime.ui.compose

import android.os.SystemClock
import androidx.annotation.DimenRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.paging.isFullyLoaded
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.BrowseGridContainer
import com.crow.mangax.ui.compose.BrowseGridStatus
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.mangax.ui.compose.FilterChoiceRow
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import com.crow.mangax.ui.compose.browseGridFooter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.mangax.ui.compose.loadingSkeletonItems
import com.crow.mangax.ui.compose.rememberBrowseGridRows
import com.crow.mangax.ui.compose.rememberLoadingGridState
import com.crow.mangax.ui.compose.resourceTextSize
import com.crow.mangax.ui.compose.shouldShowLoadingSkeleton
import com.crow.module_anime.R
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.discover.DiscoverPageResult
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/** 初始化失败后自动重试的上限，与番剧详情页的初始化流程保持一致 */
private const val MAX_TOKEN_RETRY = 2

/**
 * 浏览页里的番剧 tab。
 *
 * 与番剧详情页共用同一份 [AnimeViewModel]（分页源、站点、token 都在里面）。布局按浏览页
 * 的三行筛选来排，并且与另两个 tab 一样**把筛选放进列表头部**（随列表滚动，不置顶）：
 *
 * ```
 * 类别 | 全部 | 奇幻 | 冒险 …
 * 年份 | 全部 | 2026 | 2025 …
 * 排序 | 更新时间 | 热度 | 升序/降序                     站点
 * ```
 *
 * 站点按钮放第三行右端：它是"换后端线路"，不是筛选条件，混进 chips 会被误解。
 * 番剧账号初始化（注册 → 登录拿 token）也在这里做，流程与番剧详情页一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeBrowsePane(
    onAnimeInfo: (pathword: String, name: String) -> Unit,
    retopRequest: Int? = null,
    modifier: Modifier = Modifier,
) {
    val vm: AnimeViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 三行筛选状态都跨 Tab 切换 / 页面重建保留
    var categoryIndex by rememberSaveable { mutableStateOf(0) }
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var yearIndex by rememberSaveable { mutableStateOf(0) }

    var categoryDialogVisible by remember { mutableStateOf(false) }
    var yearDialogVisible by remember { mutableStateOf(false) }
    var siteDialogState by remember { mutableStateOf(AnimeSiteDialogUiState()) }

    var tokenDialogVisible by remember { mutableStateOf(false) }
    var cancelTokenDialog by remember { mutableStateOf(false) }
    var retryCount by remember { mutableStateOf(0) }

    // 列表状态：首屏加载中 / 失败重试 / 下拉刷新 / 条目数
    var isLoading by remember { mutableStateOf(true) }
    var isError by remember { mutableStateOf(false) }
    var userRefreshing by remember { mutableStateOf(false) }
    var itemCount by remember { mutableStateOf(0) }
    val pagingRef = remember { mutableStateOf<LazyPagingItems<DiscoverPageResult>?>(null) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    // 仅当前可见时传入请求号才挂载回顶监听；隐藏即移除，重进以当前请求号初始化不重放
    if (retopRequest != null) {
        RetopOnRequest(retopRequest, gridState)
    }

    val allLabel = stringResource(mangaR.string.mangax_all)
    val categories = vm.mCategories

    /** 换筛选时保留网格位置，分页加载期间由独立骨架承载。 */
    fun updateAnime(directionChanged: Boolean = false) {
        val current = pagingRef.value
        if (directionChanged && current != null && vm.canReuseDiscover(current.itemSnapshotList.isFullyLoaded(current.loadState.source))) {
            gridState.retainVisiblePosition()
            return
        }
        isLoading = true
        isError = false
        vm.input(AnimeIntent.DiscoverPageIntent())
    }

    /** 年份选项：全部 + 今年起往前 20 年，与番剧详情页的年份弹窗一致 */
    val currentYear =
        remember {
            java.util.Calendar
                .getInstance()
                .get(java.util.Calendar.YEAR)
        }
    val yearLabels =
        remember(currentYear, allLabel) {
            List(22) { index ->
                when (index) {
                    0 -> allLabel
                    1 -> currentYear.toString()
                    else -> (currentYear - (index - 1)).toString()
                }
            }
        }

    /** 初始化失败重试：先换域名（仅在没有凭据时）再注册/登录，与番剧详情页一致 */
    fun onRetryError() {
        if (!tokenDialogVisible) {
            vm.finishHotInit()
            return
        }
        if (retryCount >= MAX_TOKEN_RETRY) {
            vm.finishHotInit()
            toast(context.getString(R.string.anime_token_retry_tips))
            return
        }
        scope.launch {
            delay(1000)
            if (!tokenDialogVisible) {
                vm.finishHotInit()
                return@launch
            }
            retryCount++
            val username = vm.mRegisteredUsername
            val password = vm.mRegisteredPassword
            if (username == null || password == null) vm.rotateHotHost()
            if (username != null && password != null) {
                vm.input(AnimeIntent.LoginIntent(username, password))
            } else {
                vm.input(AnimeIntent.RegIntent(vm.genReg()))
            }
            toast(context.getString(R.string.anime_token_retrying))
        }
    }

    /** 点条目：token 为空先走初始化，初始化完成后用户再点一次才跳 */
    fun openInfo(
        pathword: String,
        name: String,
    ) {
        if (MangaXPreferencesConfig.mHotToken.isEmpty()) {
            cancelTokenDialog = false
            tokenDialogVisible = true
            // 上一次尝试可能没走完就离开了页面，标记还挂着；这里强制重来一轮，
            // 否则弹窗会显示但不再发任何请求（表现为"一直初始化"）
            vm.finishHotInit()
            vm.mHotInitInFlight = true
            retryCount = 0
            vm.input(AnimeIntent.RegIntent(vm.genReg()))
            return
        }
        onAnimeInfo(pathword, name)
    }

    fun openSiteDialog() {
        // currentSite 用"当前 host 的 base64"：内置站点列表本身就是 base64 编码的 host，
        // 直接比对才能在弹窗里把正在用的站点高亮出来
        val currentHost = MangaXStrings.URL.HotManga.removePrefix("https://")
        siteDialogState =
            AnimeSiteDialogUiState(
                visible = true,
                staticSites = vm.getSiteList(),
                currentSite =
                    android.util.Base64
                        .encodeToString(currentHost.toByteArray(), android.util.Base64.NO_WRAP)
                        .trimEnd('='),
                currentHost = currentHost,
                loading = true,
            )
        vm.input(AnimeIntent.AnimeSiteIntent())
    }

    // 首次进入：类别选项（VM 里缓存）+ 首屏数据
    LaunchedEffect(vm) {
        if (vm.mCategories.isEmpty()) {
            runCatching { vm.loadCategories() }
        }
        // 只认分页流是否建立：筛选结果为 0 条时总数也是 0，不能据此在返回时重复请求
        if (vm.mAnimePagerFlow == null) {
            vm.setOrder(orderOf(sortByHot, ascending))
            vm.setYear(if (yearIndex == 0) "" else yearLabels.getOrNull(yearIndex).orEmpty())
            vm.setTheme(
                vm.mCategories
                    .getOrNull(categoryIndex - 1)
                    ?.pathWord
                    .orEmpty(),
            )
            vm.input(AnimeIntent.DiscoverPageIntent())
        }
    }

    // 观察回包：分页结果 / 初始化 / 站点列表
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is AnimeIntent.DiscoverPageIntent -> {
                    intent.mViewState
                        .doOnSuccess {
                            isLoading = false
                            isError = false
                        }.doOnError { _, _ ->
                            isLoading = false
                            // 一条数据都没有时才整屏报错；已有内容就只停掉加载态
                            if (itemCount == 0) isError = true
                        }
                }

                // 注册成功后必须接着登录：onRegIntent 只把凭据记在 VM 里，不会自己发登录请求，
                // 少了这一步 token 永远为空，弹窗就停在"正在初始化"
                is AnimeIntent.RegIntent -> {
                    intent.mViewState
                        .doOnSuccess {
                            val username = vm.mRegisteredUsername
                            val password = vm.mRegisteredPassword
                            if (username != null && password != null) {
                                vm.input(AnimeIntent.LoginIntent(username, password))
                            } else {
                                onRetryError()
                            }
                        }.doOnError { _, _ -> onRetryError() }
                }

                is AnimeIntent.LoginIntent -> {
                    intent.mViewState
                        .doOnSuccess {
                            if (!MangaXPreferencesConfig.mHotToken.isEmpty() && tokenDialogVisible) {
                                tokenDialogVisible = false
                                vm.finishHotInit()
                                successFeedback(context.getString(R.string.anime_token_ok))
                            }
                        }.doOnError { _, _ -> onRetryError() }
                }

                is AnimeIntent.AnimeSiteIntent -> {
                    val sites =
                        intent.siteResp
                            ?.mApi
                            ?.flatten()
                            .orEmpty()
                    siteDialogState =
                        siteDialogState.copy(
                            loading = false,
                            error = sites.isEmpty(),
                            dynamicSites = sites,
                        )
                }

                else -> Unit
            }
        }
    }

    val pager = vm.mAnimePagerFlow
    val items = pager?.collectAsLazyPagingItems()
    SideEffect {
        itemCount = items?.itemCount ?: 0
        pagingRef.value = items
    }
    LaunchedEffect(items?.loadState?.refresh) {
        val state = items?.loadState?.refresh ?: return@LaunchedEffect
        if (state is LoadState.NotLoading || state is LoadState.Error) {
            isLoading = false
        }
    }
    // 下拉刷新只刷新现有 LazyPagingItems（保留旧内容避免白屏闪烁），
    // 并等 refresh 状态真正经历 Loading 再收起指示器（含最短显示时长保证可见反馈）。
    LaunchedEffect(userRefreshing) {
        if (!userRefreshing) return@LaunchedEffect
        val startMs = SystemClock.elapsedRealtime()
        withTimeoutOrNull(1200L) {
            snapshotFlow { pagingRef.value?.loadState?.refresh }.first { it is LoadState.Loading }
        }
        if (pagingRef.value?.loadState?.refresh is LoadState.Loading) {
            withTimeoutOrNull(15000L) {
                snapshotFlow { pagingRef.value?.loadState?.refresh }.first { it !is LoadState.Loading }
            }
        }
        val remain = 450L - (SystemClock.elapsedRealtime() - startMs)
        if (remain > 0L) delay(remain)
        userRefreshing = false
        isLoading = false
    }

    val grid = WorkView.Browse.grid
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            userRefreshing = true
            isError = false
            val current = items
            if (current != null && vm.discoverQuery?.order == orderOf(sortByHot, ascending)) {
                current.refresh()
            } else {
                vm.input(AnimeIntent.DiscoverPageIntent())
            }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        if (items == null && shouldShowLoadingSkeleton(false, isLoading || userRefreshing, isError)) {
            LoadingSkeletonGrid(grid = grid)
        } else if (items == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                BrowseGridStatus(
                    refresh = null,
                    loading = isLoading || userRefreshing,
                    failed = isError,
                    onRetry = {
                        isLoading = true
                        isError = false
                        vm.input(AnimeIntent.DiscoverPageIntent())
                    },
                )
            }
        } else {
            val reversed =
                vm.discoverQuery?.isReversedFor(orderOf(sortByHot, ascending)) == true &&
                    items.itemSnapshotList.isFullyLoaded(items.loadState.source)
            val rows =
                rememberBrowseGridRows(
                    filterKey = MangaXStrings.URL.HotManga to vm.discoverQuery?.copy(order = ""),
                    snapshot = items.itemSnapshotList,
                    refresh = items.loadState.refresh,
                    reverse = reversed.takeIf { it || vm.discoverQuery?.order == orderOf(sortByHot, ascending) },
                    gridState = gridState,
                )
            val skeleton =
                shouldShowLoadingSkeleton(
                    rows.size > 0,
                    isLoading || userRefreshing || items.loadState.refresh is LoadState.Loading,
                    isError || items.loadState.refresh is LoadState.Error,
                )
            BrowseGridContainer(
                waiting = rows.waiting && !userRefreshing,
                onRetry = if (rows.failed) items::retry else null,
            ) {
                LazyVerticalGrid(
                    columns = rememberWorkGridCells(grid),
                    state = rememberLoadingGridState(gridState, skeleton),
                    userScrollEnabled = !skeleton,
                    contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 三行筛选随列表滚动（与漫画 / 轻小说 tab 一致，不置顶）
                    item(key = "anime-browse-filters", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            FilterChoiceRow(
                                horizontalPadding = 0.dp,
                                title = stringResource(R.string.anime_category),
                                titlePeers = animeFilterTitles(),
                                allLabel = allLabel,
                                options = categories.map { it.name },
                                selected = categoryIndex,
                                onSelect = { index, _ ->
                                    categoryIndex = index
                                    vm.setTheme(if (index == 0) "" else categories.getOrNull(index - 1)?.pathWord.orEmpty())
                                    updateAnime()
                                },
                            )
                            FilterChoiceRow(
                                horizontalPadding = 0.dp,
                                title = stringResource(R.string.anime_year),
                                titlePeers = animeFilterTitles(),
                                allLabel = allLabel,
                                options = yearLabels.drop(1),
                                selected = yearIndex,
                                onSelect = { index, label ->
                                    yearIndex = index
                                    vm.setYear(if (index == 0) "" else label)
                                    updateAnime()
                                },
                            )
                            SortRowWithSite(
                                sortByHot = sortByHot,
                                ascending = ascending,
                                onToggleField = { hot ->
                                    sortByHot = hot
                                    vm.setOrder(orderOf(hot, ascending))
                                    updateAnime()
                                },
                                onToggleDirection = {
                                    ascending = !ascending
                                    vm.setOrder(orderOf(sortByHot, ascending))
                                    updateAnime(directionChanged = true)
                                },
                                onSiteClick = { openSiteDialog() },
                            )
                        }
                    }

                    items(
                        count = rows.size,
                        key = rows.keys { item -> "anime-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
                    ) { index ->
                        val item = rows.read(index, items.itemSnapshotList) { items[it] }
                        if (item != null) {
                            ComicListCard(
                                state =
                                    ComicCardUiState(
                                        name = item.mName.orEmpty(),
                                        hot = formatHotValue(item.mPopular),
                                        time = item.mYears,
                                        timeLabel = R.string.anime_year,
                                        cover = item.mCover.orEmpty(),
                                    ),
                                onClick = { openInfo(item.mPathWord.orEmpty(), item.mName.orEmpty()) },
                                modifier = Modifier.fillMaxWidth(),
                                grid = grid,
                            )
                        } else {
                            AnimeCardPlaceholder(items, grid = grid)
                        }
                    }

                    if (skeleton) {
                        loadingSkeletonItems(grid)
                    } else if (rows.size == 0) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            BrowseGridStatus(
                                refresh = items.loadState.refresh,
                                loading = isLoading || userRefreshing,
                                failed = isError,
                                onRetry = {
                                    if (items.loadState.refresh is LoadState.Error) {
                                        items.retry()
                                        isError = false
                                    } else {
                                        isLoading = true
                                        isError = false
                                        vm.input(AnimeIntent.DiscoverPageIntent())
                                    }
                                },
                            )
                        }
                    } else {
                        browseGridFooter(items.loadState.append) { items.retry() }
                    }
                }
            }
        }
    }

    // 类别 / 年份弹窗：与番剧详情页同一份实现
    if (categoryDialogVisible) {
        CategoryDialog(
            categories = categories,
            selected = categoryIndex,
            onPick = { index, category ->
                categoryDialogVisible = false
                categoryIndex = index
                vm.setTheme(category?.pathWord.orEmpty())
                updateAnime()
            },
            onDismiss = { categoryDialogVisible = false },
        )
    }
    if (yearDialogVisible) {
        YearDialog(
            selected = yearIndex,
            onPick = { index, label ->
                yearDialogVisible = false
                yearIndex = index
                vm.setYear(if (label == allLabel) "" else label)
                updateAnime()
            },
            onDismiss = { yearDialogVisible = false },
        )
    }

    AnimeSiteDialog(
        state = siteDialogState,
        onPickStatic = { index ->
            MangaXStrings.URL.setHotMangaUrl(vm.getSite(index) ?: return@AnimeSiteDialog)
            MangaXPreferencesConfig.saveHotMangaSite(MangaXStrings.URL.HotManga)
            siteDialogState = siteDialogState.copy(visible = false)
            // 换了后端：旧分页不再适用，重新拉第一页
            updateAnime()
        },
        onPickDynamic = { url ->
            MangaXStrings.URL.setHotMangaUrl(url)
            siteDialogState = siteDialogState.copy(visible = false)
            updateAnime()
        },
        onReload = {
            siteDialogState = siteDialogState.copy(loading = true, error = false)
            vm.input(AnimeIntent.AnimeSiteIntent())
        },
        onDismiss = { siteDialogState = siteDialogState.copy(visible = false) },
    )

    AnimeTokenDialog(
        visible = tokenDialogVisible,
        onClose = {
            cancelTokenDialog = true
            tokenDialogVisible = false
            vm.finishHotInit()
        },
    )
}

/** 番剧排序字段：与漫画 / 轻小说的 ordering 取值一致，空串以外的部分由升/降序决定前缀 */
internal fun orderOf(
    hot: Boolean,
    ascending: Boolean,
): String {
    val field = if (hot) "popular" else "datetime_updated"
    return if (ascending) field else "-$field"
}

/** 排序行 + 右对齐的站点按钮（站点是线路选择，不是筛选条件） */
@Composable
private fun SortRowWithSite(
    sortByHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: () -> Unit,
    onSiteClick: () -> Unit,
) {
    com.crow.mangax.ui.compose.SortRow(
        view = WorkView.Browse,
        sortLabel = stringResource(R.string.anime_sort),
        titlePeers = animeFilterTitles(),
        horizontalPadding = 0.dp,
        updateTimeLabel = stringResource(mangaR.string.mangax_update_time),
        hotLabel = stringResource(mangaR.string.mangax_hot),
        byHot = sortByHot,
        ascending = ascending,
        onToggleField = onToggleField,
        onToggleDirection = { onToggleDirection() },
        siteButton = {
            TextButton(
                onClick = onSiteClick,
                modifier = Modifier.widthIn(max = 104.dp),
            ) {
                Text(
                    text = stringResource(R.string.anime_site_setting),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        },
    )
}

/** 番剧分类、年份与排序使用同组标题宽度。 */
@Composable
internal fun animeFilterTitles(): List<String> =
    listOf(
        stringResource(R.string.anime_category),
        stringResource(R.string.anime_year),
        stringResource(R.string.anime_sort),
    )

/**
 * 与 [ComicListCard] 等高的占位卡片。
 *
 * 空槽高度必须和真实卡片一致，否则网格会在一帧内组合出全部占位并连续触发 Prepend。
 * 向前加载失败时在占位中央给重试按钮，让用户能恢复被中断的翻页。
 */
@Composable
internal fun AnimeCardPlaceholder(
    paging: LazyPagingItems<*>,
    modifier: Modifier = Modifier,
    grid: Boolean = true,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (grid) WorkGridPlaceholder() else WorkListCardPlaceholder()
        if (paging.loadState.prepend is LoadState.Error) {
            BrowsePageRetry { paging.retry() }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

@Composable
private fun animeMatchedSp(
    @DimenRes id: Int,
): TextUnit = resourceTextSize(id)
