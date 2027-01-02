package com.crow.module_bookshelf.ui.compose

import androidx.paging.LoadState
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.isFullyLoaded
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.ui.viewmodel.BookshelfPager
import com.crow.module_bookshelf.ui.viewmodel.BookshelfRequest
import com.crow.module_bookshelf.ui.viewmodel.createBookshelfPager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class BookshelfRecoveryTest {
    private class ShelfPresenter : PagingDataPresenter<MangaAdapterBean>(Dispatchers.Unconfined) {
        override suspend fun presentPagingDataEvent(event: PagingDataEvent<MangaAdapterBean>) = Unit

        suspend fun awaitState(expected: BookshelfLoadState) =
            loadStateFlow.filterNotNull().first {
                bookshelfLoadState(snapshot().items.isNotEmpty(), it.source) == expected
            }
    }

    @Test
    fun fullShelfAndSingleFilteredMatchToggleWithoutAnotherRequest() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = CopyOnWriteArrayList<String>()
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-updated") { _, _, order ->
                        requests.add(order)
                        val rows = List(8) { MangaAdapterBean(mName = "book$it", sourceOrder = order) }
                        OffsetPage(rows, rows.size)
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    val states = screen.awaitState(BookshelfLoadState.CONTENT)
                    val snapshot = screen.snapshot()
                    assertTrue(snapshot.isFullyLoaded(states.source))
                    val loaded = snapshot.items
                    for (filtered in listOf(false, true)) {
                        val visible = if (filtered) loaded.filter { it.mName == "book5" } else loaded
                        repeat(12) { turn ->
                            val order = if (turn % 2 == 0) "updated" else "-updated"
                            val reverse = reversibleShelfSource(loaded.first().sourceOrder, order, filtered, true)
                            assertFalse(pager.requestOrder(order, 0, reverse))
                            val shown = if (reverse != null) visible.asReversed() else visible
                            assertEquals(
                                if (filtered) {
                                    "book5"
                                } else if (turn % 2 == 0) {
                                    "book7"
                                } else {
                                    "book0"
                                },
                                shown.first().mName,
                            )
                        }
                    }
                    assertEquals(listOf("-updated"), requests)
                    assertEquals(loaded, screen.snapshot().items)
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun clearingAPartialFilterUsesServerOrderAndKeepsRowsUntilItArrives() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = CopyOnWriteArrayList<Pair<String, Int>>()
                val started = CompletableDeferred<Unit>()
                val response = CompletableDeferred<Unit>()
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-read") { offset, limit, order ->
                        requests.add(order to offset)
                        if (order == "read") {
                            started.complete(Unit)
                            response.await()
                        }
                        val rows = List(limit) { MangaAdapterBean(mName = "$order-${offset + it}", sourceOrder = order) }
                        OffsetPage(rows, 100)
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    val states = screen.awaitState(BookshelfLoadState.CONTENT)
                    val loaded = screen.snapshot()
                    assertFalse(loaded.isFullyLoaded(states.source))
                    val source = loaded.items.first().sourceOrder
                    val filtered = reversibleShelfSource(source, "read", filtered = true, complete = false)
                    assertFalse(pager.requestOrder("read", 0, filtered))
                    val all = reversibleShelfSource(source, "read", filtered = false, complete = false)
                    assertTrue(pager.requestOrder("read", 8, all))
                    started.await()
                    assertEquals(loaded.items, screen.snapshot().items)
                    response.complete(Unit)
                    screen.loadStateFlow.filterNotNull().first {
                        it.refresh is LoadState.NotLoading &&
                            screen
                                .snapshot()
                                .items
                                .firstOrNull()
                                ?.sourceOrder == "read"
                    }
                    assertEquals(listOf("-read" to 0, "read" to 8), requests)
                    assertEquals(8, screen.snapshot().placeholdersBefore)
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun rapidDirectionChangesCancelTheSlowOrderAndKeepTheLastSelection() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = CopyOnWriteArrayList<String>()
                val slow = CompletableDeferred<Unit>()
                val cancelled = CompletableDeferred<Unit>()
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-read") { _, limit, order ->
                        requests.add(order)
                        if (order == "read") {
                            slow.complete(Unit)
                            try {
                                kotlinx.coroutines.awaitCancellation()
                            } finally {
                                cancelled.complete(Unit)
                            }
                        }
                        OffsetPage(List(limit) { MangaAdapterBean(mName = "${requests.size}-$it", sourceOrder = order) }, 100)
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    screen.awaitState(BookshelfLoadState.CONTENT)
                    assertTrue(pager.requestOrder("read", 0))
                    slow.await()
                    assertEquals(
                        "1-0",
                        screen
                            .snapshot()
                            .items
                            .first()
                            .mName,
                    )
                    assertTrue(pager.requestOrder("-read", 0))
                    cancelled.await()
                    screen.loadStateFlow.filterNotNull().first {
                        it.refresh is LoadState.NotLoading && screen
                            .snapshot()
                            .items
                            .firstOrNull()
                            ?.mName == "3-0"
                    }
                    assertEquals(listOf("-read", "read", "-read"), requests)
                    assertEquals(
                        "-read",
                        screen
                            .snapshot()
                            .items
                            .first()
                            .sourceOrder,
                    )
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun pullAfterLocalReversalRequestsTheVisibleOrderWhenNewBooksFillMorePages() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = CopyOnWriteArrayList<String>()
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-added") { _, limit, order ->
                        requests.add(order)
                        val total = if (order == "-added") 2 else 80
                        OffsetPage(List(minOf(limit, total)) { MangaAdapterBean(mName = "$order-$it", sourceOrder = order) }, total)
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    val state = screen.awaitState(BookshelfLoadState.CONTENT)
                    val rows = screen.snapshot()
                    val source = reversibleShelfSource(rows.items.first().sourceOrder, "added", false, rows.isFullyLoaded(state.source))
                    assertFalse(pager.requestOrder("added", 0, source))
                    assertTrue(pager.requestOrder("added", 0))
                    val fresh =
                        screen.loadStateFlow.filterNotNull().first {
                            it.refresh is LoadState.NotLoading && screen
                                .snapshot()
                                .items
                                .firstOrNull()
                                ?.sourceOrder == "added"
                        }
                    assertFalse(screen.snapshot().isFullyLoaded(fresh.source))
                    assertEquals(
                        "added-0",
                        screen
                            .snapshot()
                            .items
                            .first()
                            .mName,
                    )
                    assertEquals(listOf("-added", "added"), requests)
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun reversalRequiresTheSameSortFieldAndSnapshot() {
        for (sort in BookshelfSort.entries) {
            val desc = sort.order(false)
            val asc = sort.order(true)
            assertEquals(asc, reversibleShelfSource(asc, desc, filtered = false, complete = true))
            assertEquals(desc, reversibleShelfSource(desc, asc, filtered = true, complete = false))
            assertEquals(null, reversibleShelfSource(desc, asc, filtered = false, complete = false))
            assertEquals(null, reversibleShelfSource(asc, asc, filtered = true, complete = true))
            for (other in BookshelfSort.entries.filterNot { it == sort }) {
                assertEquals(null, reversibleShelfSource(desc, other.order(true), filtered = true, complete = true))
            }
        }
    }

    @Test
    fun cachedOfflineFailureSurvivesReentryThenRecoversAndCanRefreshToEmpty() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = AtomicInteger()
                val book = MangaAdapterBean(mName = "book")
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-updated") { _, _, _ ->
                        when (requests.incrementAndGet()) {
                            1 -> throw IOException("offline")
                            2 -> OffsetPage(listOf(book), 1)
                            else -> OffsetPage(emptyList(), 0)
                        }
                    }
                try {
                    val first = ShelfPresenter()
                    val previousScreen = launch { pager.flow.collectLatest { first.collectFrom(it) } }
                    first.awaitState(BookshelfLoadState.ERROR)
                    previousScreen.cancelAndJoin()

                    val returned = ShelfPresenter()
                    val currentScreen = launch { pager.flow.collectLatest { returned.collectFrom(it) } }
                    val state = returned.awaitState(BookshelfLoadState.ERROR)
                    assertTrue(state.refresh is LoadState.Error)
                    assertEquals(1, requests.get())
                    assertTrue(pager.shouldRetry(1L, state.refresh, returned.snapshot().items.isNotEmpty()))
                    assertFalse(pager.shouldRetry(1L, state.refresh, false))
                    returned.retry()
                    returned.awaitState(BookshelfLoadState.CONTENT)
                    assertEquals(listOf(book), returned.snapshot().items)
                    assertEquals(2, requests.get())

                    returned.refresh()
                    returned.awaitState(BookshelfLoadState.EMPTY)
                    assertEquals(3, requests.get())
                    currentScreen.cancelAndJoin()
                } finally {
                    cache.cancel()
                }
            }
        }

    @Test
    fun reconnectKeepsTheSortOffsetAndFallsBackToTheLastScreenWhenTheShelfShrinks() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = CopyOnWriteArrayList<Int>()
                val books = List(65) { MangaAdapterBean(mName = "book$it") }
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-updated", 85) { offset, limit, _ ->
                        requests.add(offset)
                        if (requests.size == 1) throw IOException("offline")
                        OffsetPage(books.drop(offset).take(limit), books.size)
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    val failed = screen.awaitState(BookshelfLoadState.ERROR)
                    assertTrue(pager.shouldRetry(1L, failed.refresh, false))
                    screen.retry()
                    screen.awaitState(BookshelfLoadState.CONTENT)
                    assertEquals(listOf(85, 85, 45), requests.take(3))
                    assertEquals(books.last(), screen.snapshot()[64])
                    assertEquals(books.takeLast(20), screen.snapshot().items.takeLast(20))
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun failedPullRefreshKeepsCachedBooksAndRetriesOnceOnReconnect() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = AtomicInteger()
                val cached = MangaAdapterBean(mName = "cached")
                val fresh = MangaAdapterBean(mName = "fresh")
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-updated") { _, _, _ ->
                        when (requests.incrementAndGet()) {
                            1 -> OffsetPage(listOf(cached), 1)
                            2 -> throw IOException("offline")
                            else -> OffsetPage(listOf(fresh), 1)
                        }
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    screen.awaitState(BookshelfLoadState.CONTENT)
                    pager.startUserRefresh(null)
                    screen.refresh()
                    val failed = screen.loadStateFlow.filterNotNull().first { it.refresh is LoadState.Error }
                    assertEquals(listOf(cached), screen.snapshot().items)
                    assertFalse(pager.shouldRetry(null, failed.refresh, true))
                    assertTrue(pager.takeRefreshFailure())
                    assertFalse(pager.takeRefreshFailure())
                    assertTrue(pager.shouldRetry(1L, failed.refresh, true))
                    assertFalse(pager.shouldRetry(1L, failed.refresh, true))
                    screen.retry()
                    val restored = screen.loadStateFlow.filterNotNull().first { it.refresh is LoadState.NotLoading }
                    assertEquals(listOf(fresh), screen.snapshot().items)
                    assertFalse(pager.shouldRetry(1L, restored.refresh, true))
                    assertFalse(pager.shouldRetry(2L, failed.refresh, true))
                    assertEquals(3, requests.get())
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }

    @Test
    fun manualRetryUsesCurrentConnectionAndDoesNotRetryServerErrors() {
        val pager = BookshelfPager(emptyFlow(), MutableStateFlow(BookshelfRequest("-updated")), lastConnection = 2L)
        val offline = LoadState.Error(IOException("offline"))
        pager.startUserRefresh(3L)
        assertFalse(pager.shouldRetry(3L, offline, true))
        assertFalse(pager.shouldRetry(4L, LoadState.Loading, true))
        assertTrue(pager.shouldRetry(4L, offline, true))
        assertFalse(pager.shouldRetry(5L, LoadState.Error(IllegalStateException("invalid page")), true))
        assertFalse(pager.shouldRetry(null, LoadState.NotLoading(false), true))
        assertFalse(pager.takeRefreshFailure())
        assertFalse(pager.shouldRetry(6L, offline, true))
    }

    @Test
    fun malformedEmptyResponseIsRetryableAndARefreshErrorDoesNotHideCachedBooks() =
        runBlocking {
            withTimeout(5_000L) {
                val cache = Job(coroutineContext[Job])
                val requests = AtomicInteger()
                val book = MangaAdapterBean(mName = "book")
                val pager =
                    createBookshelfPager(CoroutineScope(coroutineContext + cache), "shelf", "-updated") { _, _, _ ->
                        when (requests.incrementAndGet()) {
                            1 -> OffsetPage(emptyList(), 1)
                            2 -> OffsetPage(listOf(book), 1)
                            else -> throw IOException("offline")
                        }
                    }
                val screen = ShelfPresenter()
                val subscription = launch { pager.flow.collectLatest { screen.collectFrom(it) } }
                try {
                    screen.awaitState(BookshelfLoadState.ERROR)
                    screen.retry()
                    screen.awaitState(BookshelfLoadState.CONTENT)
                    screen.refresh()
                    val failed = screen.loadStateFlow.filterNotNull().first { it.refresh is LoadState.Error }
                    assertEquals(listOf(book), screen.snapshot().items)
                    assertEquals(BookshelfLoadState.CONTENT, bookshelfLoadState(true, failed.source))
                    assertFalse(pager.shouldRetry(1L, failed.refresh, true))
                    assertEquals(3, requests.get())
                } finally {
                    subscription.cancelAndJoin()
                    cache.cancel()
                }
            }
        }
}
