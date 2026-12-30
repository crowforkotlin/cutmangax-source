package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueueNetworkRecoveryTest {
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

        override fun read(): PersistedDownloadQueue? = snapshot

        override fun write(snapshot: PersistedDownloadQueue) {
            this.snapshot = snapshot
        }
    }

    private class FakeDownloads {
        private val _started = MutableStateFlow<List<String>>(emptyList())
        val started: List<String> get() = _started.value
        private val _cancelled = MutableStateFlow<List<String>>(emptyList())
        val cancelled: List<String> get() = _cancelled.value
        private val active = AtomicInteger()
        private val maxActive = AtomicInteger()
        private val eventLock = Any()

        val peakActive: Int get() = maxActive.get()

        suspend fun awaitStarted(
            name: String,
            count: Int = 1,
        ) {
            withTimeout(5_000) {
                _started.first { list -> list.count { it == name } >= count }
            }
        }

        suspend fun awaitCancelled(name: String) {
            withTimeout(5_000) {
                _cancelled.first { list -> list.contains(name) }
            }
        }

        private fun markEntered(name: String) {
            recordActive(active.incrementAndGet())
            synchronized(eventLock) {
                _started.value = _started.value + name
            }
        }

        private fun markCancelled(name: String) {
            synchronized(eventLock) {
                _cancelled.value = _cancelled.value + name
            }
        }

        private fun recordActive(current: Int) {
            var previous = maxActive.get()
            while (current > previous && !maxActive.compareAndSet(previous, current)) {
                previous = maxActive.get()
            }
        }

        fun executor(
            name: String,
            gate: CompletableDeferred<Unit>,
        ): DownloadExecutor =
            { _ ->
                markEntered(name)
                try {
                    gate.await()
                    null
                } catch (error: CancellationException) {
                    markCancelled(name)
                    throw error
                } finally {
                    active.decrementAndGet()
                }
            }
    }

    private fun restore(store: MemoryQueueStore) {
        DownloadQueue.restore(
            queueStore = store,
            isCompleteOnDisk = { false },
        )
    }

    private fun item(
        bookKey: String,
        chapterId: String,
        enqueuedAt: Long,
        priority: Boolean = false,
    ): DownloadQueueItem =
        DownloadQueueItem(
            key = DownloadQueue.comicKey(bookKey, chapterId),
            kind = DownloadKind.COMIC,
            bookKey = bookKey,
            bookName = bookKey,
            itemId = chapterId,
            itemName = chapterId,
            status = DownloadStatus.QUEUED,
            enqueuedAt = enqueuedAt,
            pathword = bookKey,
            priority = priority,
        )

    private suspend fun awaitItem(
        key: String,
        status: DownloadStatus,
    ): DownloadQueueItem =
        withTimeout(5_000) {
            DownloadQueue.items
                .first { items ->
                    val current = items[key]
                    current != null && current.status == status
                }.getValue(key)
        }

    @Test
    fun recoveryPrioritizesOneTaskWithinWindowThenRestoresFifoConcurrency(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L, priority = true)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))
            assertTrue(downloads.started.isEmpty())

            DownloadQueue.setNetworkWait(null)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(listOf("c"), downloads.started)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[a.key]?.status)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)

            // 契约要求 priority 先执行，同级按 enqueuedAt 升序，因此 c 后应启动 a。
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertEquals(listOf("c", "a"), downloads.started)
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)

            gateC.complete(Unit)
            awaitItem(c.key, DownloadStatus.COMPLETED)
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("b")
            assertEquals(listOf("c", "a", "b"), downloads.started)
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateA.complete(Unit)
            gateB.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            awaitItem(b.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun windowExpiryRestoresTwoConcurrentSlots(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))

            DownloadQueue.setNetworkWait(null)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertEquals(listOf("a"), downloads.started)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)

            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("b")
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)

            gateA.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(setOf("a", "b", "c"), downloads.started.toSet())
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun rapidCompletionWithinWindowDoesNotDispatchConsecutiveTask(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))

            DownloadQueue.setNetworkWait(null)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            gateA.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)

            assertEquals(listOf("a"), downloads.started)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)

            downloads.awaitStarted("b")
            downloads.awaitStarted("c")
            awaitItem(b.key, DownloadStatus.RUNNING)
            awaitItem(c.key, DownloadStatus.RUNNING)
            assertEquals(setOf("a", "b", "c"), downloads.started.toSet())
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun repeatedOfflineCyclesKeepOnlyLatestWindow(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))

            DownloadQueue.setNetworkWait(null)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            downloads.awaitCancelled("a")
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[a.key]?.status)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[a.key]?.waitFor)

            DownloadQueue.setNetworkWait(null)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a", count = 2)
            gateA.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            assertEquals(listOf("a", "a"), downloads.started)

            downloads.awaitStarted("b")
            downloads.awaitStarted("c")
            awaitItem(b.key, DownloadStatus.RUNNING)
            awaitItem(c.key, DownloadStatus.RUNNING)
            assertEquals(2, downloads.started.count { it == "a" })
            assertEquals(1, downloads.started.count { it == "b" })
            assertEquals(1, downloads.started.count { it == "c" })
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun pauseCancelAndResumeWithinWindowDoNotReviveRemovedTask(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))

            DownloadQueue.setNetworkWait(null)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")

            DownloadQueue.pause(a.key)
            downloads.awaitCancelled("a")
            awaitItem(a.key, DownloadStatus.PAUSED)
            assertEquals(listOf("a"), downloads.started)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)

            DownloadQueue.cancel(b.key)
            assertFalse(DownloadQueue.items.value.containsKey(b.key))

            DownloadQueue.resume(a.key)
            awaitItem(a.key, DownloadStatus.QUEUED)
            assertEquals(listOf("a"), downloads.started)

            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a", count = 2)
            downloads.awaitStarted("c")
            awaitItem(c.key, DownloadStatus.RUNNING)
            assertEquals(2, downloads.started.count { it == "a" })
            assertEquals(1, downloads.started.count { it == "c" })
            assertFalse(downloads.started.contains("b"))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateA.complete(Unit)
            gateC.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun recoveryWithoutWaitingTasksDoesNotThrottleLaterEnqueues(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            DownloadQueue.setNetworkWait(null)

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("b")
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)

            gateA.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(setOf("a", "b", "c"), downloads.started.toSet())
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }
}
