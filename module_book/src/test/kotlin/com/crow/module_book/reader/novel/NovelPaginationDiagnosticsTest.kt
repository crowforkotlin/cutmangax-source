package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPaginationDiagnosticsTest {
    @Test
    fun aggregatesWindowBuildAndChangeEventsWithoutInitialChanges() {
        val stats = NovelPaginationDiagnostics()
        stats.chapterChanged()
        stats.layoutChanged()
        stats.chapterChanged()
        stats.layoutChanged()
        stats.windowLookup(true)
        stats.windowLookup(false)
        stats.buildFinished(20, BuildOutcome.COMPLETE)
        stats.buildFinished(30, BuildOutcome.CANCELLED)
        stats.buildFinished(10, BuildOutcome.FAILED)
        val summary = stats.takeSummary()
        assertEquals(1L, summary.chapters)
        assertEquals(1L, summary.reflows)
        assertEquals(1L, summary.hits)
        assertEquals(1L, summary.misses)
        assertEquals(3L, summary.builds)
        assertEquals(1L, summary.cancelled)
        assertEquals(1L, summary.failed)
        assertEquals(60L, summary.buildNanos)
        assertEquals(30L, summary.maxBuildNanos)
        assertEquals(0L, stats.takeSummary().builds)
    }

    @Test
    fun estimatesMissesUsingRefreshRateAndResetsAfterPause() {
        val stats = NovelPaginationDiagnostics()
        assertFalse(stats.frame(1_000_000_000, 120f))
        assertFalse(stats.frame(1_008_333_333, 120f))
        assertFalse(stats.frame(1_033_333_333, 120f))
        stats.resetFrameBaseline()
        assertFalse(stats.frame(8_000_000_000, 120f))
        val summary = stats.takeSummary()
        assertEquals(2L, summary.frames)
        assertEquals(1L, summary.overBudget)
        assertEquals(2L, summary.estimatedMissed)
        assertEquals(25_000_000L, summary.maxFrameNanos)
        assertTrue(stats.frame(13_000_000_000, 60f))
    }
}
