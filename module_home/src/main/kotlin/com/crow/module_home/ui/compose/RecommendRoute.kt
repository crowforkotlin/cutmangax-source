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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR

/**
 * 推荐漫画列表页（首页「更多」进入）。
 *
 * 数据来自站点的「推荐」接口（`/api/v3/recs`，`pos=3200102`）：它不是标准分页，
 * 而是按 `offset` 给出一批轮换推荐。所以这里的做法是：
 * - 每批只取 6 条（少流量），滚到接近底部再取下一批；
 * - 按 `pathWord` 去重后追加，绝不重复显示同一本；
 * - 连续两批都没有新增才认为推荐池到底，停止请求（避免无限打请求）。
 *
 * 「已加载多少」与「下个 offset」都在 ViewModel 里，所以从本页返回首页时，
 * 首页那一排拿到的仍是同一份累积列表，不会重来。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendRoute(
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
) {
    val vm: HomeViewModel = koinViewModel()
    val recommend = vm.mRecommend
    val gridState = rememberLazyGridState()

    // 进页面先保证有一批内容（本页可能是首次打开，列表还是空的）
    LaunchedEffect(Unit) {
        if (recommend.value.isEmpty() && !vm.mRecLoading) {
            vm.input(HomeIntent.GetRecPageByRefresh())
        }
    }

    // 触底预取：视口最后一张进入后三名时再取下一批
    LaunchedEffect(gridState, recommend.value.size, vm.mRecExhausted) {
        val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (!vm.mRecExhausted && !vm.mRecLoading && lastVisible >= recommend.value.size - 3) {
            vm.input(HomeIntent.GetRecPageByRefresh())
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由外壳统一给
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        LazyVerticalGrid(
            columns = MangaXGrid.resolveCells(LocalConfiguration.current),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = dimensionResource(baseR.dimen.base_dp1),
                vertical = dimensionResource(baseR.dimen.base_dp5),
            ),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            itemsIndexed(recommend.value) { _, rec ->
                val comic = rec.mComic ?: return@itemsIndexed
                ComicListCard(
                    state = ComicCardUiState(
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (vm.mRecLoading) {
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
