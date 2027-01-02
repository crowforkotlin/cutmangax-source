package com.crow.module_discover.ui.compose

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.paging.isFullyLoaded
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.BrowseGridContainer
import com.crow.mangax.ui.compose.BrowseGridStatus
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.mangax.ui.compose.FilterChoiceRow
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.mangax.ui.compose.animation.TabSlidePager
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.browseGridFooter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.mangax.ui.compose.card.workListNames
import com.crow.mangax.ui.compose.card.workNames
import com.crow.mangax.ui.compose.loadingSkeletonItems
import com.crow.mangax.ui.compose.rememberBrowseGridRows
import com.crow.mangax.ui.compose.rememberLoadingGridState
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_discover.R
import com.crow.module_discover.ui.viewmodel.DiscoverQuery
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import com.crow.module_discover.ui.viewmodel.canReverseTo
import com.crow.module_discover.ui.viewmodel.resolveBrowseQuery
import com.crow.module_discover.ui.viewmodel.visibleBrowseTags
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 浏览页：漫画与轻小说合成一个一级页面，用顶部标签切换。
 *
 * 两个标签除了数据源之外链路完全相同（分页网格 + 类别/排序筛选 + 详情页），所以并成一页，
 * 抽屉里原本单独的「轻小说」入口随之取消。
 *
 * 筛选区放在网格自己的头部（`item(span = full)`）：横屏时屏幕高度紧张，
 * 固定一坨筛选会吃掉大半可视区，跟着列表滚出去才合理。
 *
 * 筛选的排布按「一行一件事」：`类别 | chips`、`地区 | chips`、`排序 | chips + 升降序`，
 * 行首小字标题与排序行同款，不再单独占一行。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseRoute(
    active: Boolean,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onOpenSearch: () -> Unit,
    /** 番剧 tab 的内容由 module_anime 提供：两个模块互不依赖，由外壳注入 */
    animePane: (@Composable (Int?) -> Unit)? = null,
    retopRequest: Int = 0,
) {
    val vm: DiscoverViewModel = koinViewModel()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 三个标签页访问过就常驻组合：数据各加载一次，切换只是横向平移。
    // 但不能一进来就把三个 pane 全组合起来 —— 每个 pane 都有自己的分页流、三行筛选和网格，
    // 首次进入会同时布局三份列表（番剧 pane 还会拉类别、检查番剧账号），切页那一帧就卡。
    // 所以用位掩码记录"访问过哪些 tab"，只组合访问过的：切回来仍是原来的组合，不会重建。
    // 选择时同步登记，首次选中的新页当帧就挂载，不能等 LaunchedEffect 晚一帧。
    var visitedMask by rememberSaveable { mutableIntStateOf(1 shl tab) }
    val selectTab: (Int) -> Unit = { index ->
        if (index != tab) {
            visitedMask = visitedMask or (1 shl index)
            tab = index
        }
    }
    // 仅加载当前页标签，分页由当前筛选条件建立。
    LaunchedEffect(vm, active, tab) {
        if (active) {
            when (tab) {
                0 -> vm.loadComicTags()
                1 -> vm.loadNovelTags()
                else -> Unit
            }
        }
    }

    // 横滑挂到根 Column：标签与筛选区起滑也先由本页识别；
    // 列表消费横滑/竖滚时退出，首尾向外滑不消费，才交给外层主页。
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .tabSwipe(
                    tabCount = if (animePane != null) 3 else 2,
                    selectedIndex = tab,
                    onTabSelect = selectTab,
                ),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.discover_browse),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            actions = {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_search),
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由外壳统一给（AppRoot 的 Scaffold 已消费），这里再吃一次会顶下去一整条
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { selectTab(0) },
                text = { Text(stringResource(R.string.discover_comic), fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = tab == 1,
                onClick = { selectTab(1) },
                text = { Text(stringResource(R.string.discover_novel), fontWeight = FontWeight.Bold) },
            )
            if (animePane != null) {
                Tab(
                    selected = tab == 2,
                    onClick = { selectTab(2) },
                    text = { Text(stringResource(R.string.discover_anime), fontWeight = FontWeight.Bold) },
                )
            }
        }
        // 选中页的位一定并入挂载集合，避免状态恢复或登记慢一拍时出现空白帧
        val mountedMask = visitedMask or (1 shl tab)
        val mountedIndices =
            buildList {
                if (mountedMask and 1 != 0) add(0)
                if (mountedMask and 2 != 0) add(1)
                if (animePane != null && mountedMask and 4 != 0) add(2)
            }
        TabSlidePager(
            selectedIndex = tab,
            mountedIndices = mountedIndices,
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            if (index == 0) {
                // 仅当前可见标签拿到请求号，隐藏标签传 null 不挂载回顶监听
                ComicPane(vm, onComicInfo, retopRequest.takeIf { tab == 0 }, active && tab == 0)
            } else if (index == 1) {
                NovelPane(vm, onNovelInfo, retopRequest.takeIf { tab == 1 }, active && tab == 1)
            } else if (animePane != null) {
                animePane(retopRequest.takeIf { tab == 2 })
            }
        }
    }
}

/** 漫画：类别 + 地区 + 排序 */
@Composable
private fun ComicPane(
    vm: DiscoverViewModel,
    onComicInfo: (name: String, pathword: String) -> Unit,
    retopRequest: Int?,
    active: Boolean,
) {
    val grid = WorkView.Browse.grid
    val tag = vm.mComicTagResp
    val convert = MangaXPreferencesConfig.mChineseConvert
    var themePath by rememberSaveable { mutableStateOf("") }
    var regionPath by rememberSaveable { mutableStateOf("") }
    val allThemePaths = remember(tag) { tag?.theme.orEmpty().map { it.mPathWord.orEmpty() } }
    val allRegionPaths = remember(tag) { tag?.top.orEmpty().map { it.mPathWord.orEmpty() } }
    val rawThemes = remember(tag, themePath) { visibleBrowseTags(tag?.theme.orEmpty(), themePath) { it.mPathWord.orEmpty() } }
    val rawRegions = remember(tag, regionPath) { visibleBrowseTags(tag?.top.orEmpty(), regionPath) { it.mPathWord.orEmpty() } }
    val themePaths = remember(rawThemes) { rawThemes.map { it.mPathWord.orEmpty() } }
    val regionPaths = remember(rawRegions) { rawRegions.map { it.mPathWord.orEmpty() } }
    // 繁体转简体是挂起调用：只能在协程里转换，然后把结果写回状态
    var themes by remember(rawThemes) { mutableStateOf(rawThemes.map { it.mName }) }
    var regions by remember(rawRegions) { mutableStateOf(rawRegions.map { it.mName }) }
    LaunchedEffect(rawThemes, convert) {
        themes = if (convert) rawThemes.map { MangaXChineseConverter.convert(it.mName) } else rawThemes.map { it.mName }
    }
    LaunchedEffect(rawRegions, convert) {
        regions = if (convert) rawRegions.map { MangaXChineseConverter.convert(it.mName) } else rawRegions.map { it.mName }
    }

    val themeIndex = if (themePath.isEmpty()) 0 else themePaths.indexOf(themePath) + 1
    val regionIndex = if (regionPath.isEmpty()) 0 else regionPaths.indexOf(regionPath) + 1
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    // 网格滚动位置随返回栈保存：从详情返回不再回到顶部
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    // 仅当前可见时传入请求号才挂载回顶监听；隐藏即取消并移除，重进以当前请求号初始化不重放
    if (retopRequest != null) {
        RetopOnRequest(retopRequest, gridState)
    }
    val pager = vm.mDiscoverComicHomeFlowPager
    val items = pager?.collectAsLazyPagingItems()
    val requested = DiscoverQuery(orderParam(hot = sortByHot, ascending = ascending), themePath, regionPath)
    val reverse = pager != null && vm.currentComicQuery.canReverseTo(requested) && items?.isComplete() == true
    LaunchedEffect(active, tag, themePath, regionPath, sortByHot, ascending) {
        val query =
            resolveBrowseQuery(
                active,
                DiscoverQuery(orderParam(hot = sortByHot, ascending = ascending), themePath, regionPath),
                allThemePaths.takeIf { tag != null },
                allRegionPaths.takeIf { tag != null },
            ) ?: return@LaunchedEffect
        themePath = query.theme
        regionPath = query.region
        if (pager === vm.mDiscoverComicHomeFlowPager && items?.isComplete() == true && vm.currentComicQuery.canReverseTo(query)) {
            return@LaunchedEffect
        }
        vm.syncComicQuery(query)
    }

    PaneGrid(
        filterKey = vm.currentComicQuery.copy(order = ""),
        active = active,
        grid = grid,
        items = items,
        gridState = gridState,
        onRetryTags = { if (vm.mComicTagResp == null) vm.loadComicTags(retry = true) },
        onRefresh = { if (items == null || reverse) vm.syncComicQuery(requested) else items.refresh() },
        reverse = reverse.takeIf { it || vm.currentComicQuery == requested },
        filters = {
            if (vm.comicTagsFailed) {
                BrowseInlineError(message = stringResource(R.string.discover_tag_failed), onRetry = { vm.loadComicTags(retry = true) })
            }
            if (!vm.comicTagsFailed) {
                FilterRow(
                    horizontalPadding = 0.dp,
                    titleRes = R.string.discover_tag,
                    allLabel = stringResource(mangaR.string.mangax_all),
                    options = themes,
                    selectedIndex = themeIndex,
                    onSelect = {
                        themePath = themePaths.getOrNull(it - 1).orEmpty()
                    },
                )
                FilterRow(
                    horizontalPadding = 0.dp,
                    titleRes = R.string.discover_location,
                    allLabel = stringResource(mangaR.string.mangax_all),
                    options = regions,
                    selectedIndex = regionIndex,
                    onSelect = {
                        regionPath = regionPaths.getOrNull(it - 1).orEmpty()
                    },
                )
            }
            SortRow(
                view = WorkView.Browse,
                horizontalPadding = 0.dp,
                byHot = sortByHot,
                ascending = ascending,
                onToggleField = {
                    sortByHot = it
                },
                onToggleDirection = {
                    gridState.retainVisiblePosition()
                    ascending = it
                },
            )
        },
        itemContent = { item ->
            ComicListCard(
                state =
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                        author = workNames(item.mAuthor) { it.mName },
                        categories = workListNames(grid, item.mTheme) { it.mName },
                    ),
                onClick = { onComicInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                modifier = Modifier.fillMaxWidth(),
                grid = grid,
            )
        },
        keyOf = { item -> "browse-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
    )
}

/** 轻小说：接口只支持类别与排序，没有地区 */
@Composable
private fun NovelPane(
    vm: DiscoverViewModel,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    retopRequest: Int?,
    active: Boolean,
) {
    val grid = WorkView.Browse.grid
    val tag = vm.mNovelTagResp
    val convert = MangaXPreferencesConfig.mChineseConvert
    var themePath by rememberSaveable { mutableStateOf("") }
    val allThemePaths = remember(tag) { tag?.mTheme.orEmpty().map { it.pathWord.orEmpty() } }
    val rawThemes = remember(tag, themePath) { visibleBrowseTags(tag?.mTheme.orEmpty(), themePath) { it.pathWord.orEmpty() } }
    val themePaths = remember(rawThemes) { rawThemes.map { it.pathWord.orEmpty() } }
    var themes by remember(rawThemes) { mutableStateOf(rawThemes.map { it.name }) }
    LaunchedEffect(rawThemes, convert) {
        themes = if (convert) rawThemes.map { MangaXChineseConverter.convert(it.name) } else rawThemes.map { it.name }
    }

    val themeIndex = if (themePath.isEmpty()) 0 else themePaths.indexOf(themePath) + 1
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    // 仅当前可见时传入请求号才挂载回顶监听；隐藏即取消并移除，重进以当前请求号初始化不重放
    if (retopRequest != null) {
        RetopOnRequest(retopRequest, gridState)
    }
    val pager = vm.mDiscoverNovelHomeFlowPager
    val items = pager?.collectAsLazyPagingItems()
    val requested = DiscoverQuery(orderParam(hot = sortByHot, ascending = ascending), themePath)
    val reverse = pager != null && vm.currentNovelQuery.canReverseTo(requested) && items?.isComplete() == true
    LaunchedEffect(active, tag, themePath, sortByHot, ascending) {
        val query =
            resolveBrowseQuery(
                active,
                DiscoverQuery(orderParam(hot = sortByHot, ascending = ascending), themePath),
                allThemePaths.takeIf { tag != null },
            ) ?: return@LaunchedEffect
        themePath = query.theme
        if (pager === vm.mDiscoverNovelHomeFlowPager && items?.isComplete() == true && vm.currentNovelQuery.canReverseTo(query)) {
            return@LaunchedEffect
        }
        vm.syncNovelQuery(query)
    }

    PaneGrid(
        filterKey = vm.currentNovelQuery.copy(order = ""),
        active = active,
        grid = grid,
        items = items,
        gridState = gridState,
        onRetryTags = { if (vm.mNovelTagResp == null) vm.loadNovelTags(retry = true) },
        onRefresh = { if (items == null || reverse) vm.syncNovelQuery(requested) else items.refresh() },
        reverse = reverse.takeIf { it || vm.currentNovelQuery == requested },
        filters = {
            // 类别接口失败时给一句可读提示；成功时不占版面
            if (vm.novelTagsFailed) {
                BrowseInlineError(message = stringResource(R.string.discover_tag_failed), onRetry = { vm.loadNovelTags(retry = true) })
            }
            if (!vm.novelTagsFailed) {
                FilterRow(
                    horizontalPadding = 0.dp,
                    titleRes = R.string.discover_tag,
                    allLabel = stringResource(mangaR.string.mangax_all),
                    options = themes,
                    selectedIndex = themeIndex,
                    onSelect = {
                        themePath = themePaths.getOrNull(it - 1).orEmpty()
                    },
                )
            }
            SortRow(
                view = WorkView.Browse,
                horizontalPadding = 0.dp,
                byHot = sortByHot,
                ascending = ascending,
                onToggleField = {
                    sortByHot = it
                },
                onToggleDirection = {
                    gridState.retainVisiblePosition()
                    ascending = it
                },
            )
        },
        itemContent = { item ->
            ComicListCard(
                state =
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                        author = workNames(item.mAuthor) { it.mName },
                    ),
                onClick = { onNovelInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                modifier = Modifier.fillMaxWidth(),
                grid = grid,
            )
        },
        keyOf = { item -> "browse-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
    )
}

/**
 * 两个标签共用的网格宿主。
 *
 * 筛选区作为网格的第一个整行 item，随列表一起滚出屏幕（横屏时不再长期占位）；
 * 滚动状态由调用方传入，返回上一页后位置不丢。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Any> PaneGrid(
    active: Boolean,
    grid: Boolean,
    items: LazyPagingItems<T>?,
    gridState: LazyGridState,
    onRetryTags: () -> Unit,
    onRefresh: () -> Unit,
    reverse: Boolean?,
    filterKey: DiscoverQuery,
    filters: @Composable () -> Unit,
    itemContent: @Composable (T) -> Unit,
    keyOf: (T) -> Any,
) {
    if (items == null) {
        // 分页流还没建立时下拉只能重新发意图兜底；流建立后必须走 items.refresh() 保留锚点
        PullToRefreshBox(
            isRefreshing = false,
            onRefresh = {
                onRetryTags()
                onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            LoadingSkeletonGrid(grid = grid)
        }
        return
    }
    // 只有"用户下拉"才显示顶部指示器：切换筛选 / 首屏加载走页内转圈，
    // 否则下拉指示器会一闪（先出现再被列表撑回去），观感与番剧 tab 也不一致
    var userRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(userRefreshing, items) {
        if (!userRefreshing) return@LaunchedEffect
        val startMs = SystemClock.elapsedRealtime()
        withTimeoutOrNull(1200L) {
            snapshotFlow { items.loadState.refresh }.first { it is LoadState.Loading }
        }
        if (items.loadState.refresh is LoadState.Loading) {
            withTimeoutOrNull(15000L) {
                snapshotFlow { items.loadState.refresh }.first { it is LoadState.NotLoading || it is LoadState.Error }
            }
        }
        val remain = 450L - (SystemClock.elapsedRealtime() - startMs)
        if (remain > 0L) delay(remain)
        userRefreshing = false
    }
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            userRefreshing = true
            onRetryTags()
            onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        val rows =
            rememberBrowseGridRows(
                filterKey = filterKey,
                snapshot = items.itemSnapshotList,
                refresh = items.loadState.refresh,
                reverse = reverse,
                gridState = gridState,
            )
        val skeleton = rows.size == 0 && items.loadState.refresh is LoadState.Loading
        BrowseGridContainer(
            waiting = rows.waiting && !userRefreshing,
            onRetry = if (rows.failed) items::retry else null,
        ) {
            LazyVerticalGrid(
                columns = rememberWorkGridCells(grid),
                state = rememberLoadingGridState(gridState, skeleton),
                userScrollEnabled = !skeleton,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp),
                verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
            ) {
                // 三行筛选必须放进 Column 里再交给网格：直接 `filters()` 会把三个子项叠在同一处
                item(key = "browse-filters", span = { GridItemSpan(maxLineSpan) }) { Column { filters() } }
                // 仅无数据时由共用状态项承载加载、失败重试与空结果，避免多段整行占位
                if (skeleton) {
                    loadingSkeletonItems(grid)
                } else if (rows.size == 0) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        BrowseGridStatus(
                            refresh = items.loadState.refresh,
                            onRetry = { items.retry() },
                        )
                    }
                }
                items(
                    count = rows.size,
                    key = rows.keys(keyOf),
                ) { index ->
                    val item = rows.read(index, items.itemSnapshotList) { if (active) items[it] else items.peek(it) }
                    if (item != null) {
                        itemContent(item)
                    } else {
                        PanePlaceholder(items, grid = grid)
                    }
                }
                // 仅已有数据时展示分页页脚，避免空列表重复加载状态
                if (items.itemCount > 0) {
                    browseGridFooter(items.loadState.append) { items.retry() }
                }
            }
        }
    }
}

/** 与 [ComicListCard] 等高的占位卡片，prepend 失败时在中央给出重试入口。 */
@Composable
private fun PanePlaceholder(
    items: LazyPagingItems<*>,
    modifier: Modifier = Modifier,
    grid: Boolean = true,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (grid) WorkGridPlaceholder() else WorkListCardPlaceholder()
        if (items.loadState.prepend is LoadState.Error) {
            BrowsePageRetry { items.retry() }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

/** 发现页与分类页共用筛选行。 */
@Composable
internal fun FilterRow(
    titleRes: Int,
    allLabel: String,
    options: List<String>,
    selectedIndex: Int,
    horizontalPadding: Dp = 16.dp,
    onSelect: (Int) -> Unit,
) {
    FilterChoiceRow(
        title = stringResource(titleRes),
        titlePeers = browseFilterTitles(),
        allLabel = allLabel,
        options = options,
        selected = selectedIndex,
        horizontalPadding = horizontalPadding,
        onSelect = { index, _ -> onSelect(index) },
    )
}

/**
 * 排序参数：`-` 前缀表示降序。
 *
 * 字段名与站点 `ordering` 取值一致（`datetime_updated` / `popular`），
 * ViewModel 的默认值也是 `-datetime_updated`，所以这里按同一套拼。
 */
internal fun orderParam(
    hot: Boolean,
    ascending: Boolean,
): String {
    val field = if (hot) "popular" else "datetime_updated"
    return if (ascending) field else "-$field"
}

internal fun LazyPagingItems<*>.isComplete(): Boolean = itemSnapshotList.isFullyLoaded(loadState.source)
