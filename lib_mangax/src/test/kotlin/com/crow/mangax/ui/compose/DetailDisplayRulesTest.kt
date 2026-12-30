package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 详情页展示列数纯规则测试，覆盖列表固定单列、网格宽度阈值与字体缩放边界。
 */
class DetailDisplayRulesTest {
    @Test
    fun listModeAlwaysUsesSingleColumn() {
        assertEquals(1, detailColumnCount(widthDp = 1200f, fontScale = 1f, grid = false))
        assertEquals(1, detailColumnCount(widthDp = 0f, fontScale = 2f, grid = false))
    }

    @Test
    fun gridColumnCountHandlesWidthThresholds() {
        assertEquals(1, detailColumnCount(widthDp = 119f, fontScale = 1f, grid = true))
        assertEquals(1, detailColumnCount(widthDp = 120f, fontScale = 1f, grid = true))
        assertEquals(2, detailColumnCount(widthDp = 240f, fontScale = 1f, grid = true))
        assertEquals(3, detailColumnCount(widthDp = 360f, fontScale = 1f, grid = true))
        assertEquals(8, detailColumnCount(widthDp = 1000f, fontScale = 1f, grid = true))
    }

    @Test
    fun gridColumnCountAdaptsToFontScale() {
        assertEquals(2, detailColumnCount(widthDp = 360f, fontScale = 1.5f, grid = true))
        assertEquals(1, detailColumnCount(widthDp = 360f, fontScale = 2f, grid = true))
        assertEquals(3, detailColumnCount(widthDp = 720f, fontScale = 2f, grid = true))
    }

    @Test
    fun gridColumnCountFallsBackForInvalidWidth() {
        assertEquals(1, detailColumnCount(widthDp = 0f, fontScale = 1f, grid = true))
        assertEquals(1, detailColumnCount(widthDp = -360f, fontScale = 1f, grid = true))
        assertEquals(1, detailColumnCount(widthDp = Float.NaN, fontScale = 1f, grid = true))
        assertEquals(
            1,
            detailColumnCount(widthDp = Float.POSITIVE_INFINITY, fontScale = 1f, grid = true),
        )
    }

    @Test
    fun gridColumnCountIgnoresInvalidFontScale() {
        assertEquals(3, detailColumnCount(widthDp = 360f, fontScale = 0f, grid = true))
        assertEquals(3, detailColumnCount(widthDp = 360f, fontScale = -1f, grid = true))
        assertEquals(3, detailColumnCount(widthDp = 360f, fontScale = Float.NaN, grid = true))
    }
}
