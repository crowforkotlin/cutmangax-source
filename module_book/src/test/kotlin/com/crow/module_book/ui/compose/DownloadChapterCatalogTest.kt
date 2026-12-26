package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadChapterCatalogTest {
    private fun response(
        total: Int,
        offset: Int,
        limit: Int,
    ) = ComicChapterResp(
        mTotal = total,
        mOffset = offset,
        mList = List(minOf(limit, total - offset)) { ComicChapterResult(uuid = (offset + it + 1).toString()) },
    )

    @Test fun pageBoundariesAndTail() =
        runBlocking {
            for (total in listOf(1, 99, 100, 101, 499, 500, 501, 1000, 1001, 1207)) {
                val requests = mutableListOf<Int>()
                val catalog =
                    DownloadChapterCatalog { offset, limit ->
                        assertTrue(limit in 1..500)
                        requests.add(offset)
                        response(total, offset, limit)
                    }
                catalog.page(0)
                val rows = (0 until catalog.pageCount).flatMap { catalog.page(it) }
                assertEquals((1..total).map { it.toString() }, rows.map { it.uuid })
                assertEquals(rows, catalog.all())
                assertEquals((0 until total step 500).toList(), requests)
            }
        }

    @Test fun jumpToLastPageThenSelectAll() =
        runBlocking {
            val requests = mutableListOf<Int>()
            val catalog =
                DownloadChapterCatalog { offset, limit ->
                    requests.add(offset)
                    response(1207, offset, limit)
                }
            catalog.page(0)
            assertEquals("1201", catalog.page(12).first().uuid)
            val selection =
                ChapterSelection()
                    .toggle("1207")
                    .toggle("500")
                    .toggle("1")
                    .toggle("1")
            assertEquals(listOf("500", "1207"), selection.inOrder(catalog).map { it.uuid })
            assertEquals(listOf(0, 1000), requests)
            assertFalse(catalog.complete)
            assertTrue(runCatching { ChapterSelection.all(catalog, emptySet()) }.isFailure)
            catalog.all()
            val chosen = ChapterSelection.all(catalog, setOf("500", "1207")).excluding(setOf("501"))
            assertEquals((1..1206).filterNot { it in 500..501 }.map { it.toString() }, chosen.inOrder(catalog).map { it.uuid })
            assertEquals(listOf(0, 1000, 500), requests)
        }

    @Test fun failedBatchRetriesWithoutRefetchingCompletedBatches() =
        runBlocking {
            val requests = mutableListOf<Int>()
            var fail = true
            val catalog =
                DownloadChapterCatalog { offset, limit ->
                    requests.add(offset)
                    response(1001, offset, if (offset == 500 && fail) 0 else limit)
                }
            assertTrue(runCatching { catalog.all() }.isFailure)
            assertEquals(500, catalog.loadedChapters().size)
            fail = false
            assertEquals(1001, catalog.all().size)
            assertEquals(listOf(0, 500, 500, 1000), requests)
        }

    @Test fun shortResponsesResumeAtActualOffset() =
        runBlocking {
            val catalog = DownloadChapterCatalog { offset, limit -> response(701, offset, minOf(limit, 73)) }
            assertEquals((1..701).map { it.toString() }, catalog.all().map { it.uuid })
        }

    @Test fun repeatedOrMisplacedPagesAreRejected() =
        runBlocking {
            for (wrongOffset in listOf(true, false)) {
                val catalog =
                    DownloadChapterCatalog { offset, limit ->
                        response(1000, 0, limit).copy(mOffset = if (wrongOffset) 0 else offset)
                    }
                assertTrue(runCatching { catalog.all() }.isFailure)
                assertFalse(catalog.complete)
            }
        }

    @Test fun cancellationDoesNotPublishPartialData() =
        runBlocking {
            val catalog =
                DownloadChapterCatalog { offset, _ ->
                    if (offset > 0) throw CancellationException()
                    response(501, offset, 25)
                }
            assertTrue(runCatching { catalog.all() }.exceptionOrNull() is CancellationException)
            assertTrue(catalog.loadedChapters().isEmpty())
        }
}
