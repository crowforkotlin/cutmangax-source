package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchGridLayoutTest {
    @Test
    fun posterColumnsRespectAvailableWidthAndFontScale() {
        assertEquals(6, resolveSearchGridLayout(true, 6, 1f, 1308f).fixedColumns)
        assertEquals(3, resolveSearchGridLayout(true, 6, 1f, 450f).fixedColumns)
        assertEquals(3, resolveSearchGridLayout(true, 6, 1f, 400f).fixedColumns)
        assertEquals(1, resolveSearchGridLayout(true, 6, 2f, 360f).fixedColumns)
        assertEquals(4, resolveSearchGridLayout(true, 0, 1.1f, 818f).fixedColumns)
    }

    @Test
    fun listUsesOneColumnInPaneAndAtMostThreeInFullWidth() {
        assertEquals(1, resolveSearchGridLayout(false, 6, 1f, 450f).fixedColumns)
        assertEquals(3, resolveSearchGridLayout(false, 0, 1f, 1308f).fixedColumns)
        assertEquals(1, resolveSearchGridLayout(false, 0, 2f, 450f).fixedColumns)
    }

    @Test
    fun listColumnsNeverDecreaseAsWindowWidens() {
        for (scale in listOf(1f, 1.1f, 1.5f, 2f)) {
            var previous = 1
            for (width in 240..1800) {
                val columns = resolveSearchGridLayout(false, 0, scale, width.toFloat()).fixedColumns
                assertTrue("width=$width scale=$scale", columns >= previous)
                previous = columns
            }
        }
    }

    @Test
    fun searchUsesSharedPhoneAndPaneRules() {
        assertEquals(3, resolveSearchGridLayout(true, 0, 1.17f, 411f).fixedColumns)
        assertEquals(2, resolveSearchGridLayout(true, 0, 1.17f, 497f, 1046f).fixedColumns)
        assertEquals(1, resolveSearchGridLayout(false, 0, 1.17f, 497f, 1046f).fixedColumns)
        assertEquals(3, resolveSearchGridLayout(false, 0, 1f, 1308f).fixedColumns)
    }

    @Test
    fun listUsesContainerWidthWithoutShrinkingAtNormalFontScales() {
        for (scale in listOf(1f, 1.1f, 1.17f)) {
            assertEquals(1, resolveSearchGridLayout(false, 0, scale, 411f).fixedColumns)
            assertEquals(1, resolveSearchGridLayout(false, 0, scale, 450f, 830f).fixedColumns)
            assertEquals(2, resolveSearchGridLayout(false, 0, scale, 750f, 830f).fixedColumns)
            assertEquals(2, resolveSearchGridLayout(false, 0, scale, 818f).fixedColumns)
            assertEquals(3, resolveSearchGridLayout(false, 0, scale, 1228f).fixedColumns)
            assertEquals(3, resolveSearchGridLayout(false, 0, scale, 1308f).fixedColumns)
        }
    }
}
