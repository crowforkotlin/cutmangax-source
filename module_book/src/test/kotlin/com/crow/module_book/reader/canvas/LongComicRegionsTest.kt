package com.crow.module_book.reader.canvas

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LongComicRegionsTest {
    @Test fun longOffsetWaitsForTheRealPageInsteadOfScrollingThroughPlaceholders() {
        assertNull(stripRestoreOffset(-6997, 0, false))
        assertEquals(6997, stripRestoreOffset(-6997, 20_000, false))
        assertEquals(0, stripRestoreOffset(0, 0, false))
    }

    @Test fun lateImageCannotReverseNavigationOrCrossIntoTheNextPage() {
        assertEquals(0, stripRestoreOffset(-6997, 0, true))
        assertEquals(0, stripRestoreOffset(-6997, 20_000, true))
        assertEquals(999, stripRestoreOffset(-6997, 1000, false))
        assertEquals(999, stripRestoreOffset(Int.MIN_VALUE, 1000, false))
        assertEquals(0, stripRestoreOffset(20, 1000, false))
    }

    @Test fun scrollingWindowIsBoundedAtBothEnds() {
        val image = LongComicRegions(RegionSource(null, null), 1080, 24000, 1)
        assertTrue(image.visible(-0.2f, -0.1f).isEmpty())
        assertTrue(image.visible(1f, 1.5f).isEmpty())
        assertEquals(0..3, image.visible(0f, 1f))
        assertEquals(11..14, image.visible(0.5f, 0.6f))
        assertEquals(23..23, image.visible(0.995f, 1.1f))
    }

    @Test fun windowTilesRespectPixelBudgetForSampledWidth() {
        val standard = LongComicRegions(RegionSource(null, null), 1080, 24000, 1)
        assertEquals(4, standard.maxTiles)
        assertEquals(0..3, standard.visible(0f, 1f))

        val wide = LongComicRegions(RegionSource(null, null), 2048, 24000, 1)
        assertEquals(2, wide.maxTiles)
        assertEquals(0..1, wide.visible(0f, 1f))

        val sampled = LongComicRegions(RegionSource(null, null), 4096, 24000, 2)
        assertEquals(2, sampled.maxTiles)
        assertEquals(0..1, sampled.visible(0f, 1f))

        val narrow = LongComicRegions(RegionSource(null, null), 1024, 24000, 1)
        assertEquals(4, narrow.maxTiles)
        assertEquals(0..3, narrow.visible(0f, 1f))
    }

    @Test fun prefetchExtendsVisibleWindowByAtMostOneTile() {
        val image = LongComicRegions(RegionSource(null, null), 1080, 24000, 1)
        assertEquals(0..1, image.visible(0f, 0.03f))
        assertEquals(11..12, image.visible(0.5f, 0.505f))
        assertEquals(23..23, image.visible(0.99f, 1f))
    }

    @Test fun visibleWindowStaysBoundedForWideAndExtremeImages() {
        val huge = LongComicRegions(RegionSource(null, null), 65_535, 250_000, 1)
        assertEquals(1, huge.maxTiles)
        assertEquals(122..122, huge.visible(0.5f, 0.5001f))

        val tall = LongComicRegions(RegionSource(null, null), 1080, Int.MAX_VALUE, 1)
        assertEquals(0..3, tall.visible(0f, 1f))
        val tail = tall.visible(0.5f, 0.500001f)
        assertTrue(tail.first >= 0)
        assertTrue(tail.last - tail.first < 4)

        val empty = LongComicRegions(RegionSource(null, null), 1080, 0, 1)
        assertTrue(empty.visible(0f, 1f).isEmpty())

        val fallbackSample = LongComicRegions(RegionSource(null, null), 1080, 24000, 0)
        assertEquals(0..3, fallbackSample.visible(0f, 1f))
    }

    @Test fun missingSourceDecodeBatchSkipsCallbacks() =
        runBlocking {
            val image = LongComicRegions(RegionSource(null, null), 1080, 24000, 1)
            val decoded = mutableListOf<Int>()
            image.decodeBatch(listOf(0, 1, -1)) { index, _ -> decoded.add(index) }
            assertTrue(decoded.isEmpty())
        }

    @Test fun readUsesLocalFileWithoutCache() {
        val file = File.createTempFile("long-comic", ".tmp")
        try {
            assertEquals(7, RegionSource(file, "missing").read { 7 })
            assertNull(RegionSource(null, null).read { 7 })
        } finally {
            file.delete()
        }
    }
}
