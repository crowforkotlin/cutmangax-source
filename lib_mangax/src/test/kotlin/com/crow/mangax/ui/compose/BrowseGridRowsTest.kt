package com.crow.mangax.ui.compose

import androidx.paging.ItemSnapshotList
import androidx.paging.LoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseGridRowsTest {
    private val page = ItemSnapshotList(0, 0, listOf("one", "two", "three"))
    private val empty = ItemSnapshotList(0, 0, emptyList<String>())
    private val done = LoadState.NotLoading(true)

    @Test
    fun reversedKeysAndClicksUseTheSameSourceIndex() {
        val rows = browseGridRows(null, page, done, reverse = true)
        val key = rows.keys { "book-$it" }
        assertEquals("book-three", key(0))
        assertEquals("three", rows.read(0, page, page::get))
        assertEquals("book-one", key(2))
        assertEquals("one", rows.read(2, page, page::get))
    }

    @Test
    fun reorderingRetainsOnlyLastVisibleSnapshotAndNeverLoadsViaItsOldIndices() {
        val previous = browseGridRows(null, page, done, reverse = true)
        val pending = browseGridRows(previous, empty, LoadState.Loading, reverse = false)
        val replacement = browseGridRows(pending, empty, LoadState.Loading, reverse = false)
        assertSame(page, replacement.snapshot)
        assertTrue(replacement.waiting)
        assertEquals("three", replacement.read(0, empty) { error("stale load") })
        val current = browseGridRows(replacement, page, done, reverse = false)
        assertFalse(current.waiting)
        assertEquals("one", current.read(0, page, page::get))
    }

    @Test
    fun emptyResultOrNewFilterClearsCardsButAnOfflineSortKeepsTheRetryContext() {
        val previous = browseGridRows(null, page, done, reverse = false)
        assertEquals(0, browseGridRows(null, empty, LoadState.Loading, false).size)
        val failed = browseGridRows(previous, empty, LoadState.Error(Exception()), reverse = true)
        assertTrue(failed.failed)
        assertFalse(failed.waiting)
        assertEquals("one", failed.read(0, empty) { error("failed load") })
        val retry = browseGridRows(failed, empty, LoadState.Loading, reverse = true)
        assertTrue(retry.waiting)
        assertFalse(retry.failed)
        val rows = browseGridRows(retry, empty, done, reverse = true)
        assertEquals(0, rows.size)
        assertEquals(0, browseGridRows(rows, empty, LoadState.Loading, false).size)
    }

    @Test
    fun previousLayoutCannotIndexANewerShorterPageOrFlipWhileChangingFields() {
        val previous = browseGridRows(null, page, done, reverse = true)
        val nextField = browseGridRows(previous, page, done, reverse = null)
        assertSame(previous, nextField)
        val short = ItemSnapshotList(0, 0, listOf("different"))
        assertEquals("one", previous.read(2, short, short::get))
        assertEquals("three", previous.read(0, short, short::get))
        val incoming = browseGridRows(nextField, short, done, reverse = false)
        assertEquals("different", incoming.read(0, short, short::get))
    }

    @Test
    fun frontPlaceholdersKeepTheirIndicesUntilTheServerResponds() {
        val partial = ItemSnapshotList(15, 0, listOf("sixteen"))
        val previous = browseGridRows(null, partial, done, reverse = false)
        val rows = browseGridRows(previous, empty, LoadState.Loading, reverse = false)
        assertEquals(16, rows.size)
        assertNull(rows.read(14, empty) { error("stale placeholder") })
        assertEquals("sixteen", rows.keys { it }(15))
        assertEquals("sixteen", rows.read(15, empty) { error("stale load") })
    }
}
