package com.crow.module_bookshelf.ui.compose

import androidx.paging.LoadState
import androidx.paging.LoadStates
import com.crow.module_bookshelf.ui.viewmodel.BookshelfPager
import com.crow.module_bookshelf.ui.viewmodel.BookshelfRequest
import com.crow.module_bookshelf.ui.viewmodel.checkShelfPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfLoadStateTest {
    private val done = LoadState.NotLoading(true)
    private val idle = LoadState.NotLoading(false)
    private val failed = LoadState.Error(IllegalStateException("offline"))

    @Test
    fun missingOrUnfinishedRefreshCannotShowEmptyShelf() {
        assertEquals(BookshelfLoadState.LOADING, bookshelfLoadState(false, null))
        assertEquals(BookshelfLoadState.LOADING, bookshelfLoadState(false, LoadStates(LoadState.Loading, done, done)))
        assertEquals(BookshelfLoadState.LOADING, bookshelfLoadState(false, LoadStates(idle, idle, done)))
        assertEquals(BookshelfLoadState.LOADING, bookshelfLoadState(false, LoadStates(idle, done, idle)))
        assertEquals(BookshelfLoadState.EMPTY, bookshelfLoadState(false, LoadStates(idle, done, done)))
    }

    @Test
    fun returningToFailedShelfRetainsRetryAndNeverHidesLoadedBooks() {
        val failedRefresh = LoadStates(failed, done, done)
        assertEquals(BookshelfLoadState.ERROR, bookshelfLoadState(false, failedRefresh))
        assertEquals(BookshelfLoadState.CONTENT, bookshelfLoadState(true, failedRefresh))
        assertEquals(BookshelfLoadState.CONTENT, bookshelfLoadState(true, LoadStates(idle, done, failed)))
    }

    @Test
    fun reconnectRetriesEachFailedFirstPageOnceEvenWhenFailureArrivesLate() {
        val comic = BookshelfPager(emptyFlow(), MutableStateFlow(BookshelfRequest("-updated")), lastConnection = 2L)
        val novel = BookshelfPager(emptyFlow(), MutableStateFlow(BookshelfRequest("-updated")), lastConnection = 2L)
        assertFalse(comic.shouldRetry(null, failed, false))
        assertFalse(comic.shouldRetry(2L, failed, false))
        assertFalse(comic.shouldRetry(3L, LoadState.Loading, false))
        assertTrue(novel.shouldRetry(3L, failed, false))
        assertTrue(comic.shouldRetry(3L, failed, false))
        assertFalse(comic.shouldRetry(3L, failed, false))
        assertFalse(novel.shouldRetry(3L, failed, false))
        assertFalse(comic.shouldRetry(4L, failed, true))
        assertFalse(comic.shouldRetry(4L, failed, false))
        assertFalse(novel.shouldRetry(4L, idle, false))
        assertFalse(novel.shouldRetry(4L, failed, false))
    }

    @Test
    fun onlyGenuineEmptyPagesOrEndOfListFallbackMayHaveNoBooks() {
        checkShelfPage(0, 0, 0, 0, "shelf")
        checkShelfPage(0, 0, 0, null, "shelf")
        checkShelfPage(0, 1, 2, 0, "shelf")
        checkShelfPage(20, 0, 0, 18, "shelf")
        assertThrows(IllegalStateException::class.java) { checkShelfPage(20, 0, 0, 21, "shelf") }
        assertThrows(IllegalStateException::class.java) { checkShelfPage(0, 0, 0, 12, "shelf") }
        assertThrows(IllegalStateException::class.java) { checkShelfPage(0, 0, 2, 0, "shelf") }
    }
}
