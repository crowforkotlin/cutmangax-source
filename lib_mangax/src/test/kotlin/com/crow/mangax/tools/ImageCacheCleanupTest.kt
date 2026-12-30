package com.crow.mangax.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ImageCacheCleanupTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val dayMillis = 24L * 60L * 60L * 1000L

    @Test
    fun `invalid settings fall back to off`() {
        assertEquals(0, sanitizeThresholdMb(0))
        assertEquals(64, sanitizeThresholdMb(64))
        assertEquals(128, sanitizeThresholdMb(128))
        assertEquals(256, sanitizeThresholdMb(256))
        assertEquals(0, sanitizeThresholdMb(-1))
        assertEquals(0, sanitizeThresholdMb(32))
        assertEquals(0, sanitizeThresholdMb(512))

        assertEquals(0, sanitizePeriodDays(0))
        assertEquals(7, sanitizePeriodDays(7))
        assertEquals(14, sanitizePeriodDays(14))
        assertEquals(30, sanitizePeriodDays(30))
        assertEquals(0, sanitizePeriodDays(-7))
        assertEquals(0, sanitizePeriodDays(15))
    }

    @Test
    fun `option lists keep off first and accept every entry`() {
        assertEquals(0, ImageCacheCleanup.THRESHOLD_MB_OPTIONS.first())
        assertEquals(0, ImageCacheCleanup.PERIOD_DAYS_OPTIONS.first())
        assertTrue(ImageCacheCleanup.THRESHOLD_MB_OPTIONS.all { sanitizeThresholdMb(it) == it })
        assertTrue(ImageCacheCleanup.PERIOD_DAYS_OPTIONS.all { sanitizePeriodDays(it) == it })
    }

    @Test
    fun `every configured threshold triggers at its byte limit`() {
        for (mb in ImageCacheCleanup.THRESHOLD_MB_OPTIONS) {
            val limit = mb.toLong() * 1024L * 1024L
            if (mb == ImageCacheCleanup.OFF) {
                assertFalse(isSizeReached(limit, mb))
            } else {
                assertTrue(isSizeReached(limit, mb))
                assertFalse(isSizeReached(limit - 1L, mb))
            }
        }
    }

    @Test
    fun `cleanup is enabled only by a valid non off setting`() {
        assertFalse(isEnabled(0, 0))
        assertFalse(isEnabled(32, 15))
        assertTrue(isEnabled(64, 0))
        assertTrue(isEnabled(0, 7))
        assertTrue(isEnabled(256, 30))
    }

    @Test
    fun `threshold triggers at exact limit and ignores off or invalid values`() {
        val limit64 = 64L * 1024L * 1024L

        assertEquals(limit64, thresholdBytes(64))
        assertTrue(isSizeReached(limit64, 64))
        assertTrue(isSizeReached(limit64 + 1L, 64))
        assertFalse(isSizeReached(limit64 - 1L, 64))
        assertFalse(isSizeReached(limit64, 0))
        assertFalse(isSizeReached(limit64, 32))
        assertFalse(isSizeReached(-1L, 64))
    }

    @Test
    fun `cycle anchor resets to local start of day`() {
        val calendar =
            Calendar.getInstance(utc).apply {
                set(2025, Calendar.MARCH, 15, 18, 20, 30)
                set(Calendar.MILLISECOND, 123)
            }
        val startOfDay =
            Calendar
                .getInstance(utc)
                .apply {
                    set(2025, Calendar.MARCH, 15, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

        assertEquals(startOfDay, cycleAnchor(calendar.timeInMillis, utc))
    }

    @Test
    fun `period uses elapsed days and rejects rollback or missing anchor`() {
        val last = 1_000L * dayMillis

        assertFalse(isPeriodDue(last + dayMillis, last, 0))
        assertFalse(isPeriodDue(last + dayMillis, last, 15))
        assertFalse(isPeriodDue(last + 7L * dayMillis - 1L, last, 7))
        assertTrue(isPeriodDue(last + 7L * dayMillis, last, 7))
        assertTrue(isPeriodDue(last + 14L * dayMillis, last, 14))
        assertTrue(isPeriodDue(last + 30L * dayMillis, last, 30))
        assertFalse(isPeriodDue(last - 1L, last, 7))
        assertFalse(isPeriodDue(last + 30L * dayMillis, 0L, 30))
        assertFalse(isPeriodDue(last + 30L * dayMillis, -1L, 30))
    }

    @Test
    fun `either size or period condition can trigger cleanup`() {
        val last = 1_000L * dayMillis
        val limit64 = 64L * 1024L * 1024L
        val periodDue = isPeriodDue(last + 7L * dayMillis, last, 7)
        val sizeReached = isSizeReached(limit64, 64)

        assertTrue(periodDue || isSizeReached(0L, 64))
        assertTrue(sizeReached || isPeriodDue(last + dayMillis, last, 7))
        assertFalse(isPeriodDue(last + dayMillis, last, 7) || isSizeReached(limit64 - 1L, 64))
    }
}
