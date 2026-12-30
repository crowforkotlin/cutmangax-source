package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRowTest {
    @Test
    fun popularitySortMergesLoadedPagesStablyAndKeepsMissingValuesLast() {
        val first = listOf("a", "b", null, "c")
        val next = first + listOf("d", "e")
        val scores = mapOf("a" to 2, "b" to 1, "c" to 2, "d" to 5)
        val rows = searchRows(next) { it }
        val sorted = sortSearchRows(rows, SearchSort.Popular, popularity = { scores[it] })
        assertEquals(listOf("d", "a", null, "c", "b", "e"), sorted.map { it.item })
        assertEquals(rows, sortSearchRows(rows, SearchSort.Relevance, popularity = { scores[it] }))
        assertEquals(rows.map { it.key }.toSet(), sorted.map { it.key }.toSet())
    }

    @Test
    fun updateSortKeepsUnknownDatesLastAndPreservesTies() {
        val rows = searchRows(listOf("a", "b", "c", "d", null)) { it }
        val dates = mapOf("a" to 1L, "c" to 2L, "d" to 2L)
        val sorted = sortSearchRows(rows, SearchSort.Updated, popularity = { null }, updated = { dates[it] })
        assertEquals(listOf("c", "d", "a", "b", null), sorted.map { it.item })
    }

    @Test
    fun appendWhileFirstPageIsBeingMeasured() {
        val data = MutableList(20) { "book-$it" }
        val first = searchRows(data) { it }
        data.add("book-20")
        val next = searchRows(data) { it }
        assertEquals(20, first.size)
        assertEquals(first, next.take(20))
        assertEquals("book-20", next[20].item)
        assertEquals("result:0:book-20", next[20].key)
    }

    @Test
    fun refreshDoesNotRetargetOldRows() {
        val data = mutableListOf("a", "b")
        val previous = searchRows(data) { it }
        data.clear()
        data.add("c")
        val refreshed = searchRows(data) { it }
        assertEquals("b", previous[1].item)
        assertEquals("c", refreshed.single().item)
    }

    @Test
    fun duplicateIdsAndPlaceholdersHaveDistinctKeys() {
        val rows = searchRows(listOf("a", null, "a", null)) { it }
        assertEquals(4, rows.map { it.key }.distinct().size)
        assertNull(rows[1].item)
        assertEquals("result:1:a", rows[2].key)
    }
}
