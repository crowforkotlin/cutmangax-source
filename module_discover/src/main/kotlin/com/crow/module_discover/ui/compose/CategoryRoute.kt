package com.crow.module_discover.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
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
) {
    val vm: DiscoverViewModel = koinViewModel()
    // 排序：字段（更新时间 / 热度）与方向（升 / 降），与浏览页同一套语义
    var sortByHot by rememberSaveable { mutableStateOf(initialOrdering.contains("popular")) }
    var ascending by rememberSaveable { mutableStateOf(!initialOrdering.startsWith("-")) }
    // 地区：与浏览页同款的一行 chips；轻小说接口没有地区参数，所以只在漫画分类页出现
    var regionIndex by rememberSaveable { mutableIntStateOf(0) }
    val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    // 分类页是独立目的地、VM 也是独立实例：浏览页那份 tags 不在这里，
    // 没拉过就先拉一次，否则地区候选只有「全部」
    LaunchedEffect(vm) {
        if (vm.mComicTagResp == null) vm.input(DiscoverIntent.GetComicTag())
    }

    // 地区候选与浏览页同源（comic/tags 的 top 列表），最多取 25 个
    val rawRegions =
        remember(vm.mComicTagResp) {
            vm.mComicTagResp
                ?.top
                .orEmpty()
                .take(25)
        }
    val regionPaths = remember(rawRegions) { rawRegions.map { it.mPathWord.orEmpty() } }
    var regions by remember(rawRegions) { mutableStateOf(rawRegions.map { it.mName }) }
    LaunchedEffect(rawRegions, MangaXPreferencesConfig.mChineseConvert) {
        regions =
            if (MangaXPreferencesConfig.mChineseConvert) {
                rawRegions.map { MangaXChineseConverter.convert(it.mName) }
            } else {
                rawRegions.map { it.mName }
            }
    }

    fun ordering(): String {
        val field = if (sortByHot) "popular" else "datetime_updated"
        return if (ascending) field else "-$field"
    }

    fun regionPath(): String = regionPaths.getOrNull(regionIndex - 1).orEmpty()

    // 只有类别/地区/排序真的变了才重建分页流：从条目详情返回本页会重新组合，
    // 无条件重建会让列表回到顶部并重新请求（表现为"返回 tag 页就刷新"）
    LaunchedEffect(theme, sortByHot, ascending, isNovel, regionIndex) {
        val region = if (isNovel) "" else regionPath()
        val key = (if (isNovel) "n|" else "c|") + theme + "|" + ordering() + "|" + region
        if (vm.mCategoryKey == key) return@LaunchedEffect
        val hadPreviousKey = vm.mCategoryKey != null
        if (isNovel) {
            vm.input(DiscoverIntent.GetCategoryNovel(theme = theme, ordering = ordering()))
        } else {
            vm.input(DiscoverIntent.GetCategoryComic(theme = theme, ordering = ordering(), region = region))
        }
        // 页内切地区或排序才回顶；从详情返回首次建立或 key 未变时保留原位置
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
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由外壳统一给
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        // 地区行：与漫画 tab 同款（轻小说接口没有地区参数，只在漫画分类页显示）
        if (!isNovel) {
            FilterRow(
                titleRes = R.string.discover_location,
                allLabel = stringResource(mangaR.string.mangax_all),
                options = regions,
                selectedIndex = regionIndex,
                onSelect = { regionIndex = it },
            )
        }

        SortRow(
            byHot = sortByHot,
            ascending = ascending,
            onToggleField = { sortByHot = it },
            onToggleDirection = { ascending = it },
        )

        if (isNovel) {
            val items = vm.mCategoryNovelFlowPager?.collectAsLazyPagingItems()
            CategoryGrid(
                items = items,
                gridState = gridState,
                toCard = { item ->
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                    )
                },
                onItemClick = { index, card ->
                    if (card != null) {
                        val item = items?.get(index)
                        onNovelInfo(item?.mName.orEmpty(), item?.mPathWord.orEmpty())
                    }
                },
                keyOf = { item -> "category-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
            )
        } else {
            val items = vm.mCategoryFlowPager?.collectAsLazyPagingItems()
            CategoryGrid(
                items = items,
                gridState = gridState,
                toCard = { item ->
                    ComicCardUiState(
                        name = item.mName.orEmpty(),
                        hot = formatHotValue(item.mPopular),
                        time = item.mDatetimeUpdated.orEmpty(),
                        cover = item.mImageUrl.orEmpty(),
                    )
                },
                onItemClick = { index, card ->
                    if (card != null) {
                        val item = items?.get(index)
                        onComicInfo(item?.mName.orEmpty(), item?.mPathWord.orEmpty())
                    }
                },
                keyOf = { item -> "category-${item.mPathWord.ifBlank { item.hashCode().toString() }}" },
            )
        }
    }
}

/** 网格 + 页脚状态：两种内容类型共用同一套渲染，只把「取一条 → 卡片状态」抽成参数 */
@Composable
private fun <T : Any> CategoryGrid(
    items: LazyPagingItems<T>?,
    gridState: LazyGridState,
    toCard: (T) -> ComicCardUiState,
    onItemClick: (Int, ComicCardUiState?) -> Unit,
    keyOf: (T) -> Any,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    LazyVerticalGrid(
        columns = MangaXGrid.resolveCells(LocalConfiguration.current),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                horizontal = dimensionResource(baseR.dimen.base_dp1),
                vertical = dimensionResource(baseR.dimen.base_dp5),
            ),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        items(
            count = items.itemCount,
            key = items.itemKey { item -> keyOf(item) },
        ) { index ->
            val raw = items[index]
            val card = raw?.let(toCard)
            if (card != null) {
                ComicListCard(
                    state = card,
                    onClick = { onItemClick(index, card) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                CategoryPlaceholder(items)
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
                            Text(text = stringResource(R.string.category_retry))
                        }
                    }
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
                        is LoadState.Loading -> CircularProgressIndicator()
                        is LoadState.Error ->
                            TextButton(onClick = { items.retry() }) {
                                Text(text = stringResource(R.string.category_retry))
                            }

                        else -> Unit
                    }
                }
            }
        }
    }
}

/** 与 [ComicListCard] 等高的占位卡片，prepend 失败时在中央给出重试入口。 */
@Composable
private fun CategoryPlaceholder(
    items: LazyPagingItems<*>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 7.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            CategoryPlaceholderText(
                fontSize = discoverDimensionSp(baseR.dimen.base_sp11),
                maxLines = 2,
                minLines = 2,
                modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp2_5)),
            )
            CategoryPlaceholderText(
                fontSize = discoverDimensionSp(baseR.dimen.base_sp10),
                maxLines = 1,
                modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
            )
            CategoryPlaceholderText(
                fontSize = discoverDimensionSp(baseR.dimen.base_sp10),
                maxLines = 2,
            )
        }
        if (items.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { items.retry() }) {
                Text(text = stringResource(R.string.category_retry))
            }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

@Composable
private fun CategoryPlaceholderText(
    fontSize: TextUnit,
    maxLines: Int,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
) {
    Text(
        text = uiString(UiR.string.base_ui_placeholder),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        color = Color.Transparent,
        modifier = modifier.fillMaxWidth(),
    )
}
