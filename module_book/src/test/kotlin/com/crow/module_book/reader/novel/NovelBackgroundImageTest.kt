package com.crow.module_book.reader.novel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NovelBackgroundImageTest {
    @Test
    fun normalizesSettingsToSupportedRanges() {
        assertEquals(NovelBackgroundEdit(), NovelBackgroundEdit().normalized())
        assertEquals(
            NovelBackgroundEdit(100, -100, 100, 50, 20),
            NovelBackgroundEdit(0, -200, 200, 0, 50).normalized(),
        )
        assertEquals(
            NovelBackgroundEdit(300, 100, -100, 150, 0),
            NovelBackgroundEdit(500, 200, -200, 200, -1).normalized(),
        )
    }

    @Test
    fun blurClampsEdgesInBothDirections() {
        val pixels = intArrayOf(0, 90, 180)
        val result = IntArray(3)
        blurLines(pixels, result, 3, 1, 1, true)
        assertArrayEquals(intArrayOf(30, 90, 150), result)
        blurLines(pixels, result, 1, 3, 1, false)
        assertArrayEquals(intArrayOf(30, 90, 150), result)
    }

    @Test
    fun blurPreservesSinglePixelWithLargeRadius() {
        val pixel = 0x7F345678
        val result = IntArray(1)
        blurLines(intArrayOf(pixel), result, 1, 1, 20, true)
        assertArrayEquals(intArrayOf(pixel), result)
        val vertical = IntArray(1)
        blurLines(result, vertical, 1, 1, 20, false)
        assertArrayEquals(intArrayOf(pixel), vertical)
    }
}
