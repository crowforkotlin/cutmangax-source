package com.crow.module_discover.ui.compose

import androidx.compose.ui.unit.dp

import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.platform.LocalConfiguration

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.animation.core.tween

import androidx.compose.animation.core.animateFloatAsState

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import org.koin.androidx.compose.koinViewModel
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
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val vm: DiscoverViewModel = koinViewModel()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // 分类标签与首屏数据：VM 里已经有了就不重复请求（从详情返回时不要重拉）
    LaunchedEffect(vm) {
        if (vm.mComicTagResp == null) vm.input(DiscoverIntent.GetComicTag())
        if (vm.mNovelTagResp == null) vm.input(DiscoverIntent.GetNovelTag())
        if (vm.mDiscoverComicHomeFlowPager == null) vm.input(DiscoverIntent.GetComicHome())
        if (vm.mDiscoverNovelHomeFlowPager == null) vm.input(DiscoverIntent.GetNovelHome())
    }

    Column(modifier = Modifier.fillMaxSize()) {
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
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由外壳统一给（AppRoot 的 Scaffold 已消费），这里再吃一次会顶下去一整条
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.discover_comic), fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.discover_novel), fontWeight = FontWeight.Bold) },
            )
        }
        // 两个标签页**都常驻组合**：数据各加载一次，切换只是横向平移。
        // 用 AnimatedContent 会因为目标内容重新组合而重新收集分页流（表现为「先卡在旧内容再闪一下」），
        // 这里改成两个始终存在的图层，切换时只动 translationX，列表与滚动位置都原样保留
        val progress by animateFloatAsState(
            targetValue = tab.toFloat(),
            animationSpec = tween(240),
            label = "browseTab",
        )
        val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = -progress * widthPx },
            ) {
                ComicPane(vm, onComicInfo)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = (1f - progress) * widthPx },
            ) {
                NovelPane(vm, onNovelInfo)
            }
        }
    }
}

/** 漫画：类别 + 地区 + 排序 */
@Composable
private fun ComicPane(vm: DiscoverViewModel, onComicInfo: (name: String, pathword: String) -> Unit) {
    val tag = vm.mComicTagResp
    val convert = MangaXPreferencesConfig.mChineseConvert
    val rawThemes = remember(tag) { tag?.theme.orEmpty().take(25) }
    val rawRegions = remember(tag) { tag?.top.orEmpty().take(25) }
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

    var themeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = 全部
    var regionIndex by rememberSaveable { mutableIntStateOf(0) }
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    // 网格滚动位置随返回栈保存：从详情返回不再回到顶部
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    fun apply() {
        vm.setTheme(themePaths.getOrNull(themeIndex - 1).orEmpty())
        vm.setRegion(regionPaths.getOrNull(regionIndex - 1).orEmpty())
        vm.setOrder(orderParam(hot = sortByHot, ascending = ascending))
        vm.input(DiscoverIntent.GetComicHome())
    }

    val pager = vm.mDiscoverComicHomeFlowPager
    val items = pager?.collectAsLazyPagingItems()
    PaneGrid(
        items = items,
        gridState = gridState,
        onRefresh = { vm.input(DiscoverIntent.GetComicHome()) },
        filters = {
            // 类别接口失败时给一句可读提示；成功时不占版面
            vm.mNovelTagError?.let {
                Text(
                    text = stringResource(R.string.discover_tag_failed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                )
            }
            FilterRow(
                titleRes = R.string.discover_tag,
                allLabel = stringResource(mangaR.string.mangax_all),
                options = themes,
                selectedIndex = themeIndex,
                onSelect = { themeIndex = it; apply() },
            )
            FilterRow(
                titleRes = R.string.discover_location,
                allLabel = stringResource(mangaR.string.mangax_all),
                options = regions,
                selectedIndex = regionIndex,
                onSelect = { regionIndex = it; apply() },
            )
            SortRow(
                byHot = sortByHot,
                ascending = ascending,
                onToggleField = { sortByHot = it; apply() },
                onToggleDirection = { ascending = it; apply() },
            )
        },
        itemContent = { item ->
            ComicListCard(
                state = ComicCardUiState(
                    name = item.mName.orEmpty(),
                    hot = formatHotValue(item.mPopular),
                    time = item.mDatetimeUpdated.orEmpty(),
                    cover = item.mImageUrl.orEmpty(),
                ),
                onClick = { onComicInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

/** 轻小说：接口只支持类别与排序，没有地区 */
@Composable
private fun NovelPane(vm: DiscoverViewModel, onNovelInfo: (name: String, pathword: String) -> Unit) {
    val tag = vm.mNovelTagResp
    val convert = MangaXPreferencesConfig.mChineseConvert
    val rawThemes = remember(tag) { tag?.mTheme.orEmpty().take(25) }
    val themePaths = remember(rawThemes) { rawThemes.map { it.pathWord.orEmpty() } }
    var themes by remember(rawThemes) { mutableStateOf(rawThemes.map { it.name }) }
    LaunchedEffect(rawThemes, convert) {
        themes = if (convert) rawThemes.map { MangaXChineseConverter.convert(it.name) } else rawThemes.map { it.name }
    }

    var themeIndex by rememberSaveable { mutableIntStateOf(0) }
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    fun apply() {
        vm.setNovelTheme(themePaths.getOrNull(themeIndex - 1).orEmpty())
        vm.setOrder(orderParam(hot = sortByHot, ascending = ascending))
        vm.input(DiscoverIntent.GetNovelHome())
    }

    val pager = vm.mDiscoverNovelHomeFlowPager
    val items = pager?.collectAsLazyPagingItems()
    PaneGrid(
        items = items,
        gridState = gridState,
        onRefresh = { vm.input(DiscoverIntent.GetNovelHome()) },
        filters = {
            // 类别接口失败时给一句可读提示；成功时不占版面
            vm.mNovelTagError?.let {
                Text(
                    text = stringResource(R.string.discover_tag_failed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                )
            }
            FilterRow(
                titleRes = R.string.discover_tag,
                allLabel = stringResource(mangaR.string.mangax_all),
                options = themes,
                selectedIndex = themeIndex,
                onSelect = { themeIndex = it; apply() },
            )
            SortRow(
                byHot = sortByHot,
                ascending = ascending,
                onToggleField = { sortByHot = it; apply() },
                onToggleDirection = { ascending = it; apply() },
            )
        },
        itemContent = { item ->
            ComicListCard(
                state = ComicCardUiState(
                    name = item.mName.orEmpty(),
                    hot = formatHotValue(item.mPopular),
                    time = item.mDatetimeUpdated.orEmpty(),
                    cover = item.mImageUrl.orEmpty(),
                ),
                onClick = { onNovelInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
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
    items: LazyPagingItems<T>?,
    gridState: LazyGridState,
    onRefresh: () -> Unit,
    filters: @Composable () -> Unit,
    itemContent: @Composable (T) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val refreshing = items.loadState.refresh is LoadState.Loading && items.itemCount == 0
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            columns = MangaXGrid.resolveCells(LocalContext.current),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            // 三行筛选必须放进 Column 里再交给网格：直接 `filters()` 会把三个子项叠在同一处
            item(span = { GridItemSpan(maxLineSpan) }) { Column { filters() } }
            items(count = items.itemCount) { index ->
                val item = items[index]
                if (item != null) itemContent(item)
            }
            // 分页页脚：加载中转圈、失败可重试，独占一整行
            val append = items.loadState.append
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

                            is LoadState.Error -> TextButton(onClick = { items.retry() }) {
                                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一行可横向滑动的标签：行首小字 + chips，与排序行同一套排布 */
@Composable
private fun FilterRow(
    titleRes: Int,
    allLabel: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = dimensionResource(baseR.dimen.base_dp10),
                top = dimensionResource(baseR.dimen.base_dp2_5),
                end = dimensionResource(baseR.dimen.base_dp10),
            ),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            item {
                FilterChip(
                    selected = selectedIndex == 0,
                    onClick = { if (selectedIndex != 0) onSelect(0) },
                    label = { Text(allLabel, fontWeight = FontWeight.Bold) },
                )
            }
            itemsIndexed(options) { index, label ->
                FilterChip(
                    selected = index + 1 == selectedIndex,
                    onClick = { if (index + 1 != selectedIndex) onSelect(index + 1) },
                    label = { Text(label, fontWeight = FontWeight.Bold) },
                )
            }
        }
    }
}

/** 排序行：更新时间 / 热度 + 升 / 降 */
@Composable
private fun SortRow(
    byHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = dimensionResource(baseR.dimen.base_dp10),
                top = dimensionResource(baseR.dimen.base_dp2_5),
                end = dimensionResource(baseR.dimen.base_dp10),
            ),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.discover_sort),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilterChip(
            selected = !byHot,
            onClick = { if (byHot) onToggleField(false) },
            label = { Text(stringResource(R.string.discover_update_time), fontWeight = FontWeight.Bold) },
        )
        FilterChip(
            selected = byHot,
            onClick = { if (!byHot) onToggleField(true) },
            label = { Text(stringResource(R.string.discover_hot), fontWeight = FontWeight.Bold) },
        )
        TextButton(onClick = { onToggleDirection(!ascending) }) {
            Text(
                text = stringResource(
                    if (ascending) R.string.discover_order_asc else R.string.discover_order_desc,
                ),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * 排序参数：`-` 前缀表示降序。
 *
 * 字段名与站点 `ordering` 取值一致（`datetime_updated` / `popular`），
 * ViewModel 的默认值也是 `-datetime_updated`，所以这里按同一套拼。
 */
private fun orderParam(hot: Boolean, ascending: Boolean): String {
    val field = if (hot) "popular" else "datetime_updated"
    return if (ascending) field else "-$field"
}
