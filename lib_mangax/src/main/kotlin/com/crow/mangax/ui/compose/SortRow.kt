package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 排序选项和方向按钮共用筛选行的对齐与滚动方式。 */
@Composable
public fun SortRow(
    sortLabel: String,
    updateTimeLabel: String,
    hotLabel: String,
    byHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    siteButton: (@Composable () -> Unit)? = null,
    view: WorkView? = null,
    titlePeers: List<String> = listOf(sortLabel),
    horizontalPadding: Dp = 16.dp,
) {
    FilterChipRow(
        title = sortLabel,
        titlePeers = titlePeers,
        horizontalPadding = horizontalPadding,
        trailingWidth = (if (siteButton == null) 0.dp else 104.dp) + if (view == null) 48.dp else 96.dp,
        modifier = modifier,
        trailingContent = {
            if (siteButton != null) {
                Box(Modifier.weight(1f, fill = false).widthIn(max = 104.dp)) {
                    siteButton()
                }
            }
            if (view != null) {
                val grid = view.grid
                DetailDisplayActions(
                    descending = !ascending,
                    grid = grid,
                    onToggleSort = { onToggleDirection(!ascending) },
                    onToggleGrid = { view.saveGrid(!grid) },
                )
            } else {
                SortDirectionButton(
                    descending = !ascending,
                    description =
                        stringResource(
                            if (ascending) {
                                com.crow.mangax.R.string.mangax_detail_display_sort_desc
                            } else {
                                com.crow.mangax.R.string.mangax_detail_display_sort_asc
                            },
                        ),
                    onClick = { onToggleDirection(!ascending) },
                )
            }
        },
    ) {
        item { FilterOptionChip(updateTimeLabel, !byHot) { if (byHot) onToggleField(false) } }
        item { FilterOptionChip(hotLabel, byHot) { if (!byHot) onToggleField(true) } }
    }
}
