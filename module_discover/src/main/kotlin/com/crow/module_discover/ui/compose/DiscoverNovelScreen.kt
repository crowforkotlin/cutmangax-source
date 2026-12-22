package com.crow.module_discover.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
 * 现在是外壳 NavHost 里的目的地，状态栏内边距由外壳统一处理，顶栏不再自己吃系统栏内边距；
 * 列表仍由调用方传入的 Compose 宿主负责。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverNovelScreen(
    title: String,
    isError: Boolean,
    onRetry: () -> Unit,
    list: @Composable () -> Unit,
    /**
     * 打开搜索页。放在最后并给默认值：旧 Fragment 宿主仍按原来的四个参数调用，
     * 不传就不显示搜索入口。
     */
    onOpenSearch: () -> Unit = {},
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
            actions = {
                // 搜索是独立页面（打开新标签页），这里只负责上抛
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
            // 外壳的 Scaffold 已经按状态栏加过内边距，这里再吃一次会把标题顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            list()
            if (isError) {
                Text(
                    text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .clickable { onRetry() }
                            .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }
}
