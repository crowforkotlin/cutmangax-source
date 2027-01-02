package com.crow.module_discover.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.BrowseGridContainer
import com.crow.mangax.ui.compose.BrowseGridStatus
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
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
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.viewmodel.CategoryFilter
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import com.crow.module_discover.ui.viewmodel.canReverseTo
import com.crow.module_discover.ui.viewmodel.resolveBrowsePath
import com.crow.module_discover.ui.viewmodel.visibleBrowseTags
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 分类结果页：详情页点 tag 后钻取进来。
 *
 * 独立目的地而不是复用浏览页 —— 浏览页是一级页面，跳过去会覆盖用户原来的筛选与滚动位置，
 * 返回栈语义也不对（详情 → 分类 → 返回详情）。
 *
 * 漫画与小说各用一份独立分页流（`mCategoryFlowPager` / `mCategoryNovelFlowPager`），
 * 排序控件与浏览页共用 [SortRow]，保证两处样式一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryRoute(
    title: String,
    theme: String,
    initialOrdering: String,
    /** true = 轻小说分类（用小说的分页流），false = 漫画 */
    isNovel: Boolean,
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    author: String? = null,
) {
    val vm: DiscoverViewModel = koinViewModel()
    // 排序：字段（更新时间 / 热度）与方向（升 / 降），与浏览页同一套语义
    var sortByHot by rememberSaveable { mutableStateOf(initialOrdering.contains("popular")) }
    var ascending by rememberSaveable { mutableStateOf(!initialOrdering.startsWith("-")) }
    // 地区：与浏览页同款的一行 chips；轻小说接口没有地区参数，所以只在漫画分类页出现
    var region by rememberSaveable { mutableStateOf("") }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    // 分类页是独立目的地、VM 也是独立实例：浏览页那份 tags 不在这里，
    // 没拉过就先拉一次，否则地区候选只有「全部」
    LaunchedEffect(vm, isNovel) {
        if (!isNovel) vm.loadComicTags()
    }

    // 地区候选与浏览页同源，重排时按路径恢复选中项。
    val tag = vm.mComicTagResp
    val allRegions = remember(tag) { tag?.top.orEmpty().map { it.mPathWord.orEmpty() } }
    val rawRegions = remember(tag, region) { visibleBrowseTags(tag?.top.orEmpty(), region) { it.mPathWord.orEmpty() } }
    val regionPaths = remember(rawRegions) { rawRegions.map { it.mPathWord.orEmpty() } }
    val regionIndex = if (region.isEmpty()) 0 else regionPaths.indexOf(region) + 1
    var regions by remember(rawRegions) { mutableStateOf(rawRegions.map { it.mName }) }
    LaunchedEffect(rawRegions, MangaXPreferencesConfig.mChineseConvert) {
        regions =
            if (MangaXPreferencesConfig.mChineseConvert) {
                rawRegions.map { MangaXChineseConverter.convert(it.mName) }
            } else {
                rawRegions.map { it.mName }
            }
    }

    val comicPager = vm.mCategoryFlowPager
    val novelPager = vm.mCategoryNovelFlowPager
    val comicItems = if (!isNovel) comicPager?.collectAsLazyPagingItems() else null
    val novelItems = if (isNovel) novelPager?.collectAsLazyPagingItems() else null
    val paging = if (isNovel) novelItems else comicItems
    val requested =
        CategoryFilter(
            isNovel,
            theme,
            orderParam(hot = sortByHot, ascending = ascending),
            if (isNovel) "" else region,
            author?.takeIf { it.isNotBlank() }.orEmpty(),
        )
    val reverse = vm.mCategoryKey?.canReverseTo(requested) == true && paging?.isComplete() == true

    // 标签未到时使用已保存的地区，确认失效后才恢复全部。
    LaunchedEffect(theme, author, sortByHot, ascending, isNovel, region, tag) {
        val selectedRegion = if (isNovel) "" else resolveBrowsePath(region, allRegions.takeIf { tag != null })
        if (!isNovel) region = selectedRegion
        val ordering = orderParam(hot = sortByHot, ascending = ascending)
        val key = CategoryFilter(isNovel, theme, ordering, selectedRegion, author?.takeIf { it.isNotBlank() }.orEmpty())
        val hasPager =
            if (isNovel) {
                vm.mCategoryNovelFlowPager != null
            } else {
                vm.mCategoryFlowPager != null
            }
        if (vm.mCategoryKey == key && hasPager) return@LaunchedEffect
        val samePager = if (isNovel) novelPager === vm.mCategoryNovelFlowPager else comicPager === vm.mCategoryFlowPager
        if (hasPager && samePager && paging?.isComplete() == true && vm.mCategoryKey?.canReverseTo(key) == true) {
            return@LaunchedEffect
        }
        val offset = gridState.firstVisibleItemIndex
        if (hasPager) gridState.retainVisiblePosition()
        if (isNovel) {
            vm.input(DiscoverIntent.GetCategoryNovel(theme = theme, ordering = ordering, author = author, initialOffset = offset))
        } else {
            vm.input(
                DiscoverIntent.GetCategoryComic(
                    theme = theme,
                    ordering = ordering,
                    region = selectedRegion,
                    author = author,
                    initialOffset = offset,
                ),
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_back),
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由外壳统一给
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        // 地区行：与漫画 tab 同款（轻小说接口没有地区参数，只在漫画分类页显示）
        if (!isNovel) {
            if (vm.comicTagsFailed) {
                BrowseInlineError(message = stringResource(R.string.discover_tag_failed), onRetry = { vm.loadComicTags(retry = true) })
            } else {
                FilterRow(
                    titleRes = R.string.discover_location,
                    allLabel = stringResource(mangaR.string.mangax_all),
                    options = regions,
                    selectedIndex = regionIndex,
                    onSelect = { region = regionPaths.getOrNull(it - 1).orEmpty() },
                )
            }
        }

        SortRow(
            view = WorkView.Category,
            byHot = sortByHot,
            ascending = ascending,
            onToggleField = { sortByHot = it },
            onToggleDirection = {
                gridState.retainVisiblePosition()
                ascending = it
            },
        )

        if (isNovel) {
            CategoryGrid(
                filterKey = vm.mCategoryKey?.copy(ordering = ""),
                items = novelItems,
                reverse = reverse.takeIf { it || vm.mCategoryKey == requested },
                gridState = gridState,
                toCard = { item, grid ->
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                        author = workNames(item.mAuthor) { it.mName },
                    )
                },
                onItemClick = { item -> onNovelInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                keyOf = { item -> "category-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
            )
        } else {
            CategoryGrid(
                filterKey = vm.mCategoryKey?.copy(ordering = ""),
                items = comicItems,
                reverse = reverse.takeIf { it || vm.mCategoryKey == requested },
                gridState = gridState,
                toCard = { item, grid ->
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                        author = workNames(item.mAuthor) { it.mName },
                        categories = workListNames(grid, item.mTheme) { it.mName },
                    )
                },
                onItemClick = { item -> onComicInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                keyOf = { item -> "category-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
            )
        }
    }
}

/** 网格 + 页脚状态：两种内容类型共用同一套渲染，只把「取一条 → 卡片状态」抽成参数 */
@Composable
private fun <T : Any> CategoryGrid(
    items: LazyPagingItems<T>?,
    reverse: Boolean?,
    filterKey: CategoryFilter?,
    gridState: LazyGridState,
    toCard: (T, Boolean) -> ComicCardUiState,
    onItemClick: (T) -> Unit,
    keyOf: (T) -> Any,
) {
    val grid = WorkView.Category.grid
    if (items == null) {
        LoadingSkeletonGrid(grid = grid)
        return
    }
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
        waiting = rows.waiting,
        onRetry = if (rows.failed) items::retry else null,
    ) {
        LazyVerticalGrid(
            columns = rememberWorkGridCells(grid),
            state = rememberLoadingGridState(gridState, skeleton),
            userScrollEnabled = !skeleton,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp,
                    vertical = dimensionResource(baseR.dimen.base_dp5),
                ),
            verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
        ) {
            items(
                count = rows.size,
                key = rows.keys(keyOf),
            ) { index ->
                val raw = rows.read(index, items.itemSnapshotList) { items[it] }
                if (raw != null) {
                    ComicListCard(
                        state = toCard(raw, grid),
                        onClick = { onItemClick(raw) },
                        modifier = Modifier.fillMaxWidth(),
                        grid = grid,
                    )
                } else {
                    CategoryPlaceholder(items, grid = grid)
                }
            }
            // 仅无数据时由共用状态项承载加载、失败重试与空结果，避免重复整行占位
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
            // 仅已有数据时展示分页页脚，避免空列表重复加载状态
            if (items.itemCount > 0) {
                browseGridFooter(items.loadState.append) { items.retry() }
            }
        }
    }
}

/** 与 [ComicListCard] 等高的占位卡片，prepend 失败时在中央给出重试入口。 */
@Composable
private fun CategoryPlaceholder(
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
