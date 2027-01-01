package com.crow.mangax.tools.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueueEnqueueTest {
    @Before
    fun setUp() {
        DownloadQueue.resetForTest()
    }

    @After
    fun tearDown() {
        DownloadQueue.resetForTest()
    }

    private class MemoryQueueStore : DownloadQueueStore {
        @Volatile
        var snapshot: PersistedDownloadQueue? = null

        val writes = AtomicInteger()

        override fun read(): PersistedDownloadQueue? = snapshot

        override fun write(snapshot: PersistedDownloadQueue) {
            this.snapshot = snapshot
            writes.incrementAndGet()
        }
    }

    private fun comicItem(
        bookKey: String,
        chapterId: String,
        saved: Int = 0,
        total: Int = 10,
        status: DownloadStatus = DownloadStatus.QUEUED,
        error: String? = null,
        enqueuedAt: Long = 1L,
    ): DownloadQueueItem =
        DownloadQueueItem(
            key = DownloadQueue.comicKey(bookKey, chapterId),
            kind = DownloadKind.COMIC,
            bookKey = bookKey,
            bookName = bookKey,
            itemId = chapterId,
            itemName = chapterId,
            status = status,
            saved = saved,
            total = total,
            error = error,
            enqueuedAt = enqueuedAt,
            pathword = bookKey,
        )

    @Test
    fun deletionWaitsForMetadataAndRejectsNewWriters() =
        runBlocking {
            DownloadQueue.restore(queueStore = MemoryQueueStore(), isCompleteOnDisk = { false })
            val started = CompletableDeferred<Unit>()
            val stopping = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val unexpectedWriter = CountDownLatch(1)
            DownloadQueue.writeMetadata(DownloadKind.COMIC, "book") {
                try {
                    started.complete(Unit)
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) {
                        stopping.complete(Unit)
                        release.await()
                        stopped.complete(Unit)
                    }
                }
            }
            try {
                withTimeout(5_000) { started.await() }
                val deletion =
                    async(Dispatchers.IO) {
                        DownloadQueue.deleteBook(DownloadKind.COMIC, "book") {
                            assertTrue(stopped.isCompleted)
                            DownloadQueue.writeMetadata(DownloadKind.COMIC, "book") { unexpectedWriter.countDown() }
                            assertFalse(unexpectedWriter.await(200, TimeUnit.MILLISECONDS))
                            true
                        }
                    }
                withTimeout(5_000) { stopping.await() }
                assertFalse(deletion.isCompleted)
                release.complete(Unit)
                assertTrue(withTimeout(5_000) { deletion.await() })
            } finally {
                release.complete(Unit)
            }
        }

    @Test
    fun duplicateEnqueueKeepsPausedProgressAndDoesNotPersistAgain() =
        runBlocking {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val release = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            val firstExecutorRuns = AtomicInteger()
            val firstExecutor: DownloadExecutor = { report ->
                firstExecutorRuns.incrementAndGet()
                report(3, 10, 0.3f)
                started.complete(Unit)
                release.await()
                null
            }
            val item = comicItem("b1", "c1", enqueuedAt = 100L)
            assertTrue(DownloadQueue.enqueue(item, firstExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.RUNNING && it[item.key]?.saved == 3 }
            }
            DownloadQueue.pause(item.key)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.PAUSED }
            }
            DownloadQueue.flushPersistenceForTest()
            val paused = requireNotNull(DownloadQueue.items.value[item.key])
            val writesBefore = store.writes.get()
            val secondExecutorRuns = AtomicInteger()
            val secondExecutor: DownloadExecutor = { _ ->
                secondExecutorRuns.incrementAndGet()
                null
            }
            val duplicate =
                item.copy(
                    saved = 0,
                    total = 99,
                    fraction = 0f,
                    itemName = "duplicate",
                    enqueuedAt = 999L,
                )
            assertFalse(DownloadQueue.enqueue(duplicate, secondExecutor))
            DownloadQueue.flushPersistenceForTest()
            assertEquals(paused, DownloadQueue.items.value[item.key])
            assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value[item.key]?.status)
            assertEquals(3, DownloadQueue.items.value[item.key]?.saved)
            assertEquals(writesBefore, store.writes.get())
            assertEquals(0, secondExecutorRuns.get())

            // 显式恢复仍沿用原执行器与进度。
            DownloadQueue.resume(item.key)
            release.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(2, firstExecutorRuns.get())
        }

    @Test
    fun concurrentDuplicateEnqueueAcceptsOnlyOne() =
        runBlocking {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val item = comicItem("b1", "c1")
            val release = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            val executorRuns = AtomicInteger()
            val executor: DownloadExecutor = { _ ->
                executorRuns.incrementAndGet()
                started.complete(Unit)
                release.await()
                null
            }
            val threads = 8
            val gate = CountDownLatch(1)
            val done = CountDownLatch(threads)
            val accepted = AtomicInteger()
            val pool = Executors.newFixedThreadPool(threads)
            try {
                repeat(threads) { index ->
                    pool.execute {
                        gate.await()
                        try {
                            if (DownloadQueue.enqueue(item.copy(enqueuedAt = item.enqueuedAt + index), executor)) {
                                accepted.incrementAndGet()
                            }
                        } finally {
                            done.countDown()
                        }
                    }
                }
                gate.countDown()
                assertTrue(done.await(5, TimeUnit.SECONDS))
            } finally {
                pool.shutdownNow()
            }
            assertEquals(1, accepted.get())
            withTimeout(5_000) {
                started.await()
            }
            assertEquals(1, executorRuns.get())
            release.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(1, executorRuns.get())
        }

    @Test
    fun failedTaskIsRetainedUntilExplicitRetry() =
        runBlocking {
            val store = MemoryQueueStore()
            val failed =
                comicItem(
                    bookKey = "b1",
                    chapterId = "c2",
                    saved = 4,
                    total = 10,
                    status = DownloadStatus.FAILED,
                    error = "network timeout",
                    enqueuedAt = 50L,
                )
            store.snapshot = PersistedDownloadQueue(isPausedAll = false, items = listOf(failed))
            val retryRuns = AtomicInteger()
            val retryExecutor: DownloadExecutor = { report ->
                retryRuns.incrementAndGet()
                report(10, 10, 1f)
                null
            }
            DownloadQueue.restore(
                queueStore = store,
                isCompleteOnDisk = { false },
                executorFactory = { item -> if (item.key == failed.key) retryExecutor else null },
            )
            DownloadQueue.flushPersistenceForTest()
            val restored = requireNotNull(DownloadQueue.items.value[failed.key])
            assertEquals(DownloadStatus.FAILED, restored.status)
            assertEquals("network timeout", restored.error)
            val writesBefore = store.writes.get()
            val duplicateExecutorRuns = AtomicInteger()
            val duplicateExecutor: DownloadExecutor = { _ ->
                duplicateExecutorRuns.incrementAndGet()
                null
            }
            val duplicate =
                failed.copy(
                    saved = 0,
                    total = 99,
                    error = null,
                    itemName = "duplicate",
                    enqueuedAt = 999L,
                )
            assertFalse(DownloadQueue.enqueue(duplicate, duplicateExecutor))
            DownloadQueue.flushPersistenceForTest()
            assertEquals(restored, DownloadQueue.items.value[failed.key])
            assertEquals(DownloadStatus.FAILED, DownloadQueue.items.value[failed.key]?.status)
            assertEquals("network timeout", DownloadQueue.items.value[failed.key]?.error)
            assertEquals(4, DownloadQueue.items.value[failed.key]?.saved)
            assertEquals(writesBefore, store.writes.get())
            assertEquals(0, duplicateExecutorRuns.get())

            DownloadQueue.retry(failed.key)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[failed.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(1, retryRuns.get())
        }

    @Test
    fun cancelledTaskCanBeEnqueuedAgain() =
        runBlocking<Unit> {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val item = comicItem("b1", "c3")
            val release = CompletableDeferred<Unit>()
            val firstExecutor: DownloadExecutor = { _ ->
                release.await()
                null
            }
            assertTrue(DownloadQueue.enqueue(item, firstExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.RUNNING }
            }
            DownloadQueue.cancel(item.key)
            assertFalse(DownloadQueue.items.value.containsKey(item.key))
            val secondExecutorRuns = AtomicInteger()
            val secondExecutor: DownloadExecutor = { _ ->
                secondExecutorRuns.incrementAndGet()
                null
            }
            assertTrue(DownloadQueue.enqueue(item.copy(enqueuedAt = 200L), secondExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(1, secondExecutorRuns.get())
            release.complete(Unit)
        }

    @Test
    fun differentBooksDoNotBlockEachOther() =
        runBlocking {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val first = comicItem("b1", "c1", enqueuedAt = 1L)
            val second = comicItem("b2", "c1", enqueuedAt = 2L)
            val release = CompletableDeferred<Unit>()
            val firstStarted = CompletableDeferred<Unit>()
            val firstRuns = AtomicInteger()
            val secondRuns = AtomicInteger()
            val firstExecutor: DownloadExecutor = { _ ->
                firstRuns.incrementAndGet()
                firstStarted.complete(Unit)
                release.await()
                null
            }
            val secondExecutor: DownloadExecutor = { _ ->
                secondRuns.incrementAndGet()
                null
            }
            assertTrue(DownloadQueue.enqueue(first, firstExecutor))
            assertTrue(DownloadQueue.enqueue(second, secondExecutor))
            withTimeout(5_000) {
                firstStarted.await()
                DownloadQueue.items.first { it[second.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[first.key]?.status)
            assertEquals(1, firstRuns.get())
            assertEquals(1, secondRuns.get())
            release.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[first.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(DownloadStatus.COMPLETED, DownloadQueue.items.value[second.key]?.status)
        }

    @Test
    fun enqueueIsRejectedWhileBookIsDeleting() =
        runBlocking<Unit> {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val item = comicItem("b1", "c4")
            val executor: DownloadExecutor = { _ -> null }
            val acceptedWhileDeleting = AtomicInteger(-1)
            val deleted =
                DownloadQueue.deleteBook(DownloadKind.COMIC, "b1") {
                    acceptedWhileDeleting.set(if (DownloadQueue.enqueue(item, executor)) 1 else 0)
                    true
                }
            assertTrue(deleted)
            assertEquals(0, acceptedWhileDeleting.get())
            assertFalse(DownloadQueue.items.value.containsKey(item.key))
            assertTrue(DownloadQueue.enqueue(item, executor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[item.key]?.status == DownloadStatus.COMPLETED }
            }
        }

    @Test
    fun comicAndNovelMetersStayIsolatedUnderConcurrency() =
        runBlocking<Unit> {
            val store = MemoryQueueStore()
            DownloadQueue.restore(queueStore = store, isCompleteOnDisk = { false })
            val comic = comicItem("b1", "c1")
            val novel =
                comicItem("n", "v").copy(
                    kind = DownloadKind.NOVEL,
                    key = DownloadQueue.novelKey("n", "v"),
                )
            val gate = CompletableDeferred<Unit>()
            val comicSeen = CompletableDeferred<Pair<ComicDownloadMeter?, NovelDownloadMeter?>>()
            val novelSeen = CompletableDeferred<Pair<ComicDownloadMeter?, NovelDownloadMeter?>>()
            // 两类任务真实并发并共用闸门，先上报再由外部校验上下文计量器与队列快照隔离。
            val comicExecutor: DownloadExecutor = { report ->
                val context = currentCoroutineContext()
                val comicMeter = context[ComicDownloadMeter]
                comicMeter?.recordPage(1_000_000_000L, 1000L)
                comicMeter?.recordPage(1_000_000_000L, 1000L)
                report(2, 10, 0.2f)
                comicSeen.complete(comicMeter to context[NovelDownloadMeter])
                gate.await()
                null
            }
            val novelExecutor: DownloadExecutor = { report ->
                val context = currentCoroutineContext()
                report(30, 100, 0.3f)
                novelSeen.complete(context[ComicDownloadMeter] to context[NovelDownloadMeter])
                gate.await()
                null
            }
            withTimeout(5_000) {
                try {
                    assertTrue(DownloadQueue.enqueue(comic, comicExecutor))
                    assertTrue(DownloadQueue.enqueue(novel, novelExecutor))
                    val (comicMeter, comicOtherMeter) = comicSeen.await()
                    val (novelOtherMeter, novelMeter) = novelSeen.await()
                    assertNotNull(comicMeter)
                    assertNull(comicOtherMeter)
                    assertNull(novelOtherMeter)
                    assertNotNull(novelMeter)
                    DownloadQueue.items.first { it[comic.key]?.saved == 2 }
                    DownloadQueue.items.first { it[novel.key]?.saved == 30 }
                    val comicState = requireNotNull(DownloadQueue.items.value[comic.key])
                    val novelState = requireNotNull(DownloadQueue.items.value[novel.key])
                    assertEquals(DownloadStatus.RUNNING, comicState.status)
                    assertEquals(DownloadStatus.RUNNING, novelState.status)
                    assertEquals(1000L, comicState.averageBytesPerSecond)
                    assertEquals(8L, comicState.estimatedRemainingSeconds)
                    assertNull(novelState.averageBytesPerSecond)
                    assertNull(novelState.estimatedRemainingSeconds)
                    gate.complete(Unit)
                    DownloadQueue.items.first { it[comic.key]?.status == DownloadStatus.COMPLETED }
                    DownloadQueue.items.first { it[novel.key]?.status == DownloadStatus.COMPLETED }
                } finally {
                    // 断言失败或超时时也释放执行器，避免残留任务阻塞队列复位。
                    gate.complete(Unit)
                }
            }
        }
}
