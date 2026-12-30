package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.DetailGridTile
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 纯规则：按条目数和列数计算网格行数，空列表返回 0，非法列数按 1 列处理。
 */
internal fun detailGridRowCount(
    count: Int,
    columns: Int,
): Int {
    if (count <= 0) return 0
    val safeColumns = columns.coerceAtLeast(1)
    return count / safeColumns + if (count % safeColumns == 0) 0 else 1
}

/**
 * 纯规则：将行号与列号映射为行优先的一维下标，越界负值收敛到首行首列。
 */
internal fun detailGridSlotIndex(
    row: Int,
    column: Int,
    columns: Int,
): Int {
    val safeColumns = columns.coerceAtLeast(1)
    return row.coerceAtLeast(0) * safeColumns + column.coerceAtLeast(0)
}

/**
 * 章节列表/网格的行级懒加载入口，小说页也可复用同一契约。
 *
 * 列表直接复用 [ChapterItemCard]；网格按行懒加载，末行不足的槽位用等宽占位补齐，
 * 全程按下标即时计算，不构造分块或整表副本。
 */
internal fun LazyListScope.detailChapterRows(
    count: Int,
    grid: Boolean,
    columns: Int,
    rowModifier: Modifier = Modifier,
    stateAt: (Int) -> ChapterItemState,
    onItemClick: (Int) -> Unit,
) {
    if (count <= 0) return
    if (!grid) {
        items(count = count) { index ->
            ChapterItemCard(
                state = stateAt(index),
                onClick = { onItemClick(index) },
                modifier = rowModifier,
            )
        }
        return
    }

    val safeColumns = columns.coerceAtLeast(1)
    val rowCount = detailGridRowCount(count, safeColumns)
    items(count = rowCount) { row ->
        Row(
            modifier =
                rowModifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = dimensionResource(baseR.dimen.base_dp5),
                        vertical = dimensionResource(baseR.dimen.base_dp2_5),
                    ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (column in 0 until safeColumns) {
                val index = detailGridSlotIndex(row, column, safeColumns)
                if (index < count) {
                    DetailGridRowCell(
                        index = index,
                        stateAt = stateAt,
                        onItemClick = onItemClick,
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 单行内的章节网格单元，读取状态后才做繁简转换与已下载文案解析。
 */
@Composable
private fun RowScope.DetailGridRowCell(
    index: Int,
    stateAt: (Int) -> ChapterItemState,
    onItemClick: (Int) -> Unit,
) {
    val state = stateAt(index)
    DetailGridTile(
        title = readingLabel(state.name),
        onClick = { onItemClick(index) },
        modifier = Modifier.weight(1f),
        highlighted = state.isRead,
        badge =
            if (state.isCached) {
                stringResource(R.string.book_download_cached)
            } else {
                null
            },
    )
}
