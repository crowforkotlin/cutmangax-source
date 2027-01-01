package com.crow.module_book.ui.compose

import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.NovelDownloadStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadIncrementalRefreshTest {
    private val task =
        DownloadQueueItem(
            key = "comic:1",
            kind = DownloadKind.COMIC,
            bookKey = "book-a",
            bookName = "Book",
            itemId = "1",
            itemName = "First",
            status = DownloadStatus.COMPLETED,
            enqueuedAt = 10L,
        )

    private fun comicRow(
        key: String,
        title: String,
        bytes: Long,
    ) = DownloadRow(
        key = key,
        title = title,
        cover = null,
        pathword = "path-$key",
        isComic = true,
        totalBytes = bytes,
    )

    private fun novelRow(
        pathword: String,
        title: String,
        bytes: Long,
        needsMetadata: Boolean = false,
        cover: String? = null,
    ) = DownloadRow(
        key = pathword,
        title = title,
        cover = cover,
        pathword = pathword,
        isComic = false,
        needsMetadata = needsMetadata,
        totalBytes = bytes,
    )

    @Test fun pendingMergesShortBatchAndDeduplicates() {
        val pending = DownloadRefreshPending()
        val comic = DownloadRefreshTarget(DownloadKind.COMIC, "book-a")
        val novel = DownloadRefreshTarget(DownloadKind.NOVEL, "book-b")
        pending.add(listOf(comic, comic, novel))
        assertFalse(pending.isEmpty())
        assertEquals(
            DownloadRefreshBatch(full = false, targets = setOf(comic, novel)),
            pending.drain(),
        )
        assertTrue(pending.isEmpty())
        assertNull(pending.drain())
    }

    @Test fun eventsDuringFullScanAreNotLost() {
        val pending = DownloadRefreshPending()
        pending.requestFull()
        val first = pending.drain()
        assertEquals(true, first?.full)
        val target = DownloadRefreshTarget(DownloadKind.COMIC, "book-a")
        pending.add(listOf(target))
        pending.add(listOf(target))
        assertEquals(
            DownloadRefreshBatch(full = false, targets = setOf(target)),
            pending.drain(),
        )
    }

    @Test fun pendingFullScanCoversTargetsBeforeStart() {
        val pending = DownloadRefreshPending()
        pending.add(listOf(DownloadRefreshTarget(DownloadKind.NOVEL, "novel-a")))
        pending.requestFull()
        pending.add(listOf(DownloadRefreshTarget(DownloadKind.COMIC, "comic-a")))
        val batch = pending.drain()
        assertEquals(true, batch?.full)
        assertTrue(batch?.targets.isNullOrEmpty())
        assertTrue(pending.isEmpty())
    }

    @Test fun sameCountReplacementStillTargetsNewBook() {
        val before = summarizeDownloadQueue(listOf(task)).completed
        val replacement = task.copy(key = "comic:2", bookKey = "book-b")
        val after = listOf(replacement)
        assertEquals(before.size, summarizeDownloadQueue(after).completed.size)
        assertEquals(
            setOf(DownloadRefreshTarget(DownloadKind.COMIC, "book-b")),
            newCompletedTargets(after, before),
        )
        val novel =
            task.copy(
                key = "novel:1",
                kind = DownloadKind.NOVEL,
                bookKey = "novel-path",
                enqueuedAt = 11L,
            )
        assertEquals(
            setOf(DownloadRefreshTarget(DownloadKind.NOVEL, "novel-path")),
            newCompletedTargets(listOf(novel), before),
        )
    }

    @Test fun progressChangesAndBlankKeysCreateNoTargets() {
        val running = task.copy(status = DownloadStatus.RUNNING, saved = 3)
        assertTrue(newCompletedTargets(listOf(running), emptySet()).isEmpty())
        val blank = task.copy(bookKey = " ")
        assertNull(blank.refreshTarget())
        assertTrue(newCompletedTargets(listOf(blank), emptySet()).isEmpty())
        val pending = DownloadRefreshPending()
        pending.add(listOf(DownloadRefreshTarget(DownloadKind.COMIC, "")))
        assertTrue(pending.isEmpty())
    }

    @Test fun readFailureIsDistinctFromConfirmedDeletion() {
        val failure = readDownloadTarget<String> { throw java.io.IOException("read failed") }
        val deleted = readDownloadTarget<String?> { null }
        assertTrue(failure.isFailure)
        assertTrue(deleted.isSuccess)
        assertNull(deleted.getOrThrow())
        val cancelled = kotlinx.coroutines.CancellationException("cancelled")
        val caught = runCatching { readDownloadTarget<String> { throw cancelled } }.exceptionOrNull()
        assertEquals(cancelled, caught)
    }

    @Test fun comicMergeUpdatesRemovesAndKeepsOrderAndTotal() {
        val existing =
            listOf(
                comicRow("a", "A", 10L),
                comicRow("b", "B", 20L),
                comicRow("c", "C", 30L),
            )
        val updates =
            linkedMapOf<String, ComicDownloadStore.BookSummary?>(
                "a" to ComicDownloadStore.BookSummary("a", "A2", "pa", "cover", 2, 15L),
                "b" to null,
                "d" to ComicDownloadStore.BookSummary("d", "D", "pd", null, 1, 40L),
            )
        val (rows, total) =
            mergeComicRows(existing, updates) { book ->
                comicRow(book.bookUuid, book.name.orEmpty(), book.totalBytes)
            }
        assertEquals(listOf("a", "c", "d"), rows.map { it.key })
        assertEquals("A2", rows.first().title)
        assertEquals(85L, total)
    }

    @Test fun novelMergeClearsMetadataAndRemovesEmptyBook() {
        val existing =
            listOf(
                novelRow("x", "x", 100L, needsMetadata = true),
                novelRow("y", "Y", 50L),
            )
        val updates =
            linkedMapOf<String, NovelDownloadStore.BookSummary?>(
                "x" to NovelDownloadStore.BookSummary("x", "X Book", "https://cover", 2, 120L),
                "y" to null,
                "z" to NovelDownloadStore.BookSummary("z", null, null, 1, 10L),
            )
        val (rows, total) =
            mergeNovelRows(existing, updates) { book ->
                novelRow(
                    pathword = book.mPathword,
                    title = book.mBookName?.ifBlank { book.mPathword } ?: book.mPathword,
                    bytes = book.mTotalBytes,
                    needsMetadata = book.mBookName.isNullOrBlank() || book.mCover.isNullOrBlank(),
                    cover = book.mCover,
                )
            }
        assertEquals(listOf("x", "z"), rows.map { it.key })
        assertFalse(rows.first().needsMetadata)
        assertEquals("X Book", rows.first().title)
        assertEquals("https://cover", rows.first().cover)
        assertEquals(130L, total)
    }

    @Test fun comicMergeSortsUnorderedAdditions() {
        val existing =
            listOf(
                comicRow("a", "A", 10L),
                comicRow("c", "C", 30L),
            )
        val updates =
            linkedMapOf<String, ComicDownloadStore.BookSummary?>(
                "d" to ComicDownloadStore.BookSummary("d", "D", "pd", null, 1, 40L),
                "b" to ComicDownloadStore.BookSummary("b", "B", "pb", null, 1, 20L),
            )
        val (rows, total) =
            mergeComicRows(existing, updates) { book ->
                comicRow(book.bookUuid, book.name.orEmpty(), book.totalBytes)
            }
        assertEquals(listOf("a", "b", "c", "d"), rows.map { it.key })
        assertEquals(100L, total)
    }

    @Test fun categoryFullScanFailureKeepsOtherCategoryEmptyState() {
        val initial = DownloadScanState()
        assertFalse(initial.comicEmptyAllowed)
        assertFalse(initial.novelEmptyAllowed)
        val partial = initial.afterFullScan(comicSuccess = false, novelSuccess = true)
        assertFalse(partial.comicLoaded)
        assertTrue(partial.comicFailed)
        assertFalse(partial.comicEmptyAllowed)
        assertTrue(partial.novelLoaded)
        assertFalse(partial.novelFailed)
        assertTrue(partial.novelEmptyAllowed)
    }

    @Test fun fullScanFailureKeepsLoadedAndSuccessClearsOnlyCategoryError() {
        val loaded = DownloadScanState().afterFullScan(comicSuccess = true, novelSuccess = true)
        val failed = loaded.afterFullScan(comicSuccess = false, novelSuccess = true)
        assertTrue(failed.comicLoaded)
        assertTrue(failed.comicFailed)
        assertFalse(failed.comicEmptyAllowed)
        assertTrue(failed.novelEmptyAllowed)
        val recovered = failed.afterFullScan(comicSuccess = true, novelSuccess = false)
        assertTrue(recovered.comicLoaded)
        assertFalse(recovered.comicFailed)
        assertTrue(recovered.comicEmptyAllowed)
        assertTrue(recovered.novelLoaded)
        assertTrue(recovered.novelFailed)
        assertFalse(recovered.novelEmptyAllowed)
        val allRecovered = recovered.afterFullScan(comicSuccess = true, novelSuccess = true)
        assertFalse(allRecovered.comicFailed)
        assertFalse(allRecovered.novelFailed)
    }

    @Test fun incrementalFailureIsPerCategoryAndSuccessCannotClearError() {
        val loaded = DownloadScanState().afterFullScan(comicSuccess = true, novelSuccess = true)
        val comicError = loaded.afterIncremental(comicFailure = true, novelFailure = false)
        assertTrue(comicError.comicFailed)
        assertFalse(comicError.novelFailed)
        assertTrue(comicError.novelEmptyAllowed)
        val otherWorkSuccess = comicError.afterIncremental(comicFailure = false, novelFailure = false)
        assertTrue(otherWorkSuccess.comicFailed)
        assertFalse(otherWorkSuccess.comicEmptyAllowed)
        val bothErrors = otherWorkSuccess.afterIncremental(comicFailure = false, novelFailure = true)
        assertTrue(bothErrors.comicFailed)
        assertTrue(bothErrors.novelFailed)
        assertFalse(bothErrors.novelEmptyAllowed)
        val comicCleared = bothErrors.afterFullScan(comicSuccess = true, novelSuccess = false)
        assertFalse(comicCleared.comicFailed)
        assertTrue(comicCleared.novelFailed)
    }

    @Test fun incrementalReadTracksCategoryFailureAndMergesSameBatch() {
        val existing =
            listOf(
                comicRow("a", "A", 10L),
                comicRow("b", "B", 20L),
                comicRow("c", "C", 30L),
            )
        val updatedC = ComicDownloadStore.BookSummary("c", "C2", "pc", null, 2, 35L)
        val updates =
            readIncrementalUpdates(
                targets =
                    setOf(
                        DownloadRefreshTarget(DownloadKind.COMIC, "a"),
                        DownloadRefreshTarget(DownloadKind.COMIC, "b"),
                        DownloadRefreshTarget(DownloadKind.COMIC, "c"),
                        DownloadRefreshTarget(DownloadKind.NOVEL, "n"),
                    ),
                readComic = { key ->
                    when (key) {
                        "a" -> null
                        "b" -> throw java.io.IOException("read failed")
                        else -> updatedC
                    }
                },
                readNovel = { throw java.io.IOException("novel failed") },
            )
        assertTrue(updates.comicFailed)
        assertTrue(updates.novelFailed)
        assertTrue(updates.novel.isEmpty())
        assertTrue(updates.comic.containsKey("a"))
        assertNull(updates.comic["a"])
        assertFalse(updates.comic.containsKey("b"))
        assertTrue(updates.comic["c"] === updatedC)
        val (rows, total) =
            mergeComicRows(existing, updates.comic) { book ->
                comicRow(book.bookUuid, book.name.orEmpty(), book.totalBytes)
            }
        assertEquals(listOf("b", "c"), rows.map { it.key })
        assertEquals("C2", rows.last().title)
        assertEquals(55L, total)
    }

    @Test fun incrementalReadFailureOnlyMarksAffectedCategory() {
        val comicSummary = ComicDownloadStore.BookSummary("book-a", "A", "pa", null, 1, 10L)
        val updates =
            readIncrementalUpdates(
                targets =
                    setOf(
                        DownloadRefreshTarget(DownloadKind.COMIC, "book-a"),
                        DownloadRefreshTarget(DownloadKind.NOVEL, "book-b"),
                    ),
                readComic = { comicSummary },
                readNovel = { throw java.io.IOException("read failed") },
            )
        assertFalse(updates.comicFailed)
        assertTrue(updates.novelFailed)
        assertTrue(updates.comic["book-a"] === comicSummary)
        assertTrue(updates.novel.isEmpty())
        val state =
            DownloadScanState()
                .afterFullScan(comicSuccess = true, novelSuccess = true)
                .afterIncremental(updates.comicFailed, updates.novelFailed)
        assertFalse(state.comicFailed)
        assertTrue(state.novelFailed)
        assertTrue(state.comicEmptyAllowed)
        assertFalse(state.novelEmptyAllowed)
    }

    @Test fun cancelledIncrementalReadStopsBatchWithoutRecordingFailure() {
        val cancelled = kotlinx.coroutines.CancellationException("cancelled")
        val caught =
            runCatching {
                readIncrementalUpdates(
                    targets = setOf(DownloadRefreshTarget(DownloadKind.COMIC, "book-a")),
                    readComic = { throw cancelled },
                    readNovel = { null },
                )
            }.exceptionOrNull()
        assertEquals(cancelled, caught)
    }

    @Test fun cancelClearsPendingFullAndTargets() {
        val pending = DownloadRefreshPending()
        val target = DownloadRefreshTarget(DownloadKind.NOVEL, "novel-a")
        pending.add(listOf(target))
        pending.requestFull()
        pending.add(listOf(DownloadRefreshTarget(DownloadKind.COMIC, "comic-a")))
        pending.clear()
        assertTrue(pending.isEmpty())
        assertFalse(pending.hasFull())
        assertNull(pending.drain())
        pending.add(listOf(target))
        assertEquals(
            DownloadRefreshBatch(full = false, targets = setOf(target)),
            pending.drain(),
        )
    }
}
