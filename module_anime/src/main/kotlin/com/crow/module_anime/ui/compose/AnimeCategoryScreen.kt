package com.crow.module_anime.ui.compose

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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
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
    val vm: AnimeViewModel = koinViewModel()
    var yearIndex by rememberSaveable { mutableIntStateOf(0) }
    var sortByHot by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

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

    // 只有筛选条件真的变了才重建分页源：从条目详情返回本页会重新组合，
    // 无条件重建会让列表回到顶部并重新请求
    LaunchedEffect(theme, sortByHot, ascending, yearIndex) {
        val year = if (yearIndex == 0) "" else (currentYear - (yearIndex - 1)).toString()
        val key = "a|$theme|${ordering()}|$year"
        if (vm.mCategoryKey == key) return@LaunchedEffect
        val hadPreviousKey = vm.mCategoryKey != null
        vm.mCategoryKey = key
        vm.setTheme(theme)
        vm.setYear(year)
        vm.setOrder(ordering())
        vm.input(AnimeIntent.DiscoverPageIntent())
        // 页内切年份或排序才回顶；从详情返回 key 未变，保留原滚动位置
        if (hadPreviousKey) gridState.scrollToItem(0)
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

        FilterChipsRow(
            title = stringResource(R.string.anime_year),
            allLabel = allLabel,
            options = yearLabels.drop(1),
            selected = yearIndex,
            onSelect = { index, _ -> yearIndex = index },
        )
        SortRow(
            sortByHot = sortByHot,
            ascending = ascending,
            onToggleField = { sortByHot = it },
            onToggleDirection = { ascending = !ascending },
        )

        val items = vm.mAnimePagerFlow?.collectAsLazyPagingItems()
        if (items == null) {
            Box(Modifier.fillMaxSize())
        } else {
            LazyVerticalGrid(
                columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                state = gridState,
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    count = items.itemCount,
                    key =
                        items.itemKey { item ->
                            "anime-${item.mPathWord.ifBlank { item.hashCode().toString() }}"
                        },
                ) { index ->
                    val item = items[index]
                    if (item != null) {
                        ComicListCard(
                            state =
                                ComicCardUiState(
                                    name = item.mName.orEmpty(),
                                    hot = formatHotValue(item.mPopular),
                                    time = item.mYears,
                                    cover = item.mCover.orEmpty(),
                                ),
                            onClick = { onAnimeInfo(item.mPathWord.orEmpty(), item.mName.orEmpty()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        AnimeCardPlaceholder(items)
                    }
                }

                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = dimensionResource(baseR.dimen.base_dp48)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                            )
                        }
                    }
                }

                if (items.itemCount == 0 && items.loadState.refresh is LoadState.NotLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = dimensionResource(baseR.dimen.base_dp48)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(mangaR.string.mangax_no_result),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Error) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = dimensionResource(baseR.dimen.base_dp48)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val message = (items.loadState.refresh as? LoadState.Error)?.error?.message
                                if (!message.isNullOrBlank()) {
                                    Text(
                                        text = message,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                TextButton(onClick = { items.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }
                            }
                        }
                    }
                }

                val append = items.loadState.append
                if (append is LoadState.Loading || append is LoadState.Error) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (append) {
                                is LoadState.Loading ->
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                                    )

                                is LoadState.Error ->
                                    TextButton(onClick = { items.retry() }) {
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
}

/** 年份行：标题 + 「全部」+ 年份 chips（横向滚动） */
@Composable
private fun FilterChipsRow(
    title: String,
    allLabel: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int, String) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                FilterChip(
                    selected = selected == 0,
                    onClick = { if (selected != 0) onSelect(0, allLabel) },
                    label = { Text(text = allLabel, fontWeight = FontWeight.Bold) },
                )
            }
            itemsIndexed(options) { index, label ->
                FilterChip(
                    selected = selected == index + 1,
                    onClick = { if (selected != index + 1) onSelect(index + 1, label) },
                    label = { Text(text = label, fontWeight = FontWeight.Bold) },
                )
            }
        }
    }
}

/** 排序行：与浏览页同款（更新时间 / 热度 + 方向按钮） */
@Composable
private fun SortRow(
    sortByHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.anime_sort),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilterChip(
            selected = !sortByHot,
            onClick = { if (sortByHot) onToggleField(false) },
            label = { Text(stringResource(mangaR.string.mangax_update_time), fontWeight = FontWeight.Bold) },
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp5)),
        )
        FilterChip(
            selected = sortByHot,
            onClick = { if (!sortByHot) onToggleField(true) },
            label = { Text(stringResource(mangaR.string.mangax_hot), fontWeight = FontWeight.Bold) },
            modifier = Modifier.padding(start = dimensionResource(baseR.dimen.base_dp5)),
        )
        TextButton(onClick = onToggleDirection) {
            Text(
                text = stringResource(if (ascending) R.string.anime_ascending else R.string.anime_descending),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
