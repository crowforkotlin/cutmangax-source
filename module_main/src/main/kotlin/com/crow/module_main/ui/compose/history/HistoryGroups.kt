package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import com.crow.module_main.R
import java.util.TimeZone

/**
 * 分组标题：复用主题字体与配色，深浅色与动态色自动跟随 colorScheme；不限制行数，窄屏大字可换行。
 * 水平 5.dp 与 LocalHistoryCard 内部左右内边距一致，叠加列表自身内边距后与卡片左边距对齐。
 */
@Composable
internal fun HistoryGroupHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 5.dp, end = 5.dp, top = 10.dp, bottom = 2.dp)
                .semantics { heading() },
    )
}

/** 按数据快照与时区记住分组，列表滚动或普通重组时不重复扫描；仅本机记录或时区变化时重算。 */
@Composable
internal fun rememberLocalHistoryGroups(
    items: List<LocalHistoryItem>,
    timeZoneId: String,
): List<LocalHistoryGroup> =
    remember(items, timeZoneId) {
        groupLocalHistoryByDay(items, TimeZone.getTimeZone(timeZoneId))
    }

/**
 * 本机记录共用列表段：按本地自然日插入标题，条目 key 保持原 `local-uuid` 不变，返回与滚动定位不失效。
 */
internal fun LazyListScope.localHistorySection(
    groups: List<LocalHistoryGroup>,
    stamp: HistoryDayStamp,
    dateLabeler: HistoryDateLabeler,
    onLocalClick: (LocalHistoryItem) -> Unit,
    onLocalDelete: (LocalHistoryItem) -> Unit,
) {
    groups.forEach { group ->
        item(key = "local-header-${group.dayKey ?: "unknown"}") {
            HistoryDayHeader(group = group, stamp = stamp, dateLabeler = dateLabeler)
        }
        items(items = group.items, key = { "local-${it.mUuid}" }) { item ->
            LocalHistoryCard(
                item = item,
                onClick = { onLocalClick(item) },
                onDelete = { onLocalDelete(item) },
            )
        }
    }
}

/**
 * 云端分页没有阅读时间，不参与日期分组；仅当已有真实记录（不含占位项）时在其前插入一次分隔标题。
 */
internal fun LazyListScope.cloudHistoryHeader(paging: LazyPagingItems<*>?) {
    cloudHistoryHeader(paging != null && paging.itemSnapshotList.items.isNotEmpty())
}

/**
 * 搜索列表按过滤后的云端结果决定是否显示分隔标题，云端无匹配时不留下空标题。
 */
internal fun LazyListScope.cloudHistoryHeader(show: Boolean) {
    if (!show) return
    item(key = "cloud-header") {
        HistoryGroupHeader(title = stringResource(R.string.main_history_group_cloud))
    }
}

@Composable
private fun HistoryDayHeader(
    group: LocalHistoryGroup,
    stamp: HistoryDayStamp,
    dateLabeler: HistoryDateLabeler,
) {
    val title =
        when (historyDayKind(group.dayKey, stamp)) {
            HistoryDayKind.TODAY -> stringResource(R.string.main_history_group_today)
            HistoryDayKind.YESTERDAY -> stringResource(R.string.main_history_group_yesterday)
            HistoryDayKind.UNKNOWN -> stringResource(R.string.main_history_group_unknown_time)
            HistoryDayKind.LOCAL_DATE -> rememberLocalizedHistoryDate(group.labelTimestamp, dateLabeler)
        }
    HistoryGroupHeader(title = title)
}

@Composable
private fun rememberLocalizedHistoryDate(
    timestampMs: Long,
    dateLabeler: HistoryDateLabeler,
): String =
    remember(timestampMs, dateLabeler) {
        dateLabeler.format(timestampMs)
    }
