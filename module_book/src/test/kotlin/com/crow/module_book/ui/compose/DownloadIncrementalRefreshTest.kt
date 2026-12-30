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
}
