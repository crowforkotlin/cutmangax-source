package com.crow.base.tools.paging

import androidx.paging.PagingConfig
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState
import com.crow.base.application.AppMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffsetPagingSourceTest {
    private fun source(
        total: Int,
        cap: Int = 30,
    ) = OffsetPagingSource<Int>("测试") { offset, limit ->
        OffsetPage((offset until minOf(total, offset + minOf(limit, cap))).toList(), total)
    }

    @Test fun lastPageRetainsRefreshOffsetAndStopsAtExactTotal() =
        runBlocking {
            val source = source(60)
            val page = source.load(LoadParams.Append(30, 30, false)) as LoadResult.Page
            assertNull(page.nextKey)
            val state = PagingState(listOf(page), 17, PagingConfig(pageSize = 30, initialLoadSize = 30), 0)
            assertEquals(30, source.getRefreshKey(state))
            assertEquals(30, page.prevKey)
        }

    @Test fun refreshLastTwoRowsKeepsAbsoluteListPosition() =
        runBlocking {
            val source = source(362)
            val last = source.load(LoadParams.Append(360, 30, true)) as LoadResult.Page
            val config = PagingConfig(pageSize = 30, initialLoadSize = 30)
            val state = PagingState(listOf(last), 361, config, last.itemsBefore)
            val key = source.getRefreshKey(state)
            assertEquals(332, key)
            val page = source.load(LoadParams.Refresh(key, 30, true)) as LoadResult.Page
            assertEquals(332, page.itemsBefore)
            assertEquals(362, page.itemsBefore + page.data.size)
            assertEquals(359, page.data[359 - page.itemsBefore])
            assertNull(page.nextKey)
        }

    @Test fun shortResponseAdvancesByReturnedRows() =
        runBlocking {
            val page = source(50, cap = 12).load(LoadParams.Refresh(null, 30, false)) as LoadResult.Page
            assertEquals(12, page.nextKey)
            assertNull(page.prevKey)
        }

    @Test fun prependFillsShortResponsesWithoutOverlappingCurrentPage() =
        runBlocking {
            val source = source(90, cap = 12)
            val page = source.load(LoadParams.Prepend(42, 30, false)) as LoadResult.Page
            assertEquals((12 until 42).toList(), page.data)
            assertEquals(12, page.prevKey)
            assertEquals(42, page.nextKey)
            val head = source.load(LoadParams.Prepend(12, 30, false)) as LoadResult.Page
            assertEquals((0 until 12).toList(), head.data)
            assertNull(head.prevKey)
        }

    @Test fun deletedAnchorFallsBackOnlyOnRefresh() =
        runBlocking {
            val source = source(3)
            val refresh = source.load(LoadParams.Refresh(60, 30, false)) as LoadResult.Page
            assertEquals(listOf(0, 1, 2), refresh.data)
            val append = source.load(LoadParams.Append(60, 30, false)) as LoadResult.Page
            assertTrue(append.data.isEmpty())
            assertNull(append.nextKey)
        }

    @Test fun newOrderCanStartAtTheVisibleRowAndPrependWithoutDuplicates() =
        runBlocking {
            val source = source(185)
            val first = source.load(LoadParams.Refresh(97, 30, true)) as LoadResult.Page
            assertEquals(97, first.itemsBefore)
            assertEquals((97 until 127).toList(), first.data)
            assertEquals(127, first.nextKey)
            val previous = source.load(LoadParams.Prepend(first.prevKey!!, 30, true)) as LoadResult.Page
            assertEquals((67 until 97).toList(), previous.data)
            assertEquals(97, previous.nextKey)
        }

    @Test fun shorterFilteredResultsClampToTheLastAvailablePage() =
        runBlocking {
            val source = source(73)
            val page = source.load(LoadParams.Refresh(97, 30, true)) as LoadResult.Page
            assertEquals(43, page.itemsBefore)
            assertEquals((43 until 73).toList(), page.data)
            assertNull(page.nextKey)
            val withoutPlaceholders = source.load(LoadParams.Refresh(97, 30, false)) as LoadResult.Page
            assertEquals(0, withoutPlaceholders.itemsBefore)
        }

    @Test fun unknownTotalStopsOnShortPage() =
        runBlocking {
            val source =
                OffsetPagingSource<Int>("测试") { offset, _ ->
                    OffsetPage(if (offset == 0) listOf(0, 1) else listOf(2), null)
                }
            val first = source.load(LoadParams.Refresh(null, 2, false)) as LoadResult.Page
            assertEquals(2, first.nextKey)
            val last = source.load(LoadParams.Append(2, 2, false)) as LoadResult.Page
            assertNull(last.nextKey)
        }

    @Test fun missingResponseCanBeRetried() =
        runBlocking {
            val source = OffsetPagingSource<Int>("测试") { _, _ -> null }
            val error = source.load(LoadParams.Refresh(null, 30, false)) as LoadResult.Error
            assertEquals(AppMessage.PAGE_MISSING("测试"), error.throwable.message)
        }

    @Test(expected = CancellationException::class)
    fun cancellationDoesNotBecomePageError() {
        runBlocking {
            val source = OffsetPagingSource<Int>("测试") { _, _ -> throw CancellationException() }
            source.load(LoadParams.Refresh(null, 30, false))
        }
    }

    @Test fun filteredItemsKeepRawOffsetWhenAppending() =
        runBlocking {
            val source = filteredSource(total = 90)
            val first = source.load(LoadParams.Refresh(null, 30, false)) as LoadResult.Page
            assertEquals((0 until 12).filter { it % 5 != 0 }, first.data)
            assertEquals(12, first.nextKey)
            val second = source.load(LoadParams.Append(12, 30, false)) as LoadResult.Page
            assertEquals((12 until 24).filter { it % 5 != 0 }, second.data)
            assertEquals(24, second.nextKey)
        }

    @Test fun filteredItemsKeepRawOffsetWhenPrepending() =
        runBlocking {
            val source = filteredSource(total = 90)
            val page = source.load(LoadParams.Prepend(42, 30, false)) as LoadResult.Page
            assertEquals((12 until 42).filter { it % 5 != 0 }, page.data)
            assertEquals(12, page.prevKey)
            assertEquals(42, page.nextKey)
        }

    @Test fun prependStopsWithChangeErrorWhenServerRunsOut() =
        runBlocking {
            val source = source(20)
            val result = source.load(LoadParams.Prepend(42, 30, false)) as LoadResult.Error
            assertTrue(result.throwable is IllegalStateException)
            assertEquals(AppMessage.PAGE_CHANGE("测试"), result.throwable.message)
        }

    private fun filteredSource(
        total: Int,
        cap: Int = 12,
    ) = OffsetPagingSource<Int>("测试") { offset, limit ->
        val raw = (offset until minOf(total, offset + minOf(limit, cap))).toList()
        OffsetPage(
            items = raw.filter { it % 5 != 0 },
            total = total,
            rawCount = raw.size,
        )
    }
}
