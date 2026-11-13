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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import com.crow.base.R as baseR

/** 小说下载页的一个卷条目 */
data class NovelVolumeItem(
    val id: String,
    val name: String,
    val count: String,
    val existing: Boolean = false,
    val selected: Boolean = false,
    /** 0f..1f；null 表示没在下载 */
    val progress: Float? = null,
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
            actions = {
                TextButton(onClick = onToggleSelectAll) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (selectAll) R.string.book_download_unselect_all else R.string.book_download_select_all,
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onDownload) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(R.string.book_download_selected),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由宿主统一给根视图，这里再吃一次会把顶栏顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        ScrollableTabRow(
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
 * 单个卷条目：卷名 + 章节数 + 右侧状态。
 *
 * 右侧永远是同一个 40dp 的方块区域（与 Checkbox 的触摸区对齐）：
 * - 未缓存：可勾选；
 * - 已缓存：灰色固定打勾，不可点（不会因为点到这一行就删东西）；
 * - 「已缓存」标签页里：显示「删除」按钮，只有按它才删。
 * - 正在下载：进度圈。
 */
@Composable
fun NovelVolumeRow(
    item: NovelVolumeItem,
    showDelete: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 只有未缓存的条目整行可点（勾选）；已缓存的行点哪儿都不触发删除
            .clickable(enabled = item.progress == null) {
                if (item.existing) onOpen() else onToggle()
            }
            .padding(
                horizontal = dimensionResource(baseR.dimen.base_dp10),
                vertical = dimensionResource(baseR.dimen.base_dp7_5),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (item.existing) {
                    androidx.compose.ui.res.stringResource(R.string.book_download_ready)
                } else {
                    item.count
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        // 固定的 40dp 方块：勾选框 / 打勾 / 删除按钮 / 进度圈都占同一块地方，视觉上对齐
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                item.progress != null -> CircularProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier.size(24.dp),
                )

                item.existing && showDelete -> TextButton(
                    onClick = onDelete,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp),
                ) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(R.string.book_download_delete),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                // 已缓存但不在「已缓存」页：灰色固定打勾，不可点
                item.existing -> Checkbox(checked = true, onCheckedChange = null, enabled = false)

                else -> Checkbox(checked = item.selected, onCheckedChange = { onToggle() })
            }
        }
    }
}
