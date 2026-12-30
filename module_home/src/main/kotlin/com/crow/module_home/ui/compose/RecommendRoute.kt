package com.crow.module_home.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.ui.viewmodel.HomeViewModel
import com.crow.module_home.ui.viewmodel.canLoadRecommendation
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR

/**
 * 推荐漫画列表页（首页「更多」进入）。
 *
 * 先读取站点的「推荐」接口（`/api/v3/recs`，`pos=3200102`）按 `pathWord` 去重追加；
 * 当推荐池耗尽后，自动无缝切换为 `/api/v3/comics?ordering=-popular` 热门榜单真分页兜底，
 * 同样按 `pathWord` 去重，保证下滑浏览能持续加载更多作品。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendRoute(
    vm: HomeViewModel = koinViewModel(),
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
) {
    val recommend = vm.mRecommend
    val gridState = rememberLazyGridState()

    // 进页面先保证有一批内容（本页可能是首次打开，列表还是空的）
    LaunchedEffect(Unit) {
        if (recommend.value.isEmpty() && canLoadRecommendation(vm.mRecLoading, vm.mRecExhausted, vm.mRecFailed)) {
            vm.input(HomeIntent.GetRecPageByRefresh())
        }
    }

    // 触底预取：用 snapshotFlow 持续监听最后可见条目索引与列表总长，
    // 避免 LaunchedEffect(gridState) 只在首帧触发一次导致下滑不再加载
    LaunchedEffect(gridState) {
        snapshotFlow {
            val total = recommend.value.size
            val lastVisible =
                gridState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: -1
            (lastVisible to total) to Triple(vm.mRecLoading, vm.mRecExhausted, vm.mRecFailed)
        }.distinctUntilChanged()
            .collect { (position, flags) ->
                val (lastVisible, total) = position
                val (loading, exhausted, failed) = flags
                if (canLoadRecommendation(loading, exhausted, failed) && total > 0 && lastVisible >= total - 6) {
                    vm.input(HomeIntent.GetRecPageByRefresh())
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.home_recommend_all),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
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
        if (recommend.value.isEmpty() && vm.mRecLoading) {
            LoadingSkeletonGrid()
            return@Column
        }
        if (recommend.value.isEmpty() && vm.mRecFailed) {
            Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                BrowseMessage(
                    icon = Icons.Outlined.Warning,
                    message = stringResource(com.crow.mangax.R.string.mangax_loading_error),
                    onRetry = { vm.retryRecommendation() },
                )
            }
            return@Column
        }
        if (recommend.value.isEmpty() && vm.mRecExhausted) {
            Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                BrowseMessage(
                    icon = Icons.Outlined.Search,
                    message = stringResource(com.crow.mangax.R.string.mangax_no_result),
                )
            }
            return@Column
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
            itemsIndexed(
                items = recommend.value,
                key = { index, rec -> rec.mComic?.mPathWord?.ifEmpty { null } ?: "rec-$index-${rec.hashCode()}" },
            ) { _, rec ->
                val comic = rec.mComic ?: return@itemsIndexed
                ComicListCard(
                    state =
                        ComicCardUiState(
                            name = comic.mName,
                            hot = formatHotValue(comic.mPopular),
                            time = "",
                            cover = getImageUrlByProxy(getImageUrlByResolution(comic.mImageUrl.orEmpty())),
                        ),
                    onClick = { onComicInfo(comic.mName, comic.mPathWord) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 底部状态：正在取下一批 / 已经到底
            if (recommend.value.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (vm.mRecFailed) {
                            BrowseInlineError(onRetry = { vm.retryRecommendation() })
                        } else if (vm.mRecLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                            )
                        } else if (vm.mRecExhausted) {
                            Text(
                                text = stringResource(R.string.home_recommend_end),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
