package com.crow.module_bookshelf.ui.compose

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 排序工具栏宽度判定：标签宽度均按当前字体比例实测后传入。 */
class BookshelfToolbarLayoutTest {
    @Test
    fun wideLayoutKeepsChipsWhenMeasuredContentFits() {
        assertTrue(
            bookshelfSortChipsFit(
                availableWidthDp = 360f,
                prefixWidthDp = 28f,
                chipLabelWidthsDp = listOf(56f, 56f, 56f),
                spacingDp = 5f,
                chipHorizontalPaddingDp = 32f,
            ),
        )
    }

    @Test
    fun largeFontFallsBackToCompactSelector() {
        assertFalse(
            bookshelfSortChipsFit(
                availableWidthDp = 360f,
                prefixWidthDp = 56f,
                chipLabelWidthsDp = listOf(112f, 112f, 112f),
                spacingDp = 5f,
                chipHorizontalPaddingDp = 32f,
            ),
        )
    }

    @Test
    fun longTranslationFallsBackToCompactSelector() {
        assertFalse(
            bookshelfSortChipsFit(
                availableWidthDp = 300f,
                prefixWidthDp = 56f,
                chipLabelWidthsDp = listOf(80f, 88f, 80f),
                spacingDp = 5f,
                chipHorizontalPaddingDp = 32f,
            ),
        )
    }

    @Test
    fun exactWidthStillKeepsWideChips() {
        // 28 + (56 + 32) * 3 + 5 * 3 = 307，恰好等于可用宽度时仍保留三个筛选项
        assertTrue(
            bookshelfSortChipsFit(
                availableWidthDp = 307f,
                prefixWidthDp = 28f,
                chipLabelWidthsDp = listOf(56f, 56f, 56f),
                spacingDp = 5f,
                chipHorizontalPaddingDp = 32f,
            ),
        )
    }
}
