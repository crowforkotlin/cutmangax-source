package com.crow.module_anime.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.paging.isFullyLoaded
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.BrowseGridContainer
import com.crow.mangax.ui.compose.BrowseGridStatus
import com.crow.mangax.ui.compose.FilterChoiceRow
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import com.crow.mangax.ui.compose.browseGridFooter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.mangax.ui.compose.loadingSkeletonItems
import com.crow.mangax.ui.compose.rememberBrowseGridRows
import com.crow.mangax.ui.compose.rememberLoadingGridState
import com.crow.module_anime.R
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 番剧分类结果页：从番剧详情页点 tag 钻取进来，与漫画 / 轻小说的分类页同构。
 *
 * 页内保留年份与排序两行筛选：番剧列表接口支持 `theme + year + ordering`。
 * 返回不再重建列表靠 [AnimeViewModel.mCategoryKey]：分页源的筛选条件没变就跳过请求。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeCategoryRoute(
    title: String,
    theme: String,
    onBack: () -> Unit,
    onAnimeInfo: (pathword: String, name: String) -> Unit,
) {
    val grid = WorkView.Category.grid
    val vm: AnimeViewModel = koinViewModel()
    var yearIndex by rememberSaveable { mutableIntStateOf(0) }
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val items = vm.mAnimePagerFlow?.collectAsLazyPagingItems()

    val allLabel = stringResource(mangaR.string.mangax_all)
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

    fun ordering(): String {
        val field = if (sortByHot) "popular" else "datetime_updated"
        return if (ascending) field else "-$field"
    }

    // 筛选条件未变且分页源已建立时跳过重建：从条目详情返回会重新组合本页，
    // 无条件重建会刷新列表并回到顶部；分页源尚未建立时仍需补发请求
    LaunchedEffect(theme, sortByHot, ascending, yearIndex) {
        val year = if (yearIndex == 0) "" else (currentYear - (yearIndex - 1)).toString()
        val key = "a|$theme|${ordering()}|$year"
        if (vm.mCategoryKey == key && vm.mAnimePagerFlow != null) return@LaunchedEffect
        vm.mCategoryKey = key
        vm.setTheme(theme)
        vm.setYear(year)
        vm.setOrder(ordering())
        if (items != null && vm.canReuseDiscover(items.itemSnapshotList.isFullyLoaded(items.loadState.source))) {
            gridState.retainVisiblePosition()
            return@LaunchedEffect
        }
        if (vm.mAnimePagerFlow != null) gridState.retainVisiblePosition()
        vm.input(AnimeIntent.DiscoverPageIntent(initialOffset = gridState.firstVisibleItemIndex))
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
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        FilterChoiceRow(
            title = stringResource(R.string.anime_year),
            titlePeers = animeFilterTitles(),
            allLabel = allLabel,
            options = yearLabels.drop(1),
            selected = yearIndex,
            onSelect = { index, _ -> yearIndex = index },
        )
        com.crow.mangax.ui.compose.SortRow(
            view = WorkView.Category,
            sortLabel = stringResource(R.string.anime_sort),
            titlePeers = animeFilterTitles(),
            updateTimeLabel = stringResource(mangaR.string.mangax_update_time),
            hotLabel = stringResource(mangaR.string.mangax_hot),
            byHot = sortByHot,
            ascending = ascending,
            onToggleField = { sortByHot = it },
            onToggleDirection = {
                gridState.retainVisiblePosition()
                ascending = it
            },
        )

        if (items == null) {
            LoadingSkeletonGrid(grid = grid)
        } else {
            val reversed =
                vm.discoverQuery?.isReversedFor(ordering()) == true &&
                    items.itemSnapshotList.isFullyLoaded(items.loadState.source)
            val rows =
                rememberBrowseGridRows(
                    filterKey = vm.discoverQuery?.copy(order = ""),
                    snapshot = items.itemSnapshotList,
                    refresh = items.loadState.refresh,
                    reverse = reversed.takeIf { it || vm.discoverQuery?.order == ordering() },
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
                    contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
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
                                onClick = { onAnimeInfo(item.mPathWord.orEmpty(), item.mName.orEmpty()) },
                                modifier = Modifier.fillMaxWidth(),
                                grid = grid,
                            )
                        } else {
                            AnimeCardPlaceholder(items, grid = grid)
                        }
                    }

                    // 空结果、首次加载与失败重试共用同一全行状态项，失败时不展示异常原文
                    if (skeleton) {
                        loadingSkeletonItems(grid)
                    } else if (rows.size == 0) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            BrowseGridStatus(
                                refresh = items.loadState.refresh,
                                onRetry = { items.retry() },
                            )
                        }
                    } else {
                        // 仅已有内容时展示追加页脚，避免空列表与首屏状态重复
                        browseGridFooter(items.loadState.append) {
                            items.retry()
                        }
                    }
                }
            }
        }
    }
}
