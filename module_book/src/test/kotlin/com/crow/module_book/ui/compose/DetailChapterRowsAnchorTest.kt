package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节列表与网格切换时纯映射规则的边界测试。
 */
class DetailChapterRowsAnchorTest {
    @Test
    fun tabsNotPinnedChecksOffsetStrictlyAndAbsentSlotInHeader() {
        assertTrue(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 4, tabsSlotOffset = 57))
        assertFalse(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 4, tabsSlotOffset = 56))
        assertFalse(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 4, tabsSlotOffset = 10))
        assertTrue(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 0, tabsSlotOffset = null))
        assertTrue(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 2, tabsSlotOffset = null))
        assertTrue(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 3, tabsSlotOffset = null))
        assertFalse(detailTabsNotPinned(buttonsHeightPx = 56, firstVisibleIndex = 4, tabsSlotOffset = null))
    }

    @Test
    fun anchorTargetRowRejectsEmptyNegativeAndStaleRows() {
        assertNull(detailGridAnchorTargetRow(row = 0, count = 0, oldColumns = 3, newColumns = 2))
        assertNull(detailGridAnchorTargetRow(row = 0, count = -1, oldColumns = 3, newColumns = 2))
        assertNull(detailGridAnchorTargetRow(row = -1, count = 10, oldColumns = 3, newColumns = 2))
        assertNull(detailGridAnchorTargetRow(row = 5, count = 10, oldColumns = 2, newColumns = 1))
        assertNull(detailGridAnchorTargetRow(row = 3, count = 5, oldColumns = 2, newColumns = 3))
    }

    @Test
    fun anchorTargetRowSameColumnsKeepsRow() {
        assertEquals(2, detailGridAnchorTargetRow(row = 2, count = 10, oldColumns = 3, newColumns = 3))
        assertEquals(4, detailGridAnchorTargetRow(row = 4, count = 5, oldColumns = 1, newColumns = 1))
    }

    @Test
    fun anchorTargetRowMapsFirstItemBetweenGridAndList() {
        assertEquals(6, detailGridAnchorTargetRow(row = 2, count = 10, oldColumns = 3, newColumns = 1))
        assertEquals(2, detailGridAnchorTargetRow(row = 7, count = 10, oldColumns = 1, newColumns = 3))
        assertEquals(1, detailGridAnchorTargetRow(row = 1, count = 16, oldColumns = 4, newColumns = 3))
    }

    @Test
    fun anchorTargetRowHandlesTailRowsAndInvalidColumns() {
        assertEquals(2, detailGridAnchorTargetRow(row = 2, count = 10, oldColumns = 4, newColumns = 3))
        assertEquals(1, detailGridAnchorTargetRow(row = 6, count = 7, oldColumns = 1, newColumns = 4))
        assertEquals(2, detailGridAnchorTargetRow(row = 2, count = 7, oldColumns = 0, newColumns = 0))
        assertEquals(1, detailGridAnchorTargetRow(row = 5, count = 6, oldColumns = -1, newColumns = 4))
    }

    @Test
    fun anchorTargetRowAlwaysContainsOriginalFirstItemAcrossColumns() {
        val count = 1000
        for (oldColumns in 1..6) {
            val oldRowCount = detailGridRowCount(count, oldColumns)
            for (row in 0 until oldRowCount) {
                val firstItemIndex = detailGridSlotIndex(row, 0, oldColumns)
                for (newColumns in 1..6) {
                    val targetRow =
                        detailGridAnchorTargetRow(
                            row = row,
                            count = count,
                            oldColumns = oldColumns,
                            newColumns = newColumns,
                        )
                    assertNotNull(targetRow)
                    val targetRowStart = detailGridSlotIndex(targetRow!!, 0, newColumns)
                    assertTrue(
                        firstItemIndex in targetRowStart until targetRowStart + newColumns,
                    )
                }
            }
        }
    }
}
