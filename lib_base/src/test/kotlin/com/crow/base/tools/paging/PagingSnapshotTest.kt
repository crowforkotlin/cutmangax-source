package com.crow.base.tools.paging

import androidx.paging.ItemSnapshotList
import androidx.paging.LoadState
import androidx.paging.LoadStates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagingSnapshotTest {
    private val end = LoadState.NotLoading(true)
    private val more = LoadState.NotLoading(false)
    private val complete = LoadStates(refresh = more, prepend = end, append = end)

    @Test
    fun onlyOppositeDirectionsOfTheSameFieldCanReuseRows() {
        assertTrue("-updated".isOppositeOrderOf("updated"))
        assertTrue("popular".isOppositeOrderOf("-popular"))
        assertFalse("added".isOppositeOrderOf("added"))
        assertFalse("popular".isOppositeOrderOf("-updated"))
        assertFalse("".isOppositeOrderOf("-"))
        assertFalse("-".isOppositeOrderOf(""))
        assertFalse("--popular".isOppositeOrderOf("popular"))
    }

    @Test
    fun completeAndEmptyAreSafeToReorder() {
        assertTrue(ItemSnapshotList(0, 0, listOf("a", "b")).isFullyLoaded(complete))
        assertTrue(ItemSnapshotList(0, 0, emptyList<String>()).isFullyLoaded(complete))
    }

    @Test
    fun noPlaceholdersAloneCannotProveCompleteness() {
        val page = ItemSnapshotList(0, 0, listOf("a"))
        for (unfinished in listOf(more, LoadState.Loading, LoadState.Error(Exception()))) {
            assertFalse(page.isFullyLoaded(complete.copy(append = unfinished)))
            assertFalse(page.isFullyLoaded(complete.copy(prepend = unfinished)))
        }
        assertFalse(page.isFullyLoaded(complete.copy(refresh = LoadState.Loading)))
        assertFalse(page.isFullyLoaded(complete.copy(refresh = LoadState.Error(Exception()))))
        assertFalse(ItemSnapshotList(1, 0, listOf("a")).isFullyLoaded(complete))
        assertFalse(ItemSnapshotList(0, 1, listOf("a")).isFullyLoaded(complete))
    }
}
