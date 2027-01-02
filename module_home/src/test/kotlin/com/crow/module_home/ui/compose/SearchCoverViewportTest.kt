package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCoverViewportTest {
    private fun width(
        height: Float,
        scale: Float = 1f,
        poster: Boolean = true,
        filters: Boolean = true,
    ): Float = resolveSearchCoverWidth(height, scale, poster, filters, 234f)

    @Test
    fun shortViewportBudgetsOnlyVisibleHeaderRows() {
        assertEquals(122.625f, width(400f), 0.01f)
        assertEquals(149.625f, width(400f, filters = false), 0.01f)
        assertTrue(width(400f, filters = false) > width(400f))
    }

    @Test
    fun ordinaryTextScalesFitFirstPosterRow() {
        for (scale in listOf(1f, 1.143f, 1.17f)) {
            val imageWidth = width(400f, scale = scale)
            // 三行头部和网格留白共占 182dp，剩余空间可容纳首排封面。
            assertTrue(imageWidth / (9f / 16f) + 182f <= 400f)
            assertEquals(122.625f, imageWidth, 0.01f)
        }
    }

    @Test
    fun classicLabelsAndLargeTextRetainReadableWidth() {
        assertEquals(108f, width(400f, poster = false), 0.01f)
        assertEquals(192f, width(400f, scale = 2f), 0.01f)
        assertTrue(width(550f, poster = false) > width(400f, poster = false))
    }

    @Test
    fun extremeAndAmpleViewportsKeepBounds() {
        assertEquals(108f, width(100f), 0.01f)
        assertEquals(234f, width(1000f), 0.01f)
        assertEquals(234f, width(Float.POSITIVE_INFINITY), 0.01f)
        assertEquals(234f, width(0f), 0.01f)
        assertEquals(90f, resolveSearchCoverWidth(100f, 2f, true, true, 90f), 0.01f)
    }

    @Test
    fun classicAuthorReservesSpaceInShortWindows() {
        val classic = resolveSearchCoverWidth(500f, 1f, false, true, 234f, hasAuthor = true)
        val withoutAuthor = resolveSearchCoverWidth(500f, 1f, false, true, 234f)
        assertEquals(151.5f, classic, 0.01f)
        assertTrue(classic < withoutAuthor)
        assertEquals(
            resolveSearchCoverWidth(500f, 1.17f, true, true, 234f),
            resolveSearchCoverWidth(500f, 1.17f, true, true, 234f, hasAuthor = true),
            0.01f,
        )
    }
}
