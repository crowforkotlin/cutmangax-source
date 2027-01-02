package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.DetailGridTile
import com.crow.mangax.ui.compose.detailColumnCount
import com.crow.module_book.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.crow.base.R as baseR

// 窄屏头部固定占 4 个槽位，标签槽位下标为 3，章节行从 4 开始
private const val DETAIL_NARROW_HEADER_SLOTS = 4
private const val DETAIL_TABS_SLOT_INDEX = 3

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
 * 纯规则：判断窄屏标签行是否尚未吸顶。
 *
 * tabsSlotOffset 为 null 表示标签槽位未出现在可见项中，此时仅当首个可见项仍在头部时视为未吸顶。
 */
internal fun detailTabsNotPinned(
    buttonsHeightPx: Int,
    firstVisibleIndex: Int,
    tabsSlotOffset: Int?,
): Boolean {
    if (tabsSlotOffset != null) return tabsSlotOffset > buttonsHeightPx
    return firstVisibleIndex < DETAIL_NARROW_HEADER_SLOTS
}

/** 头部仍可见时保留原位置，避免切换网格把简介直接滚出视口。 */
internal fun detailCanAnchorGrid(
    pinEnabled: Boolean,
    firstVisibleIndex: Int,
    tabsSlotOffset: Int?,
    buttonsHeight: Int,
): Boolean =
    if (pinEnabled) {
        !detailTabsNotPinned(buttonsHeight, firstVisibleIndex, tabsSlotOffset)
    } else {
        firstVisibleIndex >= DETAIL_NARROW_HEADER_SLOTS
    }

/**
 * 纯映射：把旧列数下的章节行号映射为新列数下的行号。
 *
 * 先取旧行首项下标，再按新列数折算，使目标行包含同一首项；空表、负行号或陈旧行号返回 null。
 */
internal fun detailGridAnchorTargetRow(
    row: Int,
    count: Int,
    oldColumns: Int,
    newColumns: Int,
): Int? {
    if (count <= 0 || row < 0) return null
    val safeOldColumns = oldColumns.coerceAtLeast(1)
    val safeNewColumns = newColumns.coerceAtLeast(1)
    if (row >= detailGridRowCount(count, safeOldColumns)) return null
    val firstItemIndex = detailGridSlotIndex(row, 0, safeOldColumns)
    if (firstItemIndex >= count) return null
    return firstItemIndex / safeNewColumns
}

/** 错误提示占独立槽位，重试期间仍可能保留已有章节。 */
internal fun detailChapterHeaderCount(
    narrow: Boolean,
    hasError: Boolean,
): Int = (if (narrow) DETAIL_NARROW_HEADER_SLOTS else 0) + (if (hasError) 1 else 0)

internal class DetailViewportLayout {
    var narrow: Boolean? = null
    var columns: Int = 1
    var grid: Boolean = false
    var pinned: BookPinnedStackState? = null
    var correction: Job? = null
}

internal fun detailChapterVisible(
    offset: Int,
    size: Int,
    obstruction: Int,
): Boolean = size > 0 && offset + size > obstruction

internal fun detailViewportScrollOffset(
    offset: Int,
    oldObstruction: Int,
    newObstruction: Int,
): Int = -newObstruction - (offset - oldObstruction).coerceAtLeast(0)

internal fun detailViewportTarget(
    wasNarrow: Boolean,
    narrow: Boolean,
    firstVisibleIndex: Int,
    firstVisibleOffset: Int,
    chapterIndex: Int?,
    chapterCount: Int,
    columns: Int,
    hasError: Boolean,
): Int? {
    if (!wasNarrow && narrow && firstVisibleIndex == 0 && firstVisibleOffset == 0) return 0
    if (chapterIndex == null || chapterIndex !in 0 until chapterCount) return null
    return detailChapterHeaderCount(narrow, hasError) + chapterIndex / columns.coerceAtLeast(1)
}

/** 分栏或列数改变时，用旧行的首章定位新行，保留行内滚动偏移。 */
@Composable
internal fun PreserveDetailViewport(
    previous: DetailViewportLayout,
    listState: LazyListState,
    narrow: Boolean,
    columns: Int,
    grid: Boolean,
    hasError: Boolean,
    chapterCount: Int,
    pinned: BookPinnedStackState? = null,
) {
    val scope = rememberCoroutineScope()
    SideEffect {
        val wasNarrow = previous.narrow
        if (wasNarrow != narrow || previous.columns != columns || previous.grid != grid) {
            previous.correction?.cancel()
            previous.correction = null
        }
        if (wasNarrow != null && previous.grid == grid && (wasNarrow != narrow || previous.columns != columns)) {
            val info = listState.layoutInfo
            val oldPinned = previous.pinned
            val tabsOffset = info.visibleItemsInfo.firstOrNull { it.index == DETAIL_TABS_SLOT_INDEX }?.offset
            val oldObstruction =
                if (wasNarrow && oldPinned?.pinEnabled == true &&
                    !detailTabsNotPinned(oldPinned.buttonsSlotPx, listState.firstVisibleItemIndex, tabsOffset)
                ) {
                    oldPinned.obstructionHeightPx
                } else {
                    0
                }
            val chapter =
                info.visibleItemsInfo.firstOrNull {
                    it.key is Int && detailChapterVisible(it.offset, it.size, oldObstruction)
                }
            val firstIndex = chapter?.key as? Int
            val target =
                detailViewportTarget(
                    wasNarrow,
                    narrow,
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                    firstIndex,
                    chapterCount,
                    columns,
                    hasError,
                )
            if (target != null) {
                listState.requestScrollToItem(
                    index = target,
                    scrollOffset =
                        if (target == 0 || (!wasNarrow && narrow && pinned?.buttonsHeightPx == 0)) {
                            0
                        } else {
                            val newObstruction =
                                if (narrow && pinned != null) {
                                    pinned.obstructionHeightPx
                                } else {
                                    0
                                }
                            detailViewportScrollOffset(chapter?.offset ?: 0, oldObstruction, newObstruction)
                        },
                )
                if (!wasNarrow && narrow && pinned != null && target > 0 &&
                    pinned.pinEnabled && pinned.buttonsHeightPx == 0 && !listState.isScrollInProgress
                ) {
                    previous.correction =
                        scope.launch {
                            val ready =
                                snapshotFlow {
                                    Triple(pinned.buttonsHeightPx, pinned.tabsHeightPx, listState.isScrollInProgress)
                                }.first { (buttons, tabs, scrolling) -> scrolling || (buttons > 0 && tabs > 0) }
                            if (!ready.third && previous.narrow == true && previous.pinned === pinned && !listState.isScrollInProgress &&
                                listState.firstVisibleItemIndex == target && listState.firstVisibleItemScrollOffset == 0
                            ) {
                                listState.requestScrollToItem(target, -pinned.obstructionHeightPx)
                            }
                        }
                }
            }
        }
        previous.narrow = narrow
        previous.columns = columns
        previous.grid = grid
        previous.pinned = pinned
    }
}

/**
 * 列表/网格切换按钮点击时记录旧模式首个可见章节行，并同步对齐新布局的目标行。
 *
 * grid 为切换前的模式；pinned 为 null 表示宽屏且无头部遮挡。窄屏标签尚未吸顶或列表未测量时
 * 不滚动，已吸顶与宽屏直接按可见项映射并调用 requestScrollToItem，避免监听与异步偏移。
 */
internal fun LazyListState.requestDetailGridAnchor(
    grid: Boolean,
    count: Int,
    density: Density,
    pinned: BookPinnedStackState? = null,
    hasError: Boolean = false,
) {
    if (count <= 0) return
    val info = layoutInfo
    val visibleItems = info.visibleItemsInfo
    val viewportWidthPx = info.viewportSize.width
    val viewportHeightPx = info.viewportSize.height
    if (
        visibleItems.isEmpty() ||
        viewportWidthPx <= 0 ||
        viewportHeightPx <= 0 ||
        !density.density.isFinite() ||
        density.density <= 0f
    ) {
        return
    }

    val widthDp = viewportWidthPx.toFloat() / density.density
    val oldColumns = detailColumnCount(widthDp, density.fontScale, grid)
    val newColumns = detailColumnCount(widthDp, density.fontScale, !grid)
    val headerCount = detailChapterHeaderCount(narrow = pinned != null, hasError = hasError)
    val oldRowCount = detailGridRowCount(count, oldColumns)
    // 刷新期间布局项总数可能与当前数据不一致，继续使用旧布局会按陈旧行号定位
    if (info.totalItemsCount != headerCount + oldRowCount) return

    val obstructionHeightPx =
        if (pinned == null) {
            0
        } else {
            pinned.obstructionHeightPx
        }
    if (pinned != null) {
        val tabsSlotOffset =
            visibleItems.firstOrNull { it.index == DETAIL_TABS_SLOT_INDEX }?.offset
        if (!detailCanAnchorGrid(
                pinned.pinEnabled,
                visibleItems.first().index,
                tabsSlotOffset,
                pinned.buttonsSlotPx,
            )
        ) {
            return
        }
    }

    val row =
        visibleItems
            .firstOrNull { item ->
                val itemRow = item.index - headerCount
                // 跳过头部、陈旧行、零高度项以及完全位于视口外或被遮挡的项
                itemRow in 0 until oldRowCount &&
                    item.size > 0 &&
                    item.offset < viewportHeightPx &&
                    item.offset + item.size > obstructionHeightPx
            }?.let { it.index - headerCount }
            ?: return
    val targetRow = detailGridAnchorTargetRow(row, count, oldColumns, newColumns) ?: return
    requestScrollToItem(
        index = headerCount + targetRow,
        scrollOffset = -obstructionHeightPx,
    )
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
    slide: DetailChapterSlide? = null,
    stateAt: (Int) -> ChapterItemState,
    onItemClick: (Int) -> Unit,
) {
    val safeColumns = if (grid) columns.coerceAtLeast(1) else 1
    val old = slide?.outgoing.orEmpty()
    val currentRows = detailGridRowCount(count, safeColumns)
    val oldRows = old.maxOfOrNull { detailGridRowCount(it.count, safeColumns) } ?: 0
    val rows = detailSlideRowCount(currentRows, oldRows, slide?.active == true)
    if (rows <= 0) return
    items(count = rows, key = { row -> detailGridSlotIndex(row, 0, safeColumns) }) { row ->
        DetailSlidingRow(slide, row < currentRows, row, safeColumns) { previous ->
            if (previous != null) {
                DetailChapterRow(row, safeColumns, grid, previous.count, previous.stateAt, null)
            } else {
                DetailChapterRow(row, safeColumns, grid, count, stateAt, onItemClick)
            }
        }
    }
}

@Composable
private fun DetailChapterRow(
    row: Int,
    columns: Int,
    grid: Boolean,
    count: Int,
    stateAt: (Int) -> ChapterItemState,
    onItemClick: ((Int) -> Unit)?,
) {
    if (!grid) {
        ChapterItemCard(state = stateAt(row), onClick = onItemClick?.let { click -> { click(row) } })
        return
    }
    Row(
        modifier =
            Modifier.fillMaxWidth().padding(
                horizontal = dimensionResource(baseR.dimen.base_dp5),
                vertical = dimensionResource(baseR.dimen.base_dp2_5),
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (column in 0 until columns) {
            val index = detailGridSlotIndex(row, column, columns)
            if (index < count) {
                val state = stateAt(index)
                DetailGridTile(
                    title = readingLabel(state.name),
                    onClick = onItemClick?.let { click -> { click(index) } },
                    modifier = Modifier.weight(1f),
                    highlighted = state.isRead,
                    badge = if (state.isCached) stringResource(R.string.book_download_cached) else null,
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
