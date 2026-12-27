package com.crow.module_book.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import com.crow.base.R as baseR

/** 小说下载页的一个卷条目 */
data class NovelVolumeItem(
    val id: String,
    val name: String,
    val existing: Boolean = false,
    val selected: Boolean = false,
    val queueItem: DownloadQueueItem? = null,
)

/**
 * 小说下载页的显示内容。
 *
 * 版式与漫画下载页（[ComicDownloadScreen]）保持一致：顶栏（返回 + 标题 + 全选 + 下载所选）、
 * 一行可横滑的筛选标签、下面一排带勾选框的条目。差别只在条目单位是「卷」而不是「话」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelDownloadScreen(
    title: String,
    tabIndex: Int,
    tabLabels: List<String>,
    selectAll: Boolean,
    onBack: () -> Unit,
    onTabSelect: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onDownload: () -> Unit,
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
                TextButton(onClick = onToggleSelectAll) {
                    Text(
                        text =
                            androidx.compose.ui.res.stringResource(
                                if (selectAll) R.string.book_download_unselect_all else R.string.book_download_select_all,
                            ),
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onDownload) {
                    Text(
                        text =
                            androidx.compose.ui.res
                                .stringResource(R.string.book_download_selected),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由宿主统一给根视图，这里再吃一次会把顶栏顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        SecondaryScrollableTabRow(
            selectedTabIndex = tabIndex,
            edgePadding = dimensionResource(baseR.dimen.base_dp10),
            // 与详情页、漫画下载页一致：不要那条细分隔线
            divider = {},
        ) {
            tabLabels.forEachIndexed { index, label ->
                Tab(
                    selected = index == tabIndex,
                    onClick = { onTabSelect(index) },
                    text = { Text(text = label, fontWeight = FontWeight.Bold) },
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            list()
        }
    }
}

/**
 * 单个卷条目：与漫画下载页共用 [DownloadItemRow]，点击规则也一致
 * （未缓存点行=勾选；已缓存点行=打开阅读器；删除只在「已缓存」视图由按钮触发）。
 */
@Composable
fun NovelVolumeRow(
    item: NovelVolumeItem,
    showDelete: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val state =
        resolveDownloadItemState(
            queueItem = item.queueItem,
            existing = item.existing,
            selected = item.selected,
        )
    val subtitle =
        when (state) {
            DownloadItemState.Downloaded -> stringResource(R.string.book_download_ready)
            DownloadItemState.Queued -> queuedStatus(item.queueItem)
            is DownloadItemState.Paused -> stringResource(R.string.book_download_paused)
            is DownloadItemState.Failed -> stringResource(R.string.book_download_failed, state.reason)
            // 接口的 count 可能包含空白和插图条目，不能当作可阅读的章节数。
            else -> stringResource(R.string.book_download_whole_volume)
        }
    DownloadItemRow(
        title = item.name,
        subtitle = subtitle,
        state = state,
        showDelete = showDelete,
        onToggle = onToggle,
        onOpen = onOpen,
        onDelete = onDelete,
        onPause = onPause,
        onResume = onResume,
        onRetry = onRetry,
    )
}
