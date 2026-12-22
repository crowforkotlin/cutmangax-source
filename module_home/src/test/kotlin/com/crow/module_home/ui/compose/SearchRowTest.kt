package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRowTest {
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
