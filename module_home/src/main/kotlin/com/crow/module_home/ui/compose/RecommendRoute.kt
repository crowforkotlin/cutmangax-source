package com.crow.module_home.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
 * 与首页那一行共用同一份累积列表：[HomeViewModel.mRecommend] 由
 * `GetRecPageByRefresh` 按 offset 追加、按 pathword 去重，所以从这里返回首页时
 * 首页横向列表也已经是加载过的内容，不会再闪一次。
 *
 * 触底预取的做法与首页一致：视口里只剩最后几张时才请求下一页。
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

    // 这个目的地有自己的 HomeViewModel 实例（作用域是各自的返回栈条目），
    // 首页那份列表不在它里面：进来先补一页，否则就是空白页
    LaunchedEffect(Unit) {
        if (vm.mRecommend.value.isEmpty()) {
            vm.input(HomeIntent.GetRecPageByRefresh())
        }
    }

    LaunchedEffect(gridState, recommend.value.size) {
        val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (lastVisible >= recommend.value.size - 4) {
            vm.input(HomeIntent.GetRecPageByRefresh())
        }
    }

    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = androidx.compose.ui.res.stringResource(R.string.home_recommend_all),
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
            // 状态栏内边距由外壳统一给，这里再吃一次会把标题顶下去一整条
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        LazyVerticalGrid(
            columns = MangaXGrid.resolveCells(LocalContext.current),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = dimensionResource(baseR.dimen.base_dp2_5)),
                )
            }
        }
    }
}
