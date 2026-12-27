package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
