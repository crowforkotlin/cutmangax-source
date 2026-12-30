package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueueBatchActionTest {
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

    private val completingExecutor: DownloadExecutor = { _ -> null }

    private fun restore(
        store: MemoryQueueStore,
        executorFactory: ((DownloadQueueItem) -> DownloadExecutor?)? = null,
    ) {
        DownloadQueue.restore(
            queueStore = store,
            isCompleteOnDisk = { false },
            executorFactory = executorFactory,
        )
    }

    private fun countingFactory(calls: AtomicInteger): (DownloadQueueItem) -> DownloadExecutor? =
        { _ ->
            calls.incrementAndGet()
            completingExecutor
        }

    private fun item(
        bookKey: String,
        chapterId: String,
        status: DownloadStatus = DownloadStatus.PAUSED,
        enqueuedAt: Long = 1L,
        saved: Int = 0,
        total: Int = 10,
        error: String? = null,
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

    private fun selectionOf(vararg items: DownloadQueueItem): Map<String, Long> = items.associate { it.key to it.enqueuedAt }

    private fun MemoryQueueStore.persistedItems(): Map<String, DownloadQueueItem> = requireNotNull(snapshot).items.associateBy { it.key }

    private fun awaitingExecutor(release: CompletableDeferred<Unit>): DownloadExecutor =
        { _ ->
            release.await()
            null
        }

    @Test
    fun pauseSelectionUpdatesOnlyEligibleSelectedItemsAndPersistsOnce(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val selectedFailed = item("b1", "failed", DownloadStatus.FAILED, enqueuedAt = 80L, error = "boom")
            val unselectedFailed = item("b1", "failed-other", DownloadStatus.FAILED, enqueuedAt = 90L, error = "boom")
            store.snapshot = PersistedDownloadQueue(items = listOf(selectedFailed, unselectedFailed))
            restore(store)

            val selectedCompleted = item("b1", "done", enqueuedAt = 10L)
            assertTrue(DownloadQueue.enqueue(selectedCompleted, completingExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[selectedCompleted.key]?.status == DownloadStatus.COMPLETED }
            }

            val selectedRelease = CompletableDeferred<Unit>()
            val unselectedRelease = CompletableDeferred<Unit>()
            val selectedRunning = item("b1", "running", enqueuedAt = 20L)
            val unselectedRunning = item("b1", "running-other", enqueuedAt = 30L)
            assertTrue(DownloadQueue.enqueue(selectedRunning, awaitingExecutor(selectedRelease)))
            assertTrue(DownloadQueue.enqueue(unselectedRunning, awaitingExecutor(unselectedRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[selectedRunning.key]?.status == DownloadStatus.RUNNING &&
                        it[unselectedRunning.key]?.status == DownloadStatus.RUNNING
                }
            }

            val selectedQueued =
                item(
                    "b1",
                    "queued",
                    DownloadStatus.QUEUED,
                    enqueuedAt = 40L,
                    saved = 3,
                    total = 10,
                )
            val selectedPaused = item("b1", "paused", enqueuedAt = 60L)
            val unselectedPaused = item("b1", "paused-other", enqueuedAt = 70L)
            assertTrue(DownloadQueue.enqueue(selectedQueued, completingExecutor))
            assertTrue(DownloadQueue.enqueue(selectedPaused, completingExecutor))
            assertTrue(DownloadQueue.enqueue(unselectedPaused, completingExecutor))
            DownloadQueue.pause(selectedPaused.key)
            DownloadQueue.pause(unselectedPaused.key)
            DownloadQueue.flushPersistenceForTest()

            val generation = DownloadQueue.generation
            val writesBefore = store.writes.get()
            val before = DownloadQueue.items.value
            val changed =
                DownloadQueue.batchAction(
                    DownloadBatchAction.PAUSE,
                    selectionOf(
                        selectedRunning,
                        selectedQueued,
                        selectedPaused,
                        selectedFailed,
                        selectedCompleted,
                    ),
                    generation,
                )
            assertEquals(2, changed)

            val after = DownloadQueue.items.value
            assertEquals(DownloadStatus.PAUSED, after[selectedRunning.key]?.status)
            assertEquals(DownloadStatus.PAUSED, after[selectedQueued.key]?.status)
            assertEquals(3, after[selectedQueued.key]?.saved)
            assertEquals(10, after[selectedQueued.key]?.total)
            assertSame(before[unselectedRunning.key], after[unselectedRunning.key])
            assertSame(before[unselectedPaused.key], after[unselectedPaused.key])
            assertSame(before[unselectedFailed.key], after[unselectedFailed.key])
            assertSame(before[selectedPaused.key], after[selectedPaused.key])
            assertSame(before[selectedFailed.key], after[selectedFailed.key])
            assertSame(before[selectedCompleted.key], after[selectedCompleted.key])

            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            val persisted = store.persistedItems()
            assertNull(persisted[selectedCompleted.key])
            assertEquals(DownloadStatus.PAUSED, persisted[selectedRunning.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[selectedQueued.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[selectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[selectedFailed.key]?.status)
            assertEquals(DownloadStatus.RUNNING, persisted[unselectedRunning.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[unselectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[unselectedFailed.key]?.status)
            selectedRelease.complete(Unit)
            unselectedRelease.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[unselectedRunning.key]?.status == DownloadStatus.COMPLETED }
            }
            Unit
        }

    @Test
    fun resumeSelectionOnlyResumesSelectedPausedWithExecutor(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val selectedPaused1 = item("b2", "paused-1", enqueuedAt = 1L)
            val selectedPaused2 = item("b2", "paused-2", enqueuedAt = 2L)
            val unselectedPaused = item("b2", "paused-other", enqueuedAt = 3L)
            val selectedFailed =
                item("b2", "failed", DownloadStatus.FAILED, enqueuedAt = 4L, error = "network")
            val unselectedFailed =
                item("b2", "failed-other", DownloadStatus.FAILED, enqueuedAt = 5L, error = "network")
            store.snapshot =
                PersistedDownloadQueue(
                    items =
                        listOf(
                            selectedPaused1,
                            selectedPaused2,
                            unselectedPaused,
                            selectedFailed,
                            unselectedFailed,
                        ),
                )
            val factoryCalls = AtomicInteger()
            restore(store, countingFactory(factoryCalls))
            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            DownloadQueue.flushPersistenceForTest()

            val generation = DownloadQueue.generation
            val writesBefore = store.writes.get()
            val changed =
                DownloadQueue.batchAction(
                    DownloadBatchAction.RESUME,
                    selectionOf(selectedPaused1, selectedPaused2, selectedFailed),
                    generation,
                )
            assertEquals(2, changed)
            assertEquals(2, factoryCalls.get())

            val after = DownloadQueue.items.value
            assertEquals(DownloadStatus.QUEUED, after[selectedPaused1.key]?.status)
            assertEquals(DownloadStatus.QUEUED, after[selectedPaused2.key]?.status)
            assertEquals(DownloadWait.WIFI, after[selectedPaused1.key]?.waitFor)
            assertNull(after[selectedPaused1.key]?.error)
            assertEquals(DownloadStatus.PAUSED, after[unselectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, after[selectedFailed.key]?.status)
            assertEquals(DownloadStatus.FAILED, after[unselectedFailed.key]?.status)

            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            val persisted = store.persistedItems()
            assertEquals(DownloadStatus.QUEUED, persisted[selectedPaused1.key]?.status)
            assertEquals(DownloadStatus.QUEUED, persisted[selectedPaused2.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[unselectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[selectedFailed.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[unselectedFailed.key]?.status)
        }

    @Test
    fun retryFailedSelectionOnlyRetriesSelectedFailedWithExecutor(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val selectedFailed1 =
                item("b3", "failed-1", DownloadStatus.FAILED, enqueuedAt = 1L, error = "e1")
            val selectedFailed2 =
                item("b3", "failed-2", DownloadStatus.FAILED, enqueuedAt = 2L, error = "e2")
            val selectedPaused = item("b3", "paused", enqueuedAt = 3L)
            val unselectedFailed =
                item("b3", "failed-other", DownloadStatus.FAILED, enqueuedAt = 4L, error = "e3")
            val unselectedPaused = item("b3", "paused-other", enqueuedAt = 5L)
            store.snapshot =
                PersistedDownloadQueue(
                    items =
                        listOf(
                            selectedFailed1,
                            selectedFailed2,
                            selectedPaused,
                            unselectedFailed,
                            unselectedPaused,
                        ),
                )
            val factoryCalls = AtomicInteger()
            restore(store, countingFactory(factoryCalls))
            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            DownloadQueue.flushPersistenceForTest()

            val generation = DownloadQueue.generation
            val writesBefore = store.writes.get()
            val changed =
                DownloadQueue.batchAction(
                    DownloadBatchAction.RETRY_FAILED,
                    selectionOf(selectedFailed1, selectedFailed2, selectedPaused),
                    generation,
                )
            assertEquals(2, changed)
            assertEquals(2, factoryCalls.get())

            val after = DownloadQueue.items.value
            assertEquals(DownloadStatus.QUEUED, after[selectedFailed1.key]?.status)
            assertEquals(DownloadStatus.QUEUED, after[selectedFailed2.key]?.status)
            assertNull(after[selectedFailed1.key]?.error)
            assertEquals(DownloadWait.WIFI, after[selectedFailed2.key]?.waitFor)
            assertEquals(DownloadStatus.PAUSED, after[selectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, after[unselectedFailed.key]?.status)
            assertEquals("e3", after[unselectedFailed.key]?.error)
            assertEquals(DownloadStatus.PAUSED, after[unselectedPaused.key]?.status)

            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            val persisted = store.persistedItems()
            assertEquals(DownloadStatus.QUEUED, persisted[selectedFailed1.key]?.status)
            assertEquals(DownloadStatus.QUEUED, persisted[selectedFailed2.key]?.status)
            assertNull(persisted[selectedFailed1.key]?.error)
            assertEquals(DownloadStatus.PAUSED, persisted[selectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[unselectedFailed.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[unselectedPaused.key]?.status)
        }

    @Test
    fun staleGenerationAndReplacedEnqueueAreIgnored(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val key = DownloadQueue.comicKey("b4", "chapter")
            val firstRelease = CompletableDeferred<Unit>()
            val secondRelease = CompletableDeferred<Unit>()
            val first = item("b4", "chapter", DownloadStatus.QUEUED, enqueuedAt = 100L)
            assertTrue(DownloadQueue.enqueue(first, awaitingExecutor(firstRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[key]?.status == DownloadStatus.RUNNING }
            }
            val generation = DownloadQueue.generation
            DownloadQueue.cancel(key)
            DownloadQueue.flushPersistenceForTest()

            val second = item("b4", "chapter", DownloadStatus.QUEUED, enqueuedAt = 200L)
            assertTrue(DownloadQueue.enqueue(second, awaitingExecutor(secondRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[key]?.status == DownloadStatus.RUNNING && it[key]?.enqueuedAt == 200L }
            }
            DownloadQueue.flushPersistenceForTest()
            val writesBefore = store.writes.get()

            assertEquals(
                0,
                DownloadQueue.batchAction(
                    DownloadBatchAction.PAUSE,
                    selectionOf(first),
                    generation,
                ),
            )
            assertEquals(
                0,
                DownloadQueue.batchAction(
                    DownloadBatchAction.PAUSE,
                    selectionOf(second),
                    generation - 1L,
                ),
            )
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore, store.writes.get())
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[key]?.status)

            assertEquals(
                1,
                DownloadQueue.batchAction(
                    DownloadBatchAction.PAUSE,
                    selectionOf(second),
                    generation,
                ),
            )
            assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value[key]?.status)
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            firstRelease.complete(Unit)
            secondRelease.complete(Unit)
            Unit
        }

    @Test
    fun invalidActionsAndMissingExecutorDoNotMutateOrPersist(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val paused = item("b5", "paused", enqueuedAt = 1L)
            val failed = item("b5", "failed", DownloadStatus.FAILED, enqueuedAt = 2L, error = "x")
            store.snapshot = PersistedDownloadQueue(items = listOf(paused, failed))
            restore(store, executorFactory = { null })
            DownloadQueue.flushPersistenceForTest()
            val before = DownloadQueue.items.value
            val generation = DownloadQueue.generation
            val writesBefore = store.writes.get()

            assertEquals(0, DownloadQueue.batchAction(DownloadBatchAction.RESUME, selectionOf(paused), generation))
            assertEquals(
                0,
                DownloadQueue.batchAction(DownloadBatchAction.RETRY_FAILED, selectionOf(failed), generation),
            )
            assertEquals(
                0,
                DownloadQueue.batchAction(
                    DownloadBatchAction.PAUSE,
                    selectionOf(paused, failed),
                    generation,
                ),
            )
            assertEquals(0, DownloadQueue.batchAction(DownloadBatchAction.PAUSE, emptyMap(), generation))
            assertEquals(0, DownloadQueue.batchAction(DownloadBatchAction.PAUSE, mapOf("missing" to 1L), generation))
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore, store.writes.get())
            assertSame(before, DownloadQueue.items.value)
        }

    @Test
    fun accountSwitchInvalidatesSelectionEvenWhenKeyAndEnqueuedAtMatch(): Unit =
        runBlocking {
            val root = Files.createTempDirectory("download-queue-batch").toFile()
            try {
                val paused = item("b6", "chapter", enqueuedAt = 500L)
                val factoryCalls = AtomicInteger()
                DownloadQueue.bindDirectory(
                    root = root,
                    isCompleteOnDisk = { false },
                    factory = countingFactory(factoryCalls),
                    account = { "account-a" },
                )
                DownloadQueue.flushPersistenceForTest()
                val oldGeneration = DownloadQueue.generation
                FileDownloadQueueStore(File(root, queueFileName("account-b"))).write(
                    PersistedDownloadQueue(items = listOf(paused)),
                )
                DownloadQueue.switchAccount("account-b")
                DownloadQueue.flushPersistenceForTest()
                withTimeout(5_000) {
                    DownloadQueue.items.first { it[paused.key]?.status == DownloadStatus.PAUSED }
                }
                DownloadQueue.flushPersistenceForTest()
                val newGeneration = DownloadQueue.generation
                assertTrue(newGeneration != oldGeneration)

                assertEquals(
                    0,
                    DownloadQueue.batchAction(
                        DownloadBatchAction.REMOVE,
                        selectionOf(paused),
                        oldGeneration,
                    ),
                )
                assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value[paused.key]?.status)
                assertEquals(0, factoryCalls.get())

                assertEquals(
                    0,
                    DownloadQueue.batchAction(
                        DownloadBatchAction.RESUME,
                        selectionOf(paused),
                        oldGeneration,
                    ),
                )
                assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value[paused.key]?.status)
                assertEquals(0, factoryCalls.get())

                assertEquals(
                    1,
                    DownloadQueue.batchAction(
                        DownloadBatchAction.RESUME,
                        selectionOf(paused),
                        newGeneration,
                    ),
                )
                withTimeout(5_000) {
                    DownloadQueue.items.first { it[paused.key]?.status == DownloadStatus.COMPLETED }
                }
                assertEquals(1, factoryCalls.get())
                DownloadQueue.flushPersistenceForTest()
            } finally {
                DownloadQueue.resetForTest()
                root.deleteRecursively()
            }
        }

    @Test
    fun removeSelectionOnlyDeletesSelectedUnfinishedAndPersistsOnce(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val selectedFailed =
                item("rm1", "failed", DownloadStatus.FAILED, enqueuedAt = 80L, error = "boom")
            val unselectedFailed =
                item("rm1", "failed-other", DownloadStatus.FAILED, enqueuedAt = 90L, error = "boom")
            val selectedPaused = item("rm1", "paused", enqueuedAt = 60L)
            val unselectedPaused = item("rm1", "paused-other", enqueuedAt = 70L)
            store.snapshot =
                PersistedDownloadQueue(
                    items = listOf(selectedFailed, unselectedFailed, selectedPaused, unselectedPaused),
                )
            restore(store)
            DownloadQueue.flushPersistenceForTest()

            val selectedCompleted = item("rm1", "done", enqueuedAt = 10L)
            assertTrue(DownloadQueue.enqueue(selectedCompleted, completingExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[selectedCompleted.key]?.status == DownloadStatus.COMPLETED }
            }

            val selectedRelease = CompletableDeferred<Unit>()
            val unselectedRelease = CompletableDeferred<Unit>()
            val selectedStarted = CompletableDeferred<Unit>()
            val selectedCancelled = CompletableDeferred<Unit>()
            val selectedRunning = item("rm1", "running", enqueuedAt = 20L)
            val unselectedRunning = item("rm1", "running-other", enqueuedAt = 30L)
            val selectedExecutor: DownloadExecutor = { _ ->
                selectedStarted.complete(Unit)
                try {
                    selectedRelease.await()
                } finally {
                    selectedCancelled.complete(Unit)
                }
                null
            }
            assertTrue(DownloadQueue.enqueue(selectedRunning, selectedExecutor))
            assertTrue(DownloadQueue.enqueue(unselectedRunning, awaitingExecutor(unselectedRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[selectedRunning.key]?.status == DownloadStatus.RUNNING &&
                        it[unselectedRunning.key]?.status == DownloadStatus.RUNNING
                }
                selectedStarted.await()
            }

            val queuedCalls = AtomicInteger()
            val queuedExecutor: DownloadExecutor = { _ ->
                queuedCalls.incrementAndGet()
                null
            }
            val selectedQueued = item("rm1", "queued", enqueuedAt = 40L, saved = 3, total = 10)
            assertTrue(DownloadQueue.enqueue(selectedQueued, queuedExecutor))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[selectedQueued.key]?.status)
            DownloadQueue.flushPersistenceForTest()

            val generation = DownloadQueue.generation
            val writesBefore = store.writes.get()
            val before = DownloadQueue.items.value
            val changed =
                DownloadQueue.batchAction(
                    DownloadBatchAction.REMOVE,
                    selectionOf(
                        selectedRunning,
                        selectedQueued,
                        selectedPaused,
                        selectedFailed,
                        selectedCompleted,
                    ) + ("missing" to 9L),
                    generation,
                )
            assertEquals(4, changed)
            withTimeout(5_000) { selectedCancelled.await() }

            val after = DownloadQueue.items.value
            assertNull(after[selectedRunning.key])
            assertNull(after[selectedQueued.key])
            assertNull(after[selectedPaused.key])
            assertNull(after[selectedFailed.key])
            assertSame(before[selectedCompleted.key], after[selectedCompleted.key])
            assertSame(before[unselectedRunning.key], after[unselectedRunning.key])
            assertSame(before[unselectedPaused.key], after[unselectedPaused.key])
            assertSame(before[unselectedFailed.key], after[unselectedFailed.key])
            assertEquals(0, queuedCalls.get())

            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            val persisted = store.persistedItems()
            assertNull(persisted[selectedRunning.key])
            assertNull(persisted[selectedQueued.key])
            assertNull(persisted[selectedPaused.key])
            assertNull(persisted[selectedFailed.key])
            assertNull(persisted[selectedCompleted.key])
            assertEquals(DownloadStatus.RUNNING, persisted[unselectedRunning.key]?.status)
            assertEquals(DownloadStatus.PAUSED, persisted[unselectedPaused.key]?.status)
            assertEquals(DownloadStatus.FAILED, persisted[unselectedFailed.key]?.status)
            assertEquals("boom", persisted[unselectedFailed.key]?.error)

            selectedRelease.complete(Unit)
            unselectedRelease.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[unselectedRunning.key]?.status == DownloadStatus.COMPLETED }
            }
        }

    @Test
    fun removeKeepsGlobalPauseAndDoesNotResumeOtherTasks(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val selected = item("rm2", "selected", enqueuedAt = 1L)
            val remaining = item("rm2", "remaining", enqueuedAt = 2L)
            store.snapshot = PersistedDownloadQueue(items = listOf(selected, remaining))
            val factoryCalls = AtomicInteger()
            restore(store, countingFactory(factoryCalls))
            DownloadQueue.pauseAll()
            DownloadQueue.flushPersistenceForTest()
            assertTrue(DownloadQueue.isPausedAll.value)
            val writesBefore = store.writes.get()
            val generation = DownloadQueue.generation

            assertEquals(
                1,
                DownloadQueue.batchAction(
                    DownloadBatchAction.REMOVE,
                    selectionOf(selected),
                    generation,
                ),
            )
            assertTrue(DownloadQueue.isPausedAll.value)
            assertNull(DownloadQueue.items.value[selected.key])
            assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value[remaining.key]?.status)
            assertEquals(0, factoryCalls.get())
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBefore + 1, store.writes.get())
            val persisted = requireNotNull(store.snapshot)
            assertTrue(persisted.isPausedAll)
            assertEquals(setOf(remaining.key), persisted.items.map { it.key }.toSet())
            assertEquals(DownloadStatus.PAUSED, persisted.items.single().status)

            assertEquals(
                1,
                DownloadQueue.batchAction(
                    DownloadBatchAction.RESUME,
                    selectionOf(remaining),
                    generation,
                ),
            )
            assertFalse(DownloadQueue.isPausedAll.value)
            assertEquals(1, factoryCalls.get())
            withTimeout(5_000) {
                DownloadQueue.items.first { it[remaining.key]?.status == DownloadStatus.COMPLETED }
            }
        }

    @Test
    fun removeRunningTaskDispatchesUnselectedQueuedTask(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val selectedRelease = CompletableDeferred<Unit>()
            val blockingRelease = CompletableDeferred<Unit>()
            val queuedRelease = CompletableDeferred<Unit>()
            val selectedStarted = CompletableDeferred<Unit>()
            val queuedStarted = CompletableDeferred<Unit>()
            val selectedCancelled = CompletableDeferred<Unit>()
            val selectedRunning = item("rm3", "selected", enqueuedAt = 1L)
            val blockingRunning = item("rm3", "blocking", enqueuedAt = 2L)
            val queuedTask = item("rm3", "queued", enqueuedAt = 3L)
            val queuedCalls = AtomicInteger()
            val selectedExecutor: DownloadExecutor = { _ ->
                selectedStarted.complete(Unit)
                try {
                    selectedRelease.await()
                } finally {
                    selectedCancelled.complete(Unit)
                }
                null
            }
            val queuedExecutor: DownloadExecutor = { _ ->
                queuedCalls.incrementAndGet()
                queuedStarted.complete(Unit)
                queuedRelease.await()
                null
            }
            assertTrue(DownloadQueue.enqueue(selectedRunning, selectedExecutor))
            assertTrue(DownloadQueue.enqueue(blockingRunning, awaitingExecutor(blockingRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[selectedRunning.key]?.status == DownloadStatus.RUNNING &&
                        it[blockingRunning.key]?.status == DownloadStatus.RUNNING
                }
                selectedStarted.await()
            }
            assertTrue(DownloadQueue.enqueue(queuedTask, queuedExecutor))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[queuedTask.key]?.status)
            val generation = DownloadQueue.generation

            assertEquals(
                1,
                DownloadQueue.batchAction(
                    DownloadBatchAction.REMOVE,
                    selectionOf(selectedRunning),
                    generation,
                ),
            )
            withTimeout(5_000) { selectedCancelled.await() }
            assertNull(DownloadQueue.items.value[selectedRunning.key])
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[blockingRunning.key]?.status)
            withTimeout(5_000) { queuedStarted.await() }
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[queuedTask.key]?.status)
            assertEquals(1, queuedCalls.get())
            blockingRelease.complete(Unit)
            queuedRelease.complete(Unit)
            selectedRelease.complete(Unit)
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[blockingRunning.key]?.status == DownloadStatus.COMPLETED &&
                        it[queuedTask.key]?.status == DownloadStatus.COMPLETED
                }
            }
        }

    @Test
    fun removeIgnoresStaleSelectionAndNewEnqueueWithSameKey(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val key = DownloadQueue.comicKey("rm4", "chapter")
            val firstRelease = CompletableDeferred<Unit>()
            val secondRelease = CompletableDeferred<Unit>()
            val firstStarted = CompletableDeferred<Unit>()
            val firstCancelled = CompletableDeferred<Unit>()
            val first = item("rm4", "chapter", DownloadStatus.QUEUED, enqueuedAt = 100L)
            val firstExecutor: DownloadExecutor = { _ ->
                firstStarted.complete(Unit)
                try {
                    firstRelease.await()
                } finally {
                    firstCancelled.complete(Unit)
                }
                null
            }
            assertTrue(DownloadQueue.enqueue(first, firstExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[key]?.status == DownloadStatus.RUNNING }
                firstStarted.await()
            }
            val generation = DownloadQueue.generation
            DownloadQueue.flushPersistenceForTest()
            val writesBeforeStale = store.writes.get()
            val beforeStale = DownloadQueue.items.value
            assertEquals(
                0,
                DownloadQueue.batchAction(
                    DownloadBatchAction.REMOVE,
                    mapOf(key to 99L),
                    generation,
                ),
            )
            assertEquals(0, DownloadQueue.batchAction(DownloadBatchAction.REMOVE, emptyMap(), generation))
            assertSame(beforeStale, DownloadQueue.items.value)
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBeforeStale, store.writes.get())

            assertEquals(
                1,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(first), generation),
            )
            withTimeout(5_000) { firstCancelled.await() }
            assertNull(DownloadQueue.items.value[key])
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBeforeStale + 1, store.writes.get())
            assertNull(store.persistedItems()[key])

            val second = item("rm4", "chapter", DownloadStatus.QUEUED, enqueuedAt = 200L)
            assertTrue(DownloadQueue.enqueue(second, awaitingExecutor(secondRelease)))
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[key]?.status == DownloadStatus.RUNNING && it[key]?.enqueuedAt == 200L
                }
            }
            DownloadQueue.flushPersistenceForTest()
            val writesBeforeRejected = store.writes.get()
            val beforeRejected = DownloadQueue.items.value
            assertEquals(
                0,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(first), generation),
            )
            assertEquals(
                0,
                DownloadQueue.batchAction(
                    DownloadBatchAction.REMOVE,
                    selectionOf(second),
                    generation - 1L,
                ),
            )
            assertSame(beforeRejected, DownloadQueue.items.value)
            assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[key]?.status)
            DownloadQueue.flushPersistenceForTest()
            assertEquals(writesBeforeRejected, store.writes.get())

            assertEquals(
                1,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(second), generation),
            )
            assertNull(DownloadQueue.items.value[key])
            firstRelease.complete(Unit)
            secondRelease.complete(Unit)
        }

    @Test
    fun removedWorkerLateProgressAndCompletionCannotOverwriteReenqueuedTask(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            val key = DownloadQueue.comicKey("rm5", "chapter")
            val oldRelease = CompletableDeferred<Unit>()
            val oldFinish = CompletableDeferred<Unit>()
            val oldStarted = CompletableDeferred<Unit>()
            val oldCancelled = CompletableDeferred<Unit>()
            val oldEnded = CompletableDeferred<Unit>()
            var oldReport: ((Int, Int, Float?) -> Unit)? = null
            val old = item("rm5", "chapter", DownloadStatus.QUEUED, enqueuedAt = 100L)
            val oldExecutor: DownloadExecutor = { report ->
                oldReport = report
                oldStarted.complete(Unit)
                try {
                    oldRelease.await()
                } catch (_: CancellationException) {
                    oldCancelled.complete(Unit)
                    withContext(NonCancellable) { oldFinish.await() }
                } finally {
                    oldEnded.complete(Unit)
                }
                null
            }
            assertTrue(DownloadQueue.enqueue(old, oldExecutor))
            withTimeout(5_000) {
                DownloadQueue.items.first { it[key]?.status == DownloadStatus.RUNNING }
                oldStarted.await()
            }
            val generation = DownloadQueue.generation
            try {
                assertEquals(
                    1,
                    DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(old), generation),
                )
                withTimeout(5_000) { oldCancelled.await() }
                assertNull(DownloadQueue.items.value[key])

                val newRelease = CompletableDeferred<Unit>()
                val reEnqueued =
                    item("rm5", "chapter", DownloadStatus.QUEUED, enqueuedAt = 200L, saved = 1, total = 10)
                        .copy(fraction = 0.1f)
                assertTrue(DownloadQueue.enqueue(reEnqueued, awaitingExecutor(newRelease)))
                withTimeout(5_000) {
                    DownloadQueue.items.first {
                        it[key]?.status == DownloadStatus.RUNNING && it[key]?.enqueuedAt == 200L
                    }
                }
                val running = DownloadQueue.items.value[key]
                requireNotNull(oldReport).invoke(9, 10, 0.9f)
                oldFinish.complete(Unit)
                withTimeout(5_000) { oldEnded.await() }
                val changed =
                    withTimeoutOrNull(500L) {
                        DownloadQueue.items.first {
                            val current = it[key]
                            current == null ||
                                current.status != DownloadStatus.RUNNING ||
                                current.enqueuedAt != 200L ||
                                current.saved != 1 ||
                                current.total != 10 ||
                                current.fraction != 0.1f
                        }
                    }
                assertNull(changed)
                assertSame(running, DownloadQueue.items.value[key])
                assertEquals(DownloadStatus.RUNNING, DownloadQueue.items.value[key]?.status)
                assertEquals(1, DownloadQueue.items.value[key]?.saved)
                assertEquals(10, DownloadQueue.items.value[key]?.total)
                assertEquals(0.1f, DownloadQueue.items.value[key]?.fraction)
                newRelease.complete(Unit)
                withTimeout(5_000) {
                    DownloadQueue.items.first { it[key]?.status == DownloadStatus.COMPLETED }
                }
            } finally {
                oldRelease.complete(Unit)
                oldFinish.complete(Unit)
                DownloadQueue.resetForTest()
            }
        }

    @Test
    fun removeClearsMobilePermissionForLaterReenqueueWithSameKey(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            restore(store)
            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            val key = DownloadQueue.comicKey("rm6", "chapter")
            val blocker1Release = CompletableDeferred<Unit>()
            val blocker2Release = CompletableDeferred<Unit>()
            val blocker1 = item("rm6", "blocker-1", DownloadStatus.QUEUED, enqueuedAt = 10L)
            val blocker2 = item("rm6", "blocker-2", DownloadStatus.QUEUED, enqueuedAt = 20L)
            assertTrue(DownloadQueue.enqueue(blocker1, awaitingExecutor(blocker1Release)))
            assertTrue(DownloadQueue.enqueue(blocker2, awaitingExecutor(blocker2Release)))
            DownloadQueue.allowMobileOnce(blocker1.key)
            DownloadQueue.allowMobileOnce(blocker2.key)
            withTimeout(5_000) {
                DownloadQueue.items.first {
                    it[blocker1.key]?.status == DownloadStatus.RUNNING &&
                        it[blocker2.key]?.status == DownloadStatus.RUNNING
                }
            }

            val firstCalls = AtomicInteger()
            val first = item("rm6", "chapter", DownloadStatus.QUEUED, enqueuedAt = 100L)
            val firstExecutor: DownloadExecutor = { _ ->
                firstCalls.incrementAndGet()
                null
            }
            assertTrue(DownloadQueue.enqueue(first, firstExecutor))
            DownloadQueue.flushPersistenceForTest()
            val generation = DownloadQueue.generation
            DownloadQueue.allowMobileOnce(key)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[key]?.status)
            assertNull(DownloadQueue.items.value[key]?.waitFor)
            assertEquals(0, firstCalls.get())

            assertEquals(
                1,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(first), generation),
            )
            assertNull(DownloadQueue.items.value[key])

            val secondCalls = AtomicInteger()
            val secondExecutor: DownloadExecutor = { _ ->
                secondCalls.incrementAndGet()
                null
            }
            val second = item("rm6", "chapter", DownloadStatus.QUEUED, enqueuedAt = 100L)
            assertTrue(DownloadQueue.enqueue(second, secondExecutor))
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[key]?.status)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[key]?.waitFor)
            assertEquals(0, secondCalls.get())
            assertEquals(
                1,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(blocker1), generation),
            )
            assertNull(DownloadQueue.items.value[blocker1.key])
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value[key]?.status)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value[key]?.waitFor)
            assertEquals(0, secondCalls.get())
            val changed =
                withTimeoutOrNull(200L) {
                    DownloadQueue.items.first {
                        val current = it[key]
                        current == null ||
                            current.status != DownloadStatus.QUEUED ||
                            current.waitFor != DownloadWait.WIFI ||
                            secondCalls.get() != 0
                    }
                }
            assertNull(changed)
            blocker1Release.complete(Unit)
            blocker2Release.complete(Unit)
        }

    @Test
    fun removeClearsExecutorSoLaterRestoreRebuildsFromFactory(): Unit =
        runBlocking {
            val store = MemoryQueueStore()
            val queued = item("rm7", "chapter", DownloadStatus.QUEUED, enqueuedAt = 50L)
            val snapshot = PersistedDownloadQueue(items = listOf(queued))
            store.snapshot = snapshot
            val factoryCalls = AtomicInteger()
            val firstRelease = CompletableDeferred<Unit>()
            val factory: (DownloadQueueItem) -> DownloadExecutor? = { _ ->
                val call = factoryCalls.incrementAndGet()
                if (call == 1) awaitingExecutor(firstRelease) else completingExecutor
            }
            restore(store, factory)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[queued.key]?.status == DownloadStatus.RUNNING }
            }
            val generation = DownloadQueue.generation
            assertEquals(
                1,
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, selectionOf(queued), generation),
            )
            assertNull(DownloadQueue.items.value[queued.key])

            // 等待移除触发的异步写盘完成，避免手动写回旧快照时被挂起写盘覆盖。
            DownloadQueue.flushPersistenceForTest()
            // 模拟同一 key 的旧快照重新恢复，验证移除已清理执行器缓存而重新请求工厂。
            store.snapshot = snapshot
            restore(store, factory)
            withTimeout(5_000) {
                DownloadQueue.items.first { it[queued.key]?.status == DownloadStatus.COMPLETED }
            }
            assertEquals(2, factoryCalls.get())
            firstRelease.complete(Unit)
        }
}
