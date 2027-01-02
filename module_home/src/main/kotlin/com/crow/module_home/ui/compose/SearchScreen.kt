package com.crow.module_home.ui.compose

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.DetailDisplayActions
import com.crow.mangax.ui.compose.FilterChipRow
import com.crow.mangax.ui.compose.FilterOptionChip
import com.crow.mangax.ui.compose.card.WorkListCard
import com.crow.module_home.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 搜索页的筛选条件。
 *
 * [value] 直接就是接口的 `type` 参数：空串表示不限字段，芯片文案与它一一对应，
 * 这样芯片选中项和请求参数之间不需要再维护一张映射表。
 */
data class SearchFilter(
    val value: String,
    @StringRes val labelRes: Int,
)

/** 搜索结果条目的显示内容。漫画与轻小说两个列表字段不同，卡片内容却是同一份。 */
data class SearchCardUiState(
    val name: String = "",
    val author: String = "",
    val creatorLabel: Int = R.string.home_author,
    val hot: String = "",
    val cover: String = "",
    val updated: String = "",
    val alias: String = "",
    val categories: String = "",
    val year: String = "",
)

/** 搜索筛选与提示作为结果网格的首项，随结果一起滚动。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchScreen(
    filters: List<SearchFilter>,
    sort: SearchSort,
    onSort: (SearchSort) -> Unit,
    ascending: Boolean,
    onAscendingChange: (Boolean) -> Unit,
    timeProgress: SearchTimeProgress?,
    onTimeContinue: () -> Unit,
    selected: SearchFilter,
    onSelect: (SearchFilter) -> Unit,
    tips: String?,
    poster: Boolean,
    onPosterChange: (Boolean) -> Unit,
    history: List<String> = emptyList(),
    onHistoryClick: (String) -> Unit = {},
    onHistoryRemove: (String) -> Unit = {},
    onHistoryClear: () -> Unit = {},
    list: @Composable (@Composable (Int) -> Unit) -> Unit,
) {
    list { count ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                if (filters.isNotEmpty()) {
                    FilterChipRow(
                        title = stringResource(R.string.home_search_keyword),
                        titlePeers = searchFilterTitles(),
                        horizontalPadding = 0.dp,
                    ) {
                        items(filters) { filter ->
                            FilterOptionChip(stringResource(filter.labelRes), filter == selected) {
                                if (filter != selected) onSelect(filter)
                            }
                        }
                    }
                }
                FilterChipRow(
                    title = stringResource(R.string.home_search_sort),
                    titlePeers = searchFilterTitles(),
                    horizontalPadding = 0.dp,
                ) {
                    items(SearchSort.entries) { option ->
                        FilterOptionChip(stringResource(sortLabel(option)), sort == option) {
                            if (sort != option) onSort(option)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_search_result_count, count),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    DetailDisplayActions(
                        descending = !ascending,
                        grid = poster,
                        onToggleSort = { onAscendingChange(!ascending) },
                        onToggleGrid = { onPosterChange(!poster) },
                    )
                }
            }
            if (sort == SearchSort.Popular) {
                Text(
                    text = stringResource(R.string.home_search_loaded_sort_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sort == SearchSort.Updated && timeProgress != null) {
                Text(
                    text =
                        stringResource(
                            R.string.home_search_time_progress,
                            timeProgress.available,
                            timeProgress.checked,
                            timeProgress.loaded,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (timeProgress.loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (timeProgress.checked < timeProgress.loaded) {
                    TextButton(onClick = onTimeContinue) {
                        Text(
                            stringResource(
                                when {
                                    timeProgress.failed -> R.string.home_search_time_retry
                                    timeProgress.checked == 0 -> R.string.home_search_time_fetch
                                    else -> R.string.home_search_time_continue
                                },
                            ),
                        )
                    }
                }
            }
            if (tips != null) {
                SearchTips(tips, history, onHistoryClick, onHistoryRemove, onHistoryClear)
            }
        }
    }
}

@Composable
private fun searchFilterTitles(): List<String> =
    listOf(
        stringResource(R.string.home_search_keyword),
        stringResource(R.string.home_search_sort),
    )

@StringRes
private fun sortLabel(sort: SearchSort): Int =
    when (sort) {
        SearchSort.Relevance -> R.string.home_search_relevance
        SearchSort.Popular -> mangaR.string.mangax_hot
        SearchSort.Updated -> mangaR.string.mangax_update_time
    }

/**
 * 居中提示文案：淡入淡出切换（引导 → 查无结果、文案 → 列表），比直接闪现可读。
 *
 * 独立成函数是因为调用点位于 Column 作用域内，直接写 AnimatedVisibility
 * 会命中 ColumnScope 的扩展重载（要求显式接收者）而编译失败。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTips(
    tips: String?,
    history: List<String>,
    onHistoryClick: (String) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onHistoryClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = tips != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 220)),
        exit = fadeOut(animationSpec = tween(durationMillis = 120)),
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrowseMessage(icon = Icons.Outlined.Search, message = tips.orEmpty())
            if (history.isNotEmpty()) {
                Spacer(modifier = Modifier.height(dimensionResource(baseR.dimen.base_dp15)))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_search_history),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onHistoryClear) {
                        Text(text = stringResource(baseR.string.base_action_clear))
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(
                            dimensionResource(baseR.dimen.base_dp8),
                            Alignment.CenterHorizontally,
                        ),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp4)),
                ) {
                    history.forEach { entry ->
                        // 用带描边的 Surface 承载两个并列点击区：搜索与删除互不嵌套，
                        // 删除点击不会冒泡触发搜索；文字与按钮共用同一容器边界，避免超长词挤掉按钮
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                ),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier =
                                        Modifier
                                            // fill=false 让短词按内容收紧，长词最多占满剩余宽度并省略
                                            .weight(1f, fill = false)
                                            // 固定 48dp 热区不随 screenMatch 尺寸缩放，保证最小触控面积
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable(role = Role.Button) { onHistoryClick(entry) }
                                            .padding(start = 12.dp, end = 4.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = entry,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        // 视觉省略不影响读屏语义，语义层始终保留完整词条
                                        modifier =
                                            Modifier.clearAndSetSemantics {
                                                text = AnnotatedString(entry)
                                            },
                                    )
                                }
                                IconButton(
                                    onClick = { onHistoryRemove(entry) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription =
                                            stringResource(
                                                R.string.home_search_history_remove_entry,
                                                entry,
                                            ),
                                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp16)),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 搜索结果按展示方式复用同一份封面与元信息。 */
@Composable
fun SearchListItem(
    state: SearchCardUiState,
    poster: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    maxCoverWidth: Dp,
    modifier: Modifier = Modifier,
) {
    if (!poster) {
        val details = mutableListOf<String>()
        listOf(
            state.creatorLabel to state.author,
            mangaR.string.mangax_hot to state.hot,
            R.string.home_search_alias to state.alias,
            R.string.home_search_categories to state.categories,
            R.string.home_search_year to state.year,
            mangaR.string.mangax_update_time to state.updated,
        ).forEach { (label, value) ->
            if (value.isNotBlank()) details += stringResource(R.string.home_search_field, stringResource(label), value)
        }
        WorkListCard(
            title = state.name,
            cover = state.cover,
            details = details,
            onClick = onClick,
            modifier = modifier,
            selected = selected,
        )
        return
    }
    Surface(
        onClick = onClick,
        modifier =
            Modifier
                .wrapContentWidth()
                .widthIn(max = maxCoverWidth)
                .then(modifier)
                .semantics { this.selected = selected },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        PosterCover(
            title = state.name,
            cover = state.cover,
            author = if (state.creatorLabel == R.string.home_author) state.author else "",
            subtitle = listOf(state.hot, state.updated).filter { it.isNotBlank() }.joinToString(" · "),
        )
    }
}
