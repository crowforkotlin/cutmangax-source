package com.crow.module_discover.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 发现页（轻小说）的显示内容。
 *
 * 对应原来的 `discover_fragment_novel.xml`：顶栏 + 列表 + 错误提示。
 * 这一页是 Activity 导航图里的独立页面（没有底部导航），所以顶栏保留系统状态栏内边距；
 * 列表仍由调用方传入的 RecyclerView 宿主负责。
 *
 * 下拉刷新不在这一层：RecyclerView 在 AndroidView 里发不出 Compose 侧的嵌套滚动，
 * 由列表宿主用 SmartRefreshLayout（View 层）自己接管，见 DiscoverNovelFragment。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverNovelScreen(
    title: String,
    isError: Boolean,
    onRetry: () -> Unit,
    list: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            list()
            if (isError) {
                Text(
                    text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { onRetry() }
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }
}
