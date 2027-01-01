package com.crow.module_discover.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.WorkView
import com.crow.module_discover.R
import com.crow.mangax.ui.compose.SortRow as MangaxSortRow

/**
 * 保留原入口签名并委托公用排序行，避免各浏览入口分别维护同一组控件。
 */
@Composable
fun SortRow(
    byHot: Boolean,
    view: WorkView,
    ascending: Boolean,
    onToggleField: (Boolean) -> Unit,
    onToggleDirection: (Boolean) -> Unit,
    horizontalPadding: Dp = 16.dp,
) {
    MangaxSortRow(
        sortLabel = stringResource(R.string.discover_sort),
        updateTimeLabel = stringResource(R.string.discover_update_time),
        hotLabel = stringResource(R.string.discover_hot),
        titlePeers = browseFilterTitles(),
        horizontalPadding = horizontalPadding,
        byHot = byHot,
        view = view,
        ascending = ascending,
        onToggleField = onToggleField,
        onToggleDirection = onToggleDirection,
    )
}

/** 同组筛选标题共用测量结果。 */
@Composable
internal fun browseFilterTitles(): List<String> =
    listOf(
        stringResource(R.string.discover_tag),
        stringResource(R.string.discover_location),
        stringResource(R.string.discover_sort),
    )
