package com.crow.mangax.tools.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadDeleteTest {
    @Test fun deleteWaitsForWriterAndRejectsConcurrentEnqueue() =
        runBlocking {
            val kind = DownloadKind.COMIC
            val book = "delete-test"
            val key = DownloadQueue.comicKey(book, "1")
            val item = DownloadQueueItem(key, kind, book, book, "1", "1", DownloadStatus.QUEUED)
            val started = CompletableDeferred<Unit>()
            val ended = CompletableDeferred<Unit>()
            try {
                DownloadQueue.enqueue(item) {
                    try {
                        started.complete(Unit)
                        awaitCancellation()
                    } finally {
                        ended.complete(Unit)
                    }
                }
                withTimeout(5000) {
                    started.await()
                    assertTrue(
                        DownloadQueue.deleteBook(kind, book) {
                            assertTrue(ended.isCompleted)
                            DownloadQueue.enqueue(item) { null }
                            assertFalse(DownloadQueue.items.value.containsKey(key))
                            true
                        },
                    )
                }
            } finally {
                DownloadQueue.cancel(key)
            }
        }
}
