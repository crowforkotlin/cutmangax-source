package com.crow.module_main.model.source

import androidx.paging.PagingConfig
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryPagingSourceTest {
    private fun source(
        total: Int,
        cap: Int = 30,
    ) = OffsetPagingSource<Int>("历史记录") { offset, limit ->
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

    @Test fun unknownTotalStopsOnShortPage() =
        runBlocking {
            val source =
                OffsetPagingSource<Int>("历史记录") { offset, _ ->
                    OffsetPage(if (offset == 0) listOf(0, 1) else listOf(2), null)
                }
            val first = source.load(LoadParams.Refresh(null, 2, false)) as LoadResult.Page
            assertEquals(2, first.nextKey)
            val last = source.load(LoadParams.Append(2, 2, false)) as LoadResult.Page
            assertNull(last.nextKey)
        }

    @Test fun missingResponseCanBeRetried() =
        runBlocking {
            val source = OffsetPagingSource<Int>("历史记录") { _, _ -> null }
            assertTrue(source.load(LoadParams.Refresh(null, 30, false)) is LoadResult.Error)
        }

    @Test(expected = CancellationException::class)
    fun cancellationDoesNotBecomePageError() {
        runBlocking {
            val source = OffsetPagingSource<Int>("历史记录") { _, _ -> throw CancellationException() }
            source.load(LoadParams.Refresh(null, 30, false))
        }
    }
}
