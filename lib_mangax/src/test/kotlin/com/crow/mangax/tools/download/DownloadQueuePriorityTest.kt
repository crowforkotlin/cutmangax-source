package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueuePriorityTest {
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

    private class FakeDownloads {
        val started = CopyOnWriteArrayList<String>()
        val cancelled = CopyOnWriteArrayList<String>()
        private val entered = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
        private val active = AtomicInteger()
        private val maxActive = AtomicInteger()

        val peakActive: Int get() = maxActive.get()

        private fun signal(name: String): CompletableDeferred<Unit> = entered.computeIfAbsent(name) { CompletableDeferred<Unit>() }

        suspend fun awaitStarted(name: String) {
            withTimeout(5_000) { signal(name).await() }
        }

        private fun markEntered(name: String) {
            started.add(name)
            recordActive(active.incrementAndGet())
            signal(name).complete(Unit)
        }

        fun executor(
            name: String,
            gate: CompletableDeferred<Unit>,
            cleanup: CompletableDeferred<Unit>? = null,
        ): DownloadExecutor =
            { _ ->
                markEntered(name)
                try {
                    gate.await()
                    null
                } catch (error: CancellationException) {
                    cancelled.add(name)
                    if (cleanup != null) {
                        withContext(NonCancellable) { cleanup.await() }
                    }
                    throw error
                } finally {
                    active.decrementAndGet()
                }
            }

        fun failingExecutor(
            name: String,
            gate: CompletableDeferred<Unit>,
            message: String,
        ): DownloadExecutor =
            { _ ->
                markEntered(name)
                try {
                    gate.await()
                    message
                } finally {
                    active.decrementAndGet()
                }
            }

        private fun recordActive(current: Int) {
            var previous = maxActive.get()
            while (current > previous && !maxActive.compareAndSet(previous, current)) {
                previous = maxActive.get()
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
        enqueuedAt: Long? = null,
    ): DownloadQueueItem =
        withTimeout(5_000) {
            val matched =
                DownloadQueue.items.first { items ->
                    val current = items[key]
                    current != null &&
                        current.status == status &&
                        (enqueuedAt == null || current.enqueuedAt == enqueuedAt)
                }
            matched.getValue(key)
        }

    private fun MemoryQueueStore.persistedItems(): Map<String, DownloadQueueItem> = requireNotNull(snapshot).items.associateBy { it.key }

    @Test
    fun priorityPreemptsWaitingOrderWithoutInterruptingRunning(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val gateD = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)
            val d = item("book", "d", enqueuedAt = 40L, priority = true)

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            awaitItem(a.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            downloads.awaitStarted("b")
            assertEquals(2, downloads.started.size)
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))
            assertTrue(DownloadQueue.enqueue(d, downloads.executor("d", gateD)))

            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[d.key]?.status)

            gateA.complete(Unit)
            awaitItem(d.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("d")
            assertEquals(listOf("d"), downloads.started.drop(2))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)
            assertFalse(downloads.cancelled.contains("a"))
            assertFalse(downloads.cancelled.contains("b"))

            gateB.complete(Unit)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(listOf("d", "c"), downloads.started.drop(2))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateC.complete(Unit)
            gateD.complete(Unit)
            awaitItem(c.key, DownloadStatus.COMPLETED)
            awaitItem(d.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun setPriorityOnlyAffectsMatchingQueuedIdentityAndRevocationReorders(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val gateC = CompletableDeferred<Unit>()
            val gateD = CompletableDeferred<Unit>()
            val gateE = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L)
            val d = item("book", "d", enqueuedAt = 40L)
            val e = item("book", "e", enqueuedAt = 50L)

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            awaitItem(a.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            downloads.awaitStarted("b")
            assertEquals(2, downloads.started.size)
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))
            assertTrue(DownloadQueue.enqueue(d, downloads.executor("d", gateD)))
            assertTrue(DownloadQueue.enqueue(e, downloads.executor("e", gateE)))

            DownloadQueue.setPriority(d.key, d.enqueuedAt - 1L, true)
            DownloadQueue.setPriority(a.key, a.enqueuedAt, true)
            assertFalse(DownloadQueue.items.value[d.key]?.priority ?: true)
            assertFalse(DownloadQueue.items.value[a.key]?.priority ?: true)

            DownloadQueue.setPriority(c.key, c.enqueuedAt, true)
            DownloadQueue.setPriority(d.key, d.enqueuedAt, true)
            DownloadQueue.setPriority(e.key, e.enqueuedAt, true)
            assertTrue(DownloadQueue.items.value[c.key]?.priority ?: false)
            assertTrue(DownloadQueue.items.value[d.key]?.priority ?: false)
            assertTrue(DownloadQueue.items.value[e.key]?.priority ?: false)

            DownloadQueue.setPriority(d.key, d.enqueuedAt, false)
            DownloadQueue.setPriority(c.key, c.enqueuedAt - 1L, false)
            assertFalse(DownloadQueue.items.value[d.key]?.priority ?: true)
            assertTrue(DownloadQueue.items.value[c.key]?.priority ?: false)

            gateA.complete(Unit)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(listOf("c"), downloads.started.drop(2))
            gateB.complete(Unit)
            awaitItem(e.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("e")
            assertEquals(listOf("c", "e"), downloads.started.drop(2))
            gateC.complete(Unit)
            awaitItem(d.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("d")
            assertEquals(listOf("c", "e", "d"), downloads.started.drop(2))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateD.complete(Unit)
            gateE.complete(Unit)
            awaitItem(d.key, DownloadStatus.COMPLETED)
            awaitItem(e.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun dispatchCapsActiveJobsAndRefillsInFifoOrder(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gates = listOf("a", "b", "c", "d", "e").associateWith { CompletableDeferred<Unit>() }
            val items =
                listOf("a", "b", "c", "d", "e").mapIndexed { index, name ->
                    item("book", name, enqueuedAt = index + 1L)
                }

            assertTrue(DownloadQueue.enqueue(items[0], downloads.executor("a", gates.getValue("a"))))
            awaitItem(items[0].key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(items[1], downloads.executor("b", gates.getValue("b"))))
            awaitItem(items[1].key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            downloads.awaitStarted("b")
            assertEquals(2, downloads.started.size)
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            for (index in 2..4) {
                val name = items[index].itemId
                assertTrue(DownloadQueue.enqueue(items[index], downloads.executor(name, gates.getValue(name))))
            }

            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[items[4].key]?.status)

            gates.getValue("a").complete(Unit)
            awaitItem(items[2].key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(listOf("c"), downloads.started.drop(2))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[items[3].key]?.status)

            gates.getValue("b").complete(Unit)
            awaitItem(items[3].key, DownloadStatus.RUNNING)
            downloads.awaitStarted("d")
            assertEquals(listOf("c", "d"), downloads.started.drop(2))

            gates.getValue("c").complete(Unit)
            awaitItem(items[4].key, DownloadStatus.RUNNING)
            downloads.awaitStarted("e")
            assertEquals(listOf("c", "d", "e"), downloads.started.drop(2))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gates.getValue("d").complete(Unit)
            gates.getValue("e").complete(Unit)
            for (entry in items) {
                awaitItem(entry.key, DownloadStatus.COMPLETED)
            }
        }

    @Test
    fun cancelledOldJobCannotDeleteOrMutateReplacement(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val oldGate = CompletableDeferred<Unit>()
            val oldCleanup = CompletableDeferred<Unit>()
            val newGate = CompletableDeferred<Unit>()
            val old = item("book", "same", enqueuedAt = 100L)

            assertTrue(DownloadQueue.enqueue(old, downloads.executor("old", oldGate, oldCleanup)))
            awaitItem(old.key, DownloadStatus.RUNNING)
            DownloadQueue.cancel(old.key)
            withTimeout(5_000) {
                while (!downloads.cancelled.contains("old")) delay(10L)
            }

            val replacement = item("book", "same", enqueuedAt = 200L)
            assertTrue(DownloadQueue.enqueue(replacement, downloads.executor("new", newGate)))
            awaitItem(replacement.key, DownloadStatus.RUNNING, enqueuedAt = 200L)
            DownloadQueue.setPriority(replacement.key, old.enqueuedAt, true)
            DownloadQueue.setPriority(replacement.key, replacement.enqueuedAt, true)
            val running = requireNotNull(DownloadQueue.items.value[replacement.key])
            assertEquals(200L, running.enqueuedAt)
            assertFalse(running.priority)

            oldCleanup.complete(Unit)
            delay(100L)
            val afterOldCleanup = requireNotNull(DownloadQueue.items.value[replacement.key])
            assertEquals(DownloadStatus.RUNNING, afterOldCleanup.status)
            assertEquals(200L, afterOldCleanup.enqueuedAt)
            assertFalse(downloads.cancelled.contains("new"))

            newGate.complete(Unit)
            awaitItem(replacement.key, DownloadStatus.COMPLETED, enqueuedAt = 200L)
            assertEquals(200L, DownloadQueue.items.value[replacement.key]?.enqueuedAt)
        }

    @Test
    fun failedTaskReleasesSlotBeforeSettlementKeepsOwnerIsolated(): Unit =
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

            assertTrue(DownloadQueue.enqueue(a, downloads.failingExecutor("a", gateA, "offline")))
            awaitItem(a.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            downloads.awaitStarted("b")
            assertEquals(2, downloads.started.size)
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))

            gateA.complete(Unit)
            withTimeout(600) {
                awaitItem(c.key, DownloadStatus.RUNNING)
            }
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[a.key]?.status)
            downloads.awaitStarted("c")
            assertEquals(listOf("c"), downloads.started.drop(2))

            val failed = awaitItem(a.key, DownloadStatus.FAILED)
            assertEquals("offline", failed.error)
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun setPriorityPersistsQueuedFlagAndIgnoresInvalidCalls(): Unit =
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

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            awaitItem(a.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            awaitItem(b.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gateC)))
            DownloadQueue.flushPersistenceForTest()
            val writesBefore = store.writes.get()

            DownloadQueue.setPriority(c.key, c.enqueuedAt - 1L, true)
            DownloadQueue.setPriority(a.key, a.enqueuedAt, true)
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore, store.writes.get())
            assertFalse(DownloadQueue.items.value[c.key]?.priority ?: true)
            assertFalse(DownloadQueue.items.value[a.key]?.priority ?: true)

            DownloadQueue.setPriority(c.key, c.enqueuedAt, true)
            DownloadQueue.flushPersistenceForTest()
            assertTrue(DownloadQueue.items.value[c.key]?.priority ?: false)
            assertTrue(store.persistedItems()[c.key]?.priority ?: false)
            assertFalse(store.persistedItems()[a.key]?.priority ?: true)

            DownloadQueue.setPriority(c.key, c.enqueuedAt - 1L, false)
            DownloadQueue.flushPersistenceForTest()
            assertTrue(DownloadQueue.items.value[c.key]?.priority ?: false)
            assertTrue(store.persistedItems()[c.key]?.priority ?: false)

            gateA.complete(Unit)
            gateB.complete(Unit)
            gateC.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun legacyPersistedQueueDefaultsPriorityToFalseAndRoundTrips() {
        val root = Files.createTempDirectory("download-queue-priority").toFile()
        try {
            val file = File(root, "queue.json")
            val key = DownloadQueue.comicKey("legacy-book", "legacy-chapter")
            val legacy =
                """
                {
                  "isPausedAll": false,
                  "items": [
                    {
                      "key": "$key",
                      "kind": "COMIC",
                      "bookKey": "legacy-book",
                      "bookName": "Legacy",
                      "itemId": "legacy-chapter",
                      "itemName": "Chapter 1",
                      "status": "PAUSED",
                      "saved": 2,
                      "total": 9,
                      "enqueuedAt": 7,
                      "pathword": "legacy"
                    }
                  ]
                }
                """.trimIndent()
            file.writeText(legacy, Charsets.UTF_8)
            val store = FileDownloadQueueStore(file)
            val restored = requireNotNull(store.read()).items.single()
            assertEquals(7L, restored.enqueuedAt)
            assertEquals(2, restored.saved)
            assertEquals(9, restored.total)
            assertFalse(restored.priority)

            store.write(PersistedDownloadQueue(items = listOf(restored.copy(priority = true))))
            val reread = requireNotNull(store.read()).items.single()
            assertTrue(reread.priority)
            assertEquals(restored.copy(priority = true), reread)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun wifiWaitKeepsTasksQueuedUntilSingleTaskMobileAllowance(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gateA = CompletableDeferred<Unit>()
            val gateB = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            DownloadQueue.setNetworkWait(DownloadWait.WIFI)

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gateA)))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gateB)))
            assertTrue(downloads.started.isEmpty())
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[a.key]?.status)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[a.key]?.waitFor)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[b.key]?.waitFor)

            DownloadQueue.allowMobileOnce(a.key)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertEquals(listOf("a"), downloads.started.toList())
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[b.key]?.status)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[b.key]?.waitFor)

            gateA.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
            assertEquals(listOf("a"), downloads.started.toList())

            DownloadQueue.allowMobileOnce(b.key)
            awaitItem(b.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("b")
            assertEquals(listOf("a", "b"), downloads.started.toList())
            assertEquals(1, downloads.peakActive)

            gateB.complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun alreadyDispatchedTasksAreNotPreemptedByLaterPriority(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gates = listOf("a", "b", "c").associateWith { CompletableDeferred<Unit>() }
            val a = item("book", "a", enqueuedAt = 10L)
            val b = item("book", "b", enqueuedAt = 20L)
            val c = item("book", "c", enqueuedAt = 30L, priority = true)

            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gates.getValue("a"))))
            assertTrue(DownloadQueue.enqueue(b, downloads.executor("b", gates.getValue("b"))))
            assertTrue(DownloadQueue.enqueue(c, downloads.executor("c", gates.getValue("c"))))
            downloads.awaitStarted("a")
            downloads.awaitStarted("b")
            assertEquals(setOf("a", "b"), downloads.started.toSet())
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[c.key]?.status)
            assertTrue(downloads.cancelled.isEmpty())

            gates.getValue("a").complete(Unit)
            awaitItem(c.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("c")
            assertEquals(listOf("c"), downloads.started.drop(2))
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[b.key]?.status)
            assertFalse(downloads.cancelled.contains("b"))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)

            gates.getValue("b").complete(Unit)
            gates.getValue("c").complete(Unit)
            awaitItem(b.key, DownloadStatus.COMPLETED)
            awaitItem(c.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun sameTimestampTieKeepsEnqueueMapOrderInsteadOfKeyOrder(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gates = listOf("p", "q", "z", "a").associateWith { CompletableDeferred<Unit>() }
            val p = item("book", "p", enqueuedAt = 1L)
            val q = item("book", "q", enqueuedAt = 2L)
            val z = item("book", "z", enqueuedAt = 100L)
            val a = item("book", "a", enqueuedAt = 100L)

            assertTrue(DownloadQueue.enqueue(p, downloads.executor("p", gates.getValue("p"))))
            awaitItem(p.key, DownloadStatus.RUNNING)
            assertTrue(DownloadQueue.enqueue(q, downloads.executor("q", gates.getValue("q"))))
            awaitItem(q.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("p")
            downloads.awaitStarted("q")
            assertEquals(setOf("p", "q"), downloads.started.toSet())

            assertTrue(DownloadQueue.enqueue(z, downloads.executor("z", gates.getValue("z"))))
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gates.getValue("a"))))
            gates.getValue("p").complete(Unit)
            awaitItem(z.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("z")
            assertEquals(listOf("z"), downloads.started.drop(2))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[a.key]?.status)

            gates.getValue("q").complete(Unit)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertEquals(listOf("z", "a"), downloads.started.drop(2))
            assertEquals(DownloadQueue.MAX_CONCURRENCY, downloads.peakActive)
            assertFalse(downloads.cancelled.contains("p"))
            assertFalse(downloads.cancelled.contains("q"))

            gates.getValue("z").complete(Unit)
            gates.getValue("a").complete(Unit)
            awaitItem(z.key, DownloadStatus.COMPLETED)
            awaitItem(a.key, DownloadStatus.COMPLETED)
        }

    @Test
    fun batchResumeKeepsWifiWaitUntilSingleAllowance(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val downloads = FakeDownloads()
            val gate = CompletableDeferred<Unit>()
            val a = item("book", "a", enqueuedAt = 10L)

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            assertTrue(DownloadQueue.enqueue(a, downloads.executor("a", gate)))
            DownloadQueue.pause(a.key)
            assertTrue(DownloadQueue.items.value[a.key]?.waitFor == null)
            assertTrue(downloads.started.isEmpty())

            val changed =
                DownloadQueue.batchAction(
                    DownloadBatchAction.RESUME,
                    mapOf(a.key to a.enqueuedAt),
                    DownloadQueue.generation,
                )
            assertEquals(1, changed)
            val resumed = requireNotNull(DownloadQueue.items.value[a.key])
            assertEquals(DownloadStatus.QUEUED, resumed.status)
            assertEquals(DownloadWait.WIFI, resumed.waitFor)
            assertTrue(downloads.started.isEmpty())

            DownloadQueue.allowMobileOnce(a.key)
            awaitItem(a.key, DownloadStatus.RUNNING)
            downloads.awaitStarted("a")
            assertEquals(listOf("a"), downloads.started.toList())

            gate.complete(Unit)
            awaitItem(a.key, DownloadStatus.COMPLETED)
        }
}
