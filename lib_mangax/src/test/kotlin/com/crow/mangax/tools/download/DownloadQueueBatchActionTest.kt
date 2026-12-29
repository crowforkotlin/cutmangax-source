package com.crow.mangax.tools.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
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
}
