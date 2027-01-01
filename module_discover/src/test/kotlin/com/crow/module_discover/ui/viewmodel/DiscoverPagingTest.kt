package com.crow.module_discover.ui.viewmodel

import androidx.paging.PagingSource
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.mangax.model.resp.MangaXResultResp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverPagingTest {
    @Test
    fun consecutiveLoadsUseOriginalOffsets() =
        runBlocking {
            val offsets = mutableListOf<Int>()
            val source =
                discoverSource("test", { offset, size ->
                    offsets += offset
                    flowOf(MangaXResultResp(200, "", (offset until offset + size).toList()))
                }) { items -> OffsetPage(items, 3000) }
            var key: Int? = null
            repeat(100) { index ->
                val params =
                    if (key == null) {
                        PagingSource.LoadParams.Refresh<Int>(null, 30, false)
                    } else {
                        PagingSource.LoadParams.Append(key!!, 30, false)
                    }
                val result = source.load(params) as PagingSource.LoadResult.Page<Int, Int>
                assertEquals(index * 30, result.data.first())
                key = result.nextKey
            }
            assertEquals((0 until 100).map { it * 30 }, offsets)
            assertEquals(null, key)
        }

    @Test
    fun replacedQueriesAndCachesRemainIndependent() =
        runBlocking {
            val parent = CoroutineScope(Job())
            try {
                val comic = PagingCacheScope(parent)
                val novel = PagingCacheScope(parent)
                val first = comic.replace()
                val other = novel.replace()
                var comicQuery = DiscoverQuery("updated", "old", "north")
                val novelQuery = DiscoverQuery("popular", "novel")

                fun source(query: DiscoverQuery) =
                    discoverSource("test", { _, _ ->
                        flowOf(MangaXResultResp(200, "", listOf(query)))
                    }) { items -> OffsetPage(items, 1) }
                val oldSource = source(comicQuery)
                comicQuery = comicQuery.copy(order = "popular", theme = "new", region = "south")
                val newSource = source(comicQuery)
                val novelSource = source(novelQuery)
                comic.replace()
                assertTrue(first.coroutineContext[Job]!!.isCancelled)
                assertFalse(other.coroutineContext[Job]!!.isCancelled)
                val params = PagingSource.LoadParams.Refresh<Int>(null, 30, false)

                fun values(result: PagingSource.LoadResult<Int, DiscoverQuery>) =
                    (result as PagingSource.LoadResult.Page<Int, DiscoverQuery>).data
                assertEquals(listOf(DiscoverQuery("updated", "old", "north")), values(oldSource.load(params)))
                assertEquals(listOf(comicQuery), values(newSource.load(params)))
                assertEquals(listOf(novelQuery), values(novelSource.load(params)))
            } finally {
                parent.cancel()
            }
        }

    @Test
    fun failuresAndCancellationReachPaging() =
        runBlocking {
            val params = PagingSource.LoadParams.Refresh<Int>(null, 30, false)
            val rejected =
                discoverSource("test", { _, _ ->
                    flowOf(MangaXResultResp(500, "failed", listOf(1)))
                }) { items -> OffsetPage(items, 1) }
            assertTrue(rejected.load(params) is PagingSource.LoadResult.Error)
            val empty =
                discoverSource("test", { _, _ -> emptyFlow<MangaXResultResp<List<Int>>>() }) { items ->
                    OffsetPage(items, 1)
                }
            assertTrue(empty.load(params) is PagingSource.LoadResult.Error)
            val cancelled =
                discoverSource("test", { _, _ ->
                    flow<MangaXResultResp<List<Int>>> { throw CancellationException("cancelled") }
                }) { items -> OffsetPage(items, 1) }
            val error = runCatching { cancelled.load(params) }.exceptionOrNull()
            assertTrue(error is CancellationException)
        }
}
