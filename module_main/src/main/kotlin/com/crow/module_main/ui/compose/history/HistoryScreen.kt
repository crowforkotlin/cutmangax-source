package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_main.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_book.R as bookR
import com.crow.module_bookshelf.R as bookshelfR

/**
 * 浏览历史页的显示内容。
 *
 * 对应原来的 `main_fragment_history.xml`：顶栏（返回 + 标题）、漫画 / 小说两个 Tab、
 * 列表与错误提示。列表本身由调用方通过 [list] 传入宿主 —— 本函数只管外框，
 * 分页、下拉刷新与滚动状态的保留都在宿主（[HistoryRoute]）里做。
 */
data class HistoryUiState(
    /** 0 = 漫画，1 = 轻小说 */
    val selectedTab: Int = 0,
    val isRefreshing: Boolean = false,
    /** 一条数据都没有且请求失败：盖一层可点重试的提示 */
    val isError: Boolean = false,
    /** 当前标签下是否有可清空的本机记录；清空按钮据此置灰 */
    val canClearLocal: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onBack: () -> Unit,
    onTabSelected: (Int) -> Unit,
    onRetry: () -> Unit,
    onClearLocal: () -> Unit = {},
    list: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.main_history),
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
            actions = {
                TextButton(
                    onClick = onClearLocal,
                    enabled = state.canClearLocal,
                ) {
                    Text(
                        text = stringResource(R.string.main_history_clear_local),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 系统栏内边距由外层 AppRoot 的 Scaffold 交给 NavHost，顶栏再吃一次会顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        TabRow(selectedTabIndex = state.selectedTab) {
            Tab(
                selected = state.selectedTab == 0,
                onClick = { onTabSelected(0) },
                text = { Text(text = stringResource(bookR.string.book_comic), fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = state.selectedTab == 1,
                onClick = { onTabSelected(1) },
                text = { Text(text = stringResource(bookshelfR.string.bookshelf_novel), fontWeight = FontWeight.Bold) },
            )
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .tabSwipe(
                        tabCount = 2,
                        selectedIndex = state.selectedTab,
                        onTabSelect = onTabSelected,
                    ),
        ) {
            list()
            // 提示叠在列表上而不是替换列表：列表节点一旦被移除，滚动位置与已加载的分页都丢了
            if (state.isError) {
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
