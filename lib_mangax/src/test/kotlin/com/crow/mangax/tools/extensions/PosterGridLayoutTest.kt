package com.crow.mangax.tools.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterGridLayoutTest {
    @Test
    fun automaticColumnsIncludePaddingSpacingAndTextScale() {
        assertEquals(4, resolvePosterGridColumns(818f, 1f, 0))
        assertEquals(6, resolvePosterGridColumns(1308f, 1.16f, 0))
        assertEquals(3, resolvePosterGridColumns(400f, 1f, 0))
        assertEquals(3, resolvePosterGridColumns(500f, 1f, 0))
        assertEquals(1, resolvePosterGridColumns(100f, 2f, 0))
    }

    @Test
    fun manualColumnsAreLimitedOnlyWhenUnreadable() {
        assertEquals(2, resolvePosterGridColumns(1308f, 1f, 2))
        assertEquals(6, resolvePosterGridColumns(1308f, 1f, 6))
        assertEquals(3, resolvePosterGridColumns(400f, 1f, 6))
        assertEquals(6, resolvePosterGridColumns(818f, 1f, 6))
        assertEquals(3, resolvePosterGridColumns(360f, 1f, 3))
        assertEquals(3, resolvePosterGridColumns(500f, 1f, 0))
        assertEquals(2, resolvePosterGridColumns(320f, 1f, 0))
        assertEquals(1, resolvePosterGridColumns(400f, 2f, 6))
    }

    @Test
    fun automaticColumnsNeverDecreaseAsWindowWidens() {
        for (scale in listOf(1f, 1.1f, 1.5f, 2f)) {
            var previous = 1
            for (width in 240..1800) {
                val columns = resolvePosterGridColumns(width.toFloat(), scale, 0)
                assertTrue("width=$width scale=$scale", columns >= previous)
                previous = columns
            }
        }
    }

    @Test
    fun phoneAndPaneUseTheirActualAvailableWidth() {
        for (scale in listOf(1f, 1.143f, 1.17f)) {
            for (width in 360..440) {
                assertEquals("width=$width scale=$scale", 3, resolvePosterGridColumns(width.toFloat(), scale, 0))
            }
            for (width in 397..497) {
                assertEquals("pane=$width scale=$scale", 2, resolvePosterGridColumns(width.toFloat(), scale, 0, 1046f))
            }
        }
        assertEquals(2, resolvePosterGridColumns(320f, 1f, 0))
        assertEquals(2, resolvePosterGridColumns(400f, 2f, 0))
        assertEquals(4, resolvePosterGridColumns(818f, 1f, 0))
        assertEquals(6, resolvePosterGridColumns(1308f, 1.16f, 0))
        assertEquals(2, resolvePosterGridColumns(400f, 1.17f, 2))
    }

    @Test
    fun listAndGridRemainMonotonicWithinAWindow() {
        for (window in listOf(400f, 818f, 1046f, 1308f)) {
            for (scale in listOf(1f, 1.17f, 1.5f, 2f)) {
                var previousGrid = 1
                var previousList = 1
                for (width in 240..window.toInt()) {
                    val grid = resolvePosterGridColumns(width.toFloat(), scale, 0, window)
                    val list = resolveWorkListColumns(width.toFloat(), scale, window)
                    assertTrue("grid width=$width window=$window scale=$scale", grid >= previousGrid)
                    assertTrue("list width=$width window=$window scale=$scale", list >= previousList)
                    previousGrid = grid
                    previousList = list
                }
            }
        }
    }

    @Test
    fun listColumnsReserveTextWidth() {
        assertEquals(1, resolveWorkListColumns(400f, 1.17f, 1046f))
        assertEquals(2, resolveWorkListColumns(818f, 1f))
        assertEquals(3, resolveWorkListColumns(1308f, 1f))
        assertEquals(1, resolveWorkListColumns(400f, 2f))
    }

    @Test
    fun listUsesReadableColumnsAtPhonePaneAndWideSizes() {
        for (scale in listOf(1f, 1.1f, 1.17f)) {
            for (width in 360..440) {
                assertEquals(1, resolveWorkListColumns(width.toFloat(), scale))
            }
            for (width in 380..520) {
                assertEquals(1, resolveWorkListColumns(width.toFloat(), scale, 830f))
            }
            for (width in listOf(720f, 750f, 818f)) {
                assertEquals("width=$width scale=$scale", 2, resolveWorkListColumns(width, scale))
            }
            for (width in listOf(1228f, 1308f)) {
                assertEquals("width=$width scale=$scale", 3, resolveWorkListColumns(width, scale))
            }
            assertEquals(4, resolveWorkListColumns(1600f, scale))
            assertEquals(4, resolveWorkListColumns(1800f, scale))
        }
        assertEquals(1, resolveWorkListColumns(750f, 2f))
    }

    @Test
    fun coverGrowsWithCardAndRespectsHeightAndText() {
        assertEquals(109.2f, resolveWorkListCoverWidth(312f, 800f, 1.17f), 0.01f)
        assertEquals(127.05f, resolveWorkListCoverWidth(363f, 800f, 1f), 0.01f)
        assertEquals(168f, resolveWorkListCoverWidth(544f, 800f, 1f), 0.01f)
        assertEquals(100.8f, resolveWorkListCoverWidth(363f, 300f, 1f), 0.01f)
        assertTrue(resolveWorkListCoverWidth(312f, 800f, 2f) < resolveWorkListCoverWidth(312f, 800f, 1f))
        assertEquals(0f, resolveWorkListCoverWidth(0f, 300f, 2f), 0.01f)
        assertEquals(0f, resolveWorkListCoverWidth(10f, 300f, 2f), 0.01f)
    }
}
