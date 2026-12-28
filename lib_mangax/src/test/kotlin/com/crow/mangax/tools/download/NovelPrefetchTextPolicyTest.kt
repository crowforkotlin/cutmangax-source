package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPrefetchTextPolicyTest {
    @Test
    fun contentLengthAcceptsKnownWithinLimitAndUnknownLength() {
        val max = NOVEL_PREFETCH_TEXT_MAX_BYTES
        assertTrue(canAcceptNovelPrefetchContentLength(0L, max))
        assertTrue(canAcceptNovelPrefetchContentLength(max.toLong(), max))
        assertTrue(canAcceptNovelPrefetchContentLength(-1L, max))
        assertFalse(canAcceptNovelPrefetchContentLength(max.toLong() + 1L, max))
        assertFalse(canAcceptNovelPrefetchContentLength(0L, 0))
    }

    @Test
    fun limitRejectsOnlyBytesBeyondCap() {
        val max = 16
        assertFalse(exceedsNovelPrefetchLimit(0L, max))
        assertFalse(exceedsNovelPrefetchLimit(max.toLong(), max))
        assertTrue(exceedsNovelPrefetchLimit(max.toLong() + 1L, max))
        assertTrue(exceedsNovelPrefetchLimit(0L, 0))
    }

    @Test
    fun nextReadSizeStopsAtCapPlusOneProbe() {
        val max = 100
        assertEquals(101, nextNovelPrefetchReadSize(0L, 8192, max))
        assertEquals(91, nextNovelPrefetchReadSize(10L, 8192, max))
        assertEquals(8192, nextNovelPrefetchReadSize(0L, 8192, 1_000_000))
        assertEquals(51, nextNovelPrefetchReadSize(50L, 8192, max))
        assertEquals(1, nextNovelPrefetchReadSize(100L, 8192, max))
        assertEquals(0, nextNovelPrefetchReadSize(101L, 8192, max))
        assertEquals(0, nextNovelPrefetchReadSize(0L, 8192, 0))
    }
}
