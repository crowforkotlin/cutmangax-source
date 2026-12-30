package com.crow.module_discover.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.crow.module_discover.R
import com.crow.mangax.ui.compose.SortRow as MangaxSortRow

/**
 * 保留原入口签名并委托公用排序行，避免各浏览入口分别维护同一组控件。
 */
@Composable
fun SortRow(
    byHot: Boolean,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
) {
    MangaxSortRow(
        sortLabel = stringResource(R.string.discover_sort),
        updateTimeLabel = stringResource(R.string.discover_update_time),
        hotLabel = stringResource(R.string.discover_hot),
        byHot = byHot,
        ascending = ascending,
        onToggleField = onToggleField,
        onToggleDirection = onToggleDirection,
    )
}
