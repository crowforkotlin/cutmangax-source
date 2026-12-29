package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class ComicDownloadMeterTest {
    @Test
    fun resolvesFromCoroutineContext() {
        val meter = ComicDownloadMeter()
        val context = EmptyCoroutineContext + meter
        assertTrue(context[ComicDownloadMeter] === meter)
    }

    @Test
    fun ignoresCachedFailedAndRepairPages() {
        val meter = ComicDownloadMeter()
        // 本地缓存页直接跳过、失败页提前返回，均不会调用采样。
        assertNull(meter.estimate(totalPages = 5, savedPages = 2))
        meter.recordPage(elapsedNanos = 600_000_000L, byteCount = 300L)
        // 单页样本不足，不产生估算。
        assertNull(meter.estimate(totalPages = 5, savedPages = 3))
        // 续传后第二张真正下载的新页才达到最小样本。
        meter.recordPage(elapsedNanos = 500_000_000L, byteCount = 200L)
        val estimate = meter.estimate(totalPages = 5, savedPages = 4)
        assertNotNull(estimate)
        assertEquals(454L, estimate!!.bytesPerSecond)
        // 平均每页 0.55 秒，剩余 1 页向上取整为 1 秒。
        assertEquals(1L, estimate.remainingSeconds)
    }

    @Test
    fun requiresTwoPagesOneSecondAndRemainingPages() {
        val onePage = ComicDownloadMeter()
        onePage.recordPage(2_000_000_000L, 1_000L)
        assertNull(onePage.estimate(totalPages = 3, savedPages = 1))

        val tooFast = ComicDownloadMeter()
        tooFast.recordPage(400_000_000L, 100L)
        tooFast.recordPage(400_000_000L, 100L)
        assertNull(tooFast.estimate(totalPages = 4, savedPages = 2))

        val noRemaining = ComicDownloadMeter()
        noRemaining.recordPage(500_000_000L, 100L)
        noRemaining.recordPage(500_000_000L, 100L)
        assertNull(noRemaining.estimate(totalPages = 2, savedPages = 2))
    }

    @Test
    fun estimatesRemainingSecondsFromAveragePageDuration() {
        val meter = ComicDownloadMeter()
        meter.recordPage(1_000_000_000L, 1_024L)
        meter.recordPage(2_000_000_000L, 2_048L)
        // 累计 3 秒 / 2 页 = 1.5 秒每页，剩余 3 页 -> 4.5 秒向上取整为 5 秒。
        val estimate = requireNotNull(meter.estimate(totalPages = 5, savedPages = 2))
        assertEquals(1_024L, estimate.bytesPerSecond)
        assertEquals(5L, estimate.remainingSeconds)
    }

    @Test
    fun guardsZeroAndOverflow() {
        val invalid = ComicDownloadMeter()
        invalid.recordPage(0L, 0L)
        invalid.recordPage(-5L, -1L)
        assertNull(invalid.estimate(totalPages = 2, savedPages = 0))
        // 无效样本不计数：补一张有效页仍不足两页。
        invalid.recordPage(1_000_000_000L, 100L)
        assertNull(invalid.estimate(totalPages = 2, savedPages = 0))

        assertNull(averageBytesPerSecond(0L, 1L))
        assertNull(averageBytesPerSecond(1L, 0L))
        assertNull(estimateRemainingSeconds(0L, 2, 1))
        assertNull(estimateRemainingSeconds(1_000_000_000L, 0, 1))
        assertNull(estimateRemainingSeconds(1_000_000_000L, 2, 0))

        assertEquals(Long.MAX_VALUE, averageBytesPerSecond(Long.MAX_VALUE, 1L))
        assertEquals(Long.MAX_VALUE, estimateRemainingSeconds(Long.MAX_VALUE, 1, Int.MAX_VALUE))

        val huge = ComicDownloadMeter()
        huge.recordPage(Long.MAX_VALUE, Long.MAX_VALUE)
        huge.recordPage(Long.MAX_VALUE, Long.MAX_VALUE)
        val estimate = huge.estimate(totalPages = Int.MAX_VALUE, savedPages = 0)
        assertNotNull(estimate)
        assertTrue(estimate!!.bytesPerSecond > 0L)
        assertTrue(estimate.remainingSeconds > 0L)
    }

    @Test
    fun doubleEstimateKeepsTruncationCeilingAndSaturation() {
        // 吞吐截断小数，极慢速度保底 1 B/s；剩余时间向上取整且极大值饱和。
        assertEquals(454L, averageBytesPerSecond(500L, 1_100_000_000L))
        assertEquals(1L, averageBytesPerSecond(1L, Long.MAX_VALUE))
        assertEquals(1L, estimateRemainingSeconds(1L, 1, 1))
        assertEquals(2L, estimateRemainingSeconds(1_000_000_001L, 1, 1))
        assertEquals(Long.MAX_VALUE, estimateRemainingSeconds(Long.MAX_VALUE, 2, Int.MAX_VALUE))
    }
}
