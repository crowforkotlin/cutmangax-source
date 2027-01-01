package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 同组标题按实际字体宽度对齐，首个选项始终从可滚动区域的起点显示。
 * 操作按钮固定在行尾，空间不足时移至下一行，选项区域独立滚动。
 */
@Composable
public fun FilterChipRow(
    title: String,
    titlePeers: List<String>,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingWidth: Dp = 48.dp,
    content: LazyListScope.() -> Unit,
) {
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val titleWidth =
        remember(title, titlePeers, style, measurer, density) {
            val pixels =
                (titlePeers + title).distinct().maxOf { label ->
                    measurer.measure(AnnotatedString(label), style = style, softWrap = false, maxLines = 1).size.width
                }
            with(density) { pixels.toDp() }
        }
    if (trailingContent == null) {
        FilterChipLine(title, titleWidth, modifier, horizontalPadding, null, content)
    } else {
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            // 操作区挤占选项时分行，保留足够的横向滚动区域。
            if (maxWidth < titleWidth + trailingWidth + horizontalPadding * 2 + 120.dp) {
                Column {
                    FilterChipLine(title, titleWidth, Modifier, horizontalPadding, null, content)
                    Row(
                        modifier = Modifier.align(Alignment.End).padding(end = horizontalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        content = trailingContent,
                    )
                }
            } else {
                FilterChipLine(title, titleWidth, Modifier, horizontalPadding, trailingContent, content)
            }
        }
    }
}

@Composable
private fun FilterChipLine(
    title: String,
    titleWidth: Dp,
    modifier: Modifier,
    horizontalPadding: Dp,
    trailingContent: (@Composable RowScope.() -> Unit)?,
    content: LazyListScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.width(titleWidth),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        LazyRow(
            modifier = Modifier.weight(1f, fill = trailingContent != null),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        if (trailingContent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = trailingContent,
            )
        }
    }
}

/** 统一选项的主题颜色和字重。 */
@Composable
public fun FilterOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, fontWeight = FontWeight.Bold) },
    )
}

/** 带全部选项的分类和地区筛选。 */
@Composable
public fun FilterChoiceRow(
    title: String,
    titlePeers: List<String>,
    allLabel: String,
    options: List<String>,
    selected: Int,
    horizontalPadding: Dp = 16.dp,
    onSelect: (Int, String) -> Unit,
) {
    FilterChipRow(title = title, titlePeers = titlePeers, horizontalPadding = horizontalPadding) {
        item {
            FilterOptionChip(allLabel, selected == 0) { if (selected != 0) onSelect(0, allLabel) }
        }
        itemsIndexed(options) { index, label ->
            FilterOptionChip(label, selected == index + 1) {
                if (selected != index + 1) onSelect(index + 1, label)
            }
        }
    }
}
