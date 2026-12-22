package com.crow.mangax.tools.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

class QueueIsolationTest {
    private val item =
        DownloadQueueItem(
            key = "chapter",
            kind = DownloadKind.COMIC,
            bookKey = "book",
            bookName = "Book",
            itemId = "1",
            itemName = "One",
            status = DownloadStatus.QUEUED,
        )

    @After fun reset() = DownloadQueue.resetForTest()

    @Test fun accountsHaveSeparateFilesAndLegacyQueueIsNotClaimed() {
        val dir = Files.createTempDirectory("queue-accounts").toFile()
        try {
            val first = File(dir, queueFileName("reader/one"))
            val legacy = File(dir, "download_queue.json")
            legacy.writeText("untouched")
            val store = FileDownloadQueueStore(first)
            store.write(PersistedDownloadQueue(items = listOf(item)))
            store.write(PersistedDownloadQueue(true, listOf(item)))
            assertTrue(store.read()!!.isPausedAll)
            assertEquals(dir, first.parentFile)
            for (account in listOf("", "reader/two")) {
                assertNull(FileDownloadQueueStore(File(dir, queueFileName(account))).read())
            }
            assertEquals("untouched", legacy.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun switchingAccountsStopsWorkersAndRestoresOnlyTheirOwnersQueue() =
        runBlocking {
            val dir = Files.createTempDirectory("queue-switch").toFile()
            try {
                val started = CompletableDeferred<Unit>()
                val stopped = CompletableDeferred<Unit>()
                DownloadQueue.bindDirectory(dir, { false }, { null }) { "alpha" }
                DownloadQueue.flushPersistenceForTest()
                DownloadQueue.enqueue(item) { report ->
                    try {
                        report(2, 10, null)
                        started.complete(Unit)
                        kotlinx.coroutines.awaitCancellation()
                    } finally {
                        stopped.complete(Unit)
                    }
                }
                withTimeout(5000) { started.await() }
                DownloadQueue.switchAccount("beta")
                withTimeout(5000) { stopped.await() }
                DownloadQueue.flushPersistenceForTest()
                assertTrue(DownloadQueue.items.value.isEmpty())
                DownloadQueue.pauseAll()
                DownloadQueue.switchAccount("alpha")
                DownloadQueue.flushPersistenceForTest()
                assertFalse(DownloadQueue.isPausedAll.value)
                assertEquals(
                    2,
                    DownloadQueue.items.value
                        .getValue(item.key)
                        .saved,
                )
                DownloadQueue.switchAccount("beta")
                DownloadQueue.flushPersistenceForTest()
                assertTrue(DownloadQueue.items.value.isEmpty())
                assertTrue(DownloadQueue.isPausedAll.value)
            } finally {
                DownloadQueue.resetForTest()
                dir.deleteRecursively()
            }
            Unit
        }

    @Test fun interruptedReplacementRecoversBackup() {
        val dir = Files.createTempDirectory("queue-backup").toFile()
        try {
            val file = File(dir, "queue.json")
            val store = FileDownloadQueueStore(file)
            store.write(PersistedDownloadQueue(items = listOf(item)))
            assertTrue(file.renameTo(File(file.path + ".bak")))
            assertEquals(item, store.read()!!.items.single())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun burstOfProgressIsCoalescedAndPauseSavesLatest() =
        runBlocking {
            val writes = CopyOnWriteArrayList<PersistedDownloadQueue>()
            DownloadQueue.restore(
                object : DownloadQueueStore {
                    override fun read(): PersistedDownloadQueue? = null

                    override fun write(snapshot: PersistedDownloadQueue) {
                        writes.add(snapshot)
                    }
                },
            )
            val reported = CompletableDeferred<Unit>()
            DownloadQueue.enqueue(item) { report ->
                repeat(100) { report(it + 1, 200, null) }
                reported.complete(Unit)
                kotlinx.coroutines.awaitCancellation()
            }
            withTimeout(5000) { reported.await() }
            DownloadQueue.pause(item.key)
            DownloadQueue.flushPersistenceForTest()
            val paused = writes.last().items.single()
            assertEquals(DownloadStatus.PAUSED, paused.status)
            assertEquals(100, paused.saved)
            assertTrue(writes.size < 10)
        }
}
