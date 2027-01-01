package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.WorkViewButton
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R

/**
 * 下载管理的显示内容。
 *
 * 对应原来的 `book_fragment_download_manager.xml`：顶栏、两个分栏 Tab、空状态与卡片网格。
 * 卡片网格仍是 RecyclerView + ListAdapter（条目是 XML 布局，回收与 Diff 交给它），
 * 由调用方通过 [list] 传入宿主；这里只负责版式与空状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
    /** 当前分栏：0 = 漫画，1 = 小说，2 = 队列 */
    tab: Int,
    /** 当前分栏没有任何条目 */
    isEmpty: Boolean,
    /** 有缓存但被搜索词过滤为空，用于区别于原空库提示 */
    noMatches: Boolean = false,
    /** 活跃或待处理的队列任务数量，大于 0 时显示在「队列」标签上 */
    queueCount: Int = 0,
    /** 队列是否处于多选模式；仅队列分栏生效 */
    selectionMode: Boolean = false,
    /** 队列存在未完成任务时，从顶栏进入多选 */
    onEnterSelection: () -> Unit = {},
    /** 队列顶栏退出多选并清空选择 */
    onExitSelection: () -> Unit = {},
    /** 漫画/小说顶栏是否处于搜索状态；队列分栏不参与 */
    searching: Boolean = false,
    /** 搜索关键词，由路由持有以便返回详情后恢复 */
    query: String = "",
    /** 当前排序方式，由路由持有以便返回详情后恢复 */
    sortOrder: DownloadSortOrder = DownloadSortOrder.DEFAULT,
    onQueryChange: (String) -> Unit = {},
    onExitSearch: () -> Unit = {},
    onSearch: () -> Unit = {},
    onSortChange: (DownloadSortOrder) -> Unit = {},
    onBack: () -> Unit,
    onTabChange: (Int) -> Unit,
    onSettings: () -> Unit,
    header: @Composable () -> Unit = {},
    list: @Composable () -> Unit,
) {
    val searchActive = searching && tab != 2
    val queueSelectionActive = selectionMode && tab == 2
    val focusRequester = remember { FocusRequester() }
    // 进入搜索或从队列滑回时自动聚焦；单行输入框只在搜索状态挂载
    LaunchedEffect(searchActive) {
        if (searchActive) focusRequester.requestFocus()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (searchActive) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.book_download_search_hint),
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
                } else {
                    Text(
                        text = stringResource(R.string.book_download_manager),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            navigationIcon = {
                if (searchActive) {
                    IconButton(onClick = onExitSearch) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.book_download_search_exit),
                        )
                    }
                } else if (queueSelectionActive) {
                    IconButton(onClick = onExitSelection) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.download_selection_exit),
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
                // 队列不参与搜索；搜索框与分栏状态分别保留。
                if (tab != 2) {
                    if (searchActive) {
                        // 清词只清空关键词，不退出搜索
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.book_download_search_clear),
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = onSearch) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = stringResource(R.string.book_download_search),
                            )
                        }
                    }
                }
                // 队列有未完成任务时在顶栏提供明确的多选入口，选择模式内不再重复显示。
                if (tab == 2 && queueCount > 0 && !queueSelectionActive) {
                    TextButton(
                        onClick = onEnterSelection,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.download_selection_enter),
                            maxLines = 1,
                        )
                    }
                }
                // 搜索态隐藏设置入口，把顶栏宽度让给输入框；退出搜索后入口恢复可用。
                if (!searchActive) {
                    IconButton(onClick = onSettings) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.book_download_preferences),
                        )
                    }
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由宿主统一给根视图（外壳的内容内边距 / Fragment 的沉浸内边距），
            // 这里再吃一次会把顶栏顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { onTabChange(0) },
                text = {
                    Text(
                        text = stringResource(R.string.book_download_tab_comic),
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            Tab(
                selected = tab == 1,
                onClick = { onTabChange(1) },
                text = {
                    Text(
                        text = stringResource(R.string.book_download_tab_novel),
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            Tab(
                selected = tab == 2,
                onClick = { onTabChange(2) },
                text = {
                    val base = stringResource(R.string.book_download_tab_queue)
                    Text(
                        text = if (queueCount > 0) "$base ($queueCount)" else base,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
        }

        // 排序与显示方式放在分栏下，给窄屏搜索框和标题留出宽度。
        if (tab != 2) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            ) {
                WorkViewButton(WorkView.Downloads)
                DownloadSortMenu(sortOrder = sortOrder, onSortChange = onSortChange)
            }
        }
        header()

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .tabSwipe(
                        tabCount = 3,
                        selectedIndex = tab,
                        onTabSelect = onTabChange,
                    ),
        ) {
            list()
            // 空状态叠在列表上方而不是替换它：列表本身要保持可滚动，避免切换分栏后重建
            if (isEmpty) {
                Box(modifier = Modifier.align(Alignment.TopCenter).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
                    BrowseMessage(
                        icon = Icons.Outlined.Search,
                        message =
                            stringResource(
                                when {
                                    noMatches -> R.string.book_download_search_empty
                                    tab == 2 -> R.string.book_download_queue_empty
                                    else -> R.string.book_download_empty
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadSortMenu(
    sortOrder: DownloadSortOrder,
    onSortChange: (DownloadSortOrder) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = stringResource(R.string.book_download_sort),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DownloadSortOrder.values().forEach { order ->
                DropdownMenuItem(
                    text = { Text(stringResource(order.labelRes())) },
                    onClick = {
                        expanded = false
                        if (order != sortOrder) onSortChange(order)
                    },
                    trailingIcon = {
                        if (order == sortOrder) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}

private fun DownloadSortOrder.labelRes(): Int =
    when (this) {
        DownloadSortOrder.DEFAULT -> R.string.book_download_sort_default
        DownloadSortOrder.NAME_ASC -> R.string.book_download_sort_name
        DownloadSortOrder.SIZE_DESC -> R.string.book_download_sort_size
    }
