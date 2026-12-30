package com.crow.module_main.ui.compose.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
 * 对应原来的 `main_fragment_history.xml`：顶栏（返回 + 标题 + 统计 / 搜索 / 管理入口）、
 * 漫画 / 小说两个 Tab、列表与错误提示。列表本身由调用方通过 [list] 传入宿主 ——
 * 本函数只管外框，分页、下拉刷新与滚动状态的保留都在宿主（[HistoryRoute]）里做。
 * 新增回调放在 [list] 前并带默认值，保持原位置参数与末尾 [list] 尾随 lambda 的调用兼容。
 */
data class HistoryUiState(
    /** 0 = 漫画，1 = 轻小说 */
    val selectedTab: Int = 0,
    val isRefreshing: Boolean = false,
    /** 一条数据都没有且请求失败：盖一层可点重试的提示 */
    val isError: Boolean = false,
    /** 当前标签下是否有可管理的本机记录；管理入口菜单据此置灰 */
    val canClearLocal: Boolean = false,
    /** 是否处于搜索模式：顶栏切换为单行输入框，并隐藏本机管理入口 */
    val isSearching: Boolean = false,
    val searchQuery: String = "",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onBack: () -> Unit,
    onTabSelected: (Int) -> Unit,
    onRetry: () -> Unit,
    onClearLocal: () -> Unit = {},
    onBatchManage: () -> Unit = {},
    onSearchOpen: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSearchClear: () -> Unit = {},
    onSearchClose: () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    onReadingStatisticsClick: () -> Unit = {},
    list: @Composable () -> Unit,
) {
    // 搜索期间系统返回先退出搜索，不直接离开历史页
    BackHandler(enabled = state.isSearching, onBack = onSearchClose)
    // 非搜索态系统返回同样走页面返回，交给路由取消待撤销删除
    BackHandler(enabled = !state.isSearching, onBack = onBack)
    val searchFocusRequester = remember { FocusRequester() }
    // 大字下限制管理入口最多占屏宽的一部分，给单行省略的历史标题保留空间
    val clearActionMaxWidth = (LocalConfiguration.current.screenWidthDp * 0.36f).dp
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (state.isSearching) {
                    HistorySearchField(
                        query = state.searchQuery,
                        onQueryChange = onSearchQueryChange,
                        focusRequester = searchFocusRequester,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.main_history),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            navigationIcon = {
                if (state.isSearching) {
                    IconButton(onClick = onSearchClose) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.history_search_close),
                        )
                    }
                } else {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                }
            },
            actions = {
                if (state.isSearching) {
                    // 清除只清空关键词并保留搜索焦点；空词时不占顶栏空间
                    if (state.searchQuery.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                onSearchClear()
                                searchFocusRequester.requestFocus()
                            },
                            modifier = Modifier.widthIn(max = clearActionMaxWidth),
                        ) {
                            Text(
                                text = stringResource(R.string.history_search_clear),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    // 图表入口放在操作区最左侧，仅占一个标准图标触控位，保留搜索与管理入口的顺序、宽度上限和功能
                    IconButton(onClick = onReadingStatisticsClick) {
                        Icon(
                            Icons.Filled.BarChart,
                            contentDescription = stringResource(R.string.main_history_stats_entry),
                        )
                    }
                    IconButton(onClick = onSearchOpen) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = stringResource(R.string.history_search_entry),
                        )
                    }
                    Box {
                        var manageMenuExpanded by remember { mutableStateOf(false) }
                        TextButton(
                            onClick = { manageMenuExpanded = true },
                            enabled = state.canClearLocal,
                            modifier = Modifier.widthIn(max = clearActionMaxWidth),
                        ) {
                            Text(
                                text = stringResource(R.string.main_history_manage),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DropdownMenu(
                            expanded = manageMenuExpanded,
                            onDismissRequest = { manageMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(text = stringResource(R.string.main_history_clear_local))
                                },
                                onClick = {
                                    manageMenuExpanded = false
                                    onClearLocal()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(text = stringResource(R.string.main_history_batch_entry))
                                },
                                onClick = {
                                    manageMenuExpanded = false
                                    onBatchManage()
                                },
                            )
                        }
                    }
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 系统栏内边距由外层 AppRoot 的 Scaffold 交给 NavHost，顶栏再吃一次会顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        if (state.isSearching) {
            // 明确搜索范围，窄屏与大字号下允许自然换行，不截断说明
            Text(
                text = stringResource(R.string.history_search_scope),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensionResource(baseR.dimen.base_dp15),
                            vertical = 4.dp,
                        ),
            )
        }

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
            // 搜索态由搜索列表内部按互斥状态展示空结果 / 加载 / 失败，避免叠盖
            if (state.isError && !state.isSearching) {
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
            if (snackbarHostState != null) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp15),
                                vertical = 8.dp,
                            ),
                )
            }
        }
    }
}

/** 顶栏搜索输入框：进入搜索时自动聚焦，单行输入随窄屏横向滚动，占位符跟随主题色。 */
@Composable
private fun HistorySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
) {
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle =
            MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.history_search_placeholder),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                innerTextField()
            }
        },
    )
}
