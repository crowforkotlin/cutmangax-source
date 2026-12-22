package com.crow.mangax.tools.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DownloadQueuePersistenceTest {
    @After
    fun tearDown() {
        DownloadQueue.resetForTest()
    }

    @Test
    fun restoreResumesInterruptedTasksAndPreservesPausedAndFailedItems() =
        runBlocking {
            val tempDir = Files.createTempDirectory("cmx-queue-test").toFile()
            try {
                val file = File(tempDir, "download_queue.json")
                val store = FileDownloadQueueStore(file)

                val doneOnDisk =
                    DownloadQueueItem(
                        key = DownloadQueue.comicKey("b1", "c0"),
                        kind = DownloadKind.COMIC,
                        bookKey = "b1",
                        bookName = "Book 1",
                        itemId = "c0",
                        itemName = "Ch 0",
                        status = DownloadStatus.RUNNING,
                        saved = 5,
                        total = 10,
                        pathword = "book-1",
                        enqueuedAt = 1L,
                    )
                val interrupted =
                    DownloadQueueItem(
                        key = DownloadQueue.comicKey("b1", "c1"),
                        kind = DownloadKind.COMIC,
                        bookKey = "b1",
                        bookName = "Book 1",
                        itemId = "c1",
                        itemName = "Ch 1",
                        status = DownloadStatus.RUNNING,
                        saved = 3,
                        total = 12,
                        pathword = "book-1",
                        group = "default",
                        chapterIndex = 1,
                        previous = "c0",
                        next = "c2",
                        enqueuedAt = 2L,
                    )
                val paused =
                    DownloadQueueItem(
                        key = DownloadQueue.novelKey("novel-1", "v1"),
                        kind = DownloadKind.NOVEL,
                        bookKey = "novel-1",
                        bookName = "Novel 1",
                        itemId = "v1",
                        itemName = "Vol 1",
                        status = DownloadStatus.PAUSED,
                        saved = 30,
                        total = 100,
                        pathword = "novel-1",
                        enqueuedAt = 3L,
                    )
                val failed =
                    DownloadQueueItem(
                        key = DownloadQueue.comicKey("b1", "c2"),
                        kind = DownloadKind.COMIC,
                        bookKey = "b1",
                        bookName = "Book 1",
                        itemId = "c2",
                        itemName = "Ch 2",
                        status = DownloadStatus.FAILED,
                        error = "network timeout",
                        pathword = "book-1",
                        enqueuedAt = 4L,
                    )

                store.write(
                    PersistedDownloadQueue(
                        isPausedAll = false,
                        items = listOf(doneOnDisk, interrupted, paused, failed),
                    ),
                )

                val finishedAuto = CompletableDeferred<DownloadQueueItem>()
                val finishedResumed = CompletableDeferred<String>()
                val finishedRetried = CompletableDeferred<String>()

                DownloadQueue.restore(
                    queueStore = store,
                    isCompleteOnDisk = { it.key == doneOnDisk.key },
                    executorFactory = { item ->
                        when (item.key) {
                            interrupted.key -> { report ->
                                report(12, 12, 1f)
                                finishedAuto.complete(item)
                                null
                            }
                            paused.key -> { report ->
                                report(100, 100, 1f)
                                finishedResumed.complete(item.pathword)
                                null
                            }
                            failed.key -> { report ->
                                report(8, 8, 1f)
                                finishedRetried.complete(item.key)
                                null
                            }
                            else -> null
                        }
                    },
                )

                withTimeout(5_000) {
                    val autoItem = finishedAuto.await()
                    assertEquals("book-1", autoItem.pathword)
                    assertEquals("c0", autoItem.previous)
                    assertEquals("c2", autoItem.next)
                    DownloadQueue.items.first { it[interrupted.key]?.status == DownloadStatus.COMPLETED }
                }

                val snapshotAfterAuto = DownloadQueue.items.value
                assertFalse(snapshotAfterAuto.containsKey(doneOnDisk.key))
                assertEquals(DownloadStatus.PAUSED, snapshotAfterAuto[paused.key]?.status)
                assertEquals(DownloadStatus.FAILED, snapshotAfterAuto[failed.key]?.status)
                assertEquals("network timeout", snapshotAfterAuto[failed.key]?.error)

                DownloadQueue.flushPersistenceForTest()
                val persistedMid = store.read()
                assertNotNull(persistedMid)
                assertEquals(listOf(paused.key, failed.key), persistedMid?.items?.map { it.key })

                DownloadQueue.resume(paused.key)
                DownloadQueue.retry(failed.key)

                withTimeout(5_000) {
                    assertEquals("novel-1", finishedResumed.await())
                    assertEquals(failed.key, finishedRetried.await())
                    DownloadQueue.items.first { items ->
                        items[paused.key]?.status == DownloadStatus.COMPLETED &&
                            items[failed.key]?.status == DownloadStatus.COMPLETED
                    }
                }

                DownloadQueue.flushPersistenceForTest()
                assertNull(store.read())
                assertFalse(file.exists())
            } finally {
                tempDir.deleteRecursively()
            }
        }
}
