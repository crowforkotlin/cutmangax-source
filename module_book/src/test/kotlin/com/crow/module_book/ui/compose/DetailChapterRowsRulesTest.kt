package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节网格行列映射纯规则测试，覆盖空数据、末行补齐与非法列数收敛。
 */
class DetailChapterRowsRulesTest {
    @Test
    fun rowCountHandlesEmptyAndNegativeCounts() {
        assertEquals(0, detailGridRowCount(count = 0, columns = 3))
        assertEquals(0, detailGridRowCount(count = -5, columns = 3))
    }

    @Test
    fun rowCountRoundsUpPartialLastRow() {
        assertEquals(1, detailGridRowCount(count = 1, columns = 2))
        assertEquals(2, detailGridRowCount(count = 4, columns = 2))
        assertEquals(3, detailGridRowCount(count = 5, columns = 2))
        assertEquals(4, detailGridRowCount(count = 10, columns = 3))
    }

    @Test
    fun rowCountCoercesInvalidColumnsToOne() {
        assertEquals(5, detailGridRowCount(count = 5, columns = 0))
        assertEquals(5, detailGridRowCount(count = 5, columns = -2))
    }

    @Test
    fun slotIndexMapsRowMajorOrder() {
        assertEquals(0, detailGridSlotIndex(row = 0, column = 0, columns = 3))
        assertEquals(2, detailGridSlotIndex(row = 0, column = 2, columns = 3))
        assertEquals(3, detailGridSlotIndex(row = 1, column = 0, columns = 3))
        assertEquals(8, detailGridSlotIndex(row = 2, column = 2, columns = 3))
    }

    @Test
    fun slotIndexCoercesInvalidBounds() {
        assertEquals(0, detailGridSlotIndex(row = -1, column = -1, columns = 3))
        assertEquals(1, detailGridSlotIndex(row = 1, column = 0, columns = 0))
        assertEquals(4, detailGridSlotIndex(row = 2, column = 2, columns = 0))
    }

    @Test
    fun partialLastRowPaddingSlotsStartAtCount() {
        val count = 5
        val columns = 3
        val rowCount = detailGridRowCount(count = count, columns = columns)
        assertEquals(2, rowCount)
        val firstPadding =
            detailGridSlotIndex(
                row = rowCount - 1,
                column = count % columns,
                columns = columns,
            )
        assertEquals(count, firstPadding)
        val lastSlot =
            detailGridSlotIndex(
                row = rowCount - 1,
                column = columns - 1,
                columns = columns,
            )
        assertTrue(lastSlot >= count)
    }

    @Test
    fun exactMultipleLastRowHasNoPaddingSlots() {
        val count = 4
        val columns = 2
        val rowCount = detailGridRowCount(count = count, columns = columns)
        assertEquals(2, rowCount)
        val lastSlot = detailGridSlotIndex(row = rowCount - 1, column = columns - 1, columns = columns)
        assertEquals(3, lastSlot)
        assertTrue(lastSlot < count)
    }
}
