package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompletedDownloadsTest {
    private val task =
        DownloadQueueItem(
            key = "comic:1",
            kind = DownloadKind.COMIC,
            bookKey = "book",
            bookName = "Book",
            itemId = "1",
            itemName = "First",
            status = DownloadStatus.COMPLETED,
            enqueuedAt = 10L,
        )

    @Test fun progressChangesDoNotInvalidateCatalog() {
        val running = task.copy(status = DownloadStatus.RUNNING)
        assertTrue(summarizeDownloadQueue(listOf(running, running.copy(saved = 3))).completed.isEmpty())
    }

    @Test fun sameCountCanRepresentNewDownloads() {
        val before = summarizeDownloadQueue(listOf(task)).completed
        val replacement = task.copy(key = "comic:2")
        assertTrue(summarizeDownloadQueue(listOf(replacement)).completed.any { it !in before })
        assertTrue(summarizeDownloadQueue(listOf(task.copy(enqueuedAt = 11L))).completed.any { it !in before })
    }

    @Test fun orderAndDuplicatesDoNotMatter() {
        val other = task.copy(key = "comic:2")
        assertEquals(summarizeDownloadQueue(listOf(task, other)).completed, summarizeDownloadQueue(listOf(other, task, task)).completed)
    }

    @Test fun summaryCountsEachStatusAndTracksCompletedIdentity() {
        val items =
            listOf(
                task,
                task.copy(key = "queued", status = DownloadStatus.QUEUED),
                task.copy(key = "running", status = DownloadStatus.RUNNING),
                task.copy(key = "paused", status = DownloadStatus.PAUSED),
                task.copy(key = "failed", status = DownloadStatus.FAILED),
            )
        val summary = summarizeDownloadQueue(items)
        assertEquals(2, summary.active)
        assertEquals(1, summary.paused)
        assertEquals(1, summary.failed)
        assertEquals(setOf(task.key to task.enqueuedAt), summary.completed)
        assertEquals(summary, summarizeDownloadQueue(items.reversed()))
    }

    @Test fun summaryIgnoresProgressButTracksCompletion() {
        val running = task.copy(status = DownloadStatus.RUNNING)
        assertEquals(summarizeDownloadQueue(listOf(running)), summarizeDownloadQueue(listOf(running.copy(saved = 3))))
        assertEquals(setOf(task.key to task.enqueuedAt), summarizeDownloadQueue(listOf(task)).completed)
    }
}
