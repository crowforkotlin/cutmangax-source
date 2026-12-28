package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadEnqueueFeedbackTest {
    @Test
    fun summarizeKeepsNoneSelectedDistinctFromSuccess() {
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.NONE_SELECTED),
            summarizeDownloadEnqueue(selectedCount = 0, addedCount = 0),
        )
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.NOTHING_ADDED, skipped = 2),
            summarizeDownloadEnqueue(selectedCount = 2, addedCount = 0),
        )
    }

    @Test
    fun summarizeReportsActualAddedAndSkippedCounts() {
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.ADDED, added = 2),
            summarizeDownloadEnqueue(selectedCount = 2, addedCount = 2),
        )
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.PARTIAL, added = 1, skipped = 2),
            summarizeDownloadEnqueue(selectedCount = 3, addedCount = 1),
        )
    }

    @Test
    fun summarizeCountsPrefilteredDuplicatesAsSkipped() {
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.PARTIAL, added = 1, skipped = 3),
            summarizeDownloadEnqueue(selectedCount = 4, addedCount = 1),
        )
        assertEquals(
            DownloadEnqueueSummary(DownloadEnqueueOutcome.NOTHING_ADDED, skipped = 3),
            summarizeDownloadEnqueue(selectedCount = 3, addedCount = 0),
        )
    }
}
