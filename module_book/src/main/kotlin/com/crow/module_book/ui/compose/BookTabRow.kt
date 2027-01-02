package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.compose.theme.textOn

/**
 * 书页里的分段选择器（Compose 版）。
 *
 * 对应原来的 `TabLayout`（`app:tabMode="scrollable"`）：标签多时横向滚动，
 * 选中项带下划线。分组选择器与章节分段选择器共用这一个实现。
 *
 * @param labels 标签文字（已做简繁转换）
 * @param selectedIndex 当前选中项；越界时按边界收敛，避免重建瞬间抛异常
 * @param onSelect 点击了**另一个**标签时回调，重复点当前项不触发
 */
@Composable
fun BookTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    val selected = selectedIndex.coerceIn(0, labels.lastIndex)
    ScrollableTabRow(
        selectedTabIndex = selected,
        modifier = modifier.fillMaxWidth(),
        edgePadding = 0.dp,
        containerColor = MangaXThemeDefaults.pageBackground,
        contentColor = MaterialTheme.colorScheme.primary.textOn(MangaXThemeDefaults.pageBackground),
        divider = {},
    ) {
        labels.forEachIndexed { index, label ->
            Tab(
                selected = index == selected,
                onClick = { if (index != selected) onSelect(index) },
                text = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}
