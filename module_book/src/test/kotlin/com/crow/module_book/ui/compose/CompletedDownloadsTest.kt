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
        assertTrue(completedDownloads(listOf(running, running.copy(saved = 3))).isEmpty())
    }

    @Test fun sameCountCanRepresentNewDownloads() {
        val before = completedDownloads(listOf(task))
        val replacement = task.copy(key = "comic:2")
        assertTrue(completedDownloads(listOf(replacement)).any { it !in before })
        assertTrue(completedDownloads(listOf(task.copy(enqueuedAt = 11L))).any { it !in before })
    }

    @Test fun orderAndDuplicatesDoNotMatter() {
        val other = task.copy(key = "comic:2")
        assertEquals(completedDownloads(listOf(task, other)), completedDownloads(listOf(other, task, task)))
    }
}
