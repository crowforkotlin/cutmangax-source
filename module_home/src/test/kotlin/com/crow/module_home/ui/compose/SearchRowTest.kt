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
    fun bothDirectionsKeepUnknownValuesLastAndTiesStable() {
        val rows = searchRows(listOf("a", "b", null, "c", "d", "e")) { it }
        val scores = mapOf("a" to 2, "b" to 1, "c" to 2, "e" to 4)
        val ascending = sortSearchRows(rows, SearchSort.Popular, popularity = { scores[it] }, ascending = true)
        val descending = sortSearchRows(rows, SearchSort.Popular, popularity = { scores[it] })
        assertEquals(listOf("b", "a", null, "c", "e", "d"), ascending.map { it.item })
        assertEquals(listOf("e", "a", null, "c", "b", "d"), descending.map { it.item })
    }

    @Test
    fun relevanceReversePreservesPlaceholdersAndAppendsWithoutLosingKeys() {
        val first = searchRows(listOf("a", "b", null), { it })
        val next = searchRows(listOf("a", "b", "c", null), { it })
        val reversed = sortSearchRows(first, SearchSort.Relevance, popularity = { null }, ascending = true)
        val appended = sortSearchRows(next, SearchSort.Relevance, popularity = { null }, ascending = true)
        assertEquals(listOf("b", "a", null), reversed.map { it.item })
        assertEquals(listOf("c", "b", "a", null), appended.map { it.item })
        assertEquals(first.take(2).map { it.key }.toSet(), reversed.take(2).map { it.key }.toSet())
        assertEquals(next, sortSearchRows(next, SearchSort.Relevance, popularity = { null }))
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

    @Test
    fun onlyDefaultOrderUsesAutomaticAppend() {
        assertEquals(false, usesExplicitSearchAppend(SearchSort.Relevance, false))
        assertEquals(true, usesExplicitSearchAppend(SearchSort.Relevance, true))
        for (sort in listOf(SearchSort.Popular, SearchSort.Updated)) {
            assertEquals(true, usesExplicitSearchAppend(sort, false))
            assertEquals(true, usesExplicitSearchAppend(sort, true))
        }
    }

    @Test
    fun reverseAppendTargetsFirstDisplayedNewItemWithoutLosingDuplicateKeys() {
        val first = (0 until 20).map { "book-$it" }
        val next = first + listOf("book-0") + (21 until 40).map { "book-$it" }
        val old = searchRows(first) { it }
        val raw = searchRows(next) { it }
        val sorted = sortSearchRows(raw, SearchSort.Relevance, popularity = { null }, ascending = true)
        val target = searchAppendTargetIndex(raw, sorted, old.last().key)
        assertEquals(0, target)
        assertEquals("book-39", sorted[requireNotNull(target)].item)
        assertEquals("result:1:book-0", raw[20].key)
        assertNull(searchAppendTargetIndex(old, old, old.last().key))
    }

    @Test
    fun interleavedUnknownAndLeadingPlaceholdersKeepBoundary() {
        val old = searchRows(listOf(null, null, "a", "b")) { it }
        val raw = searchRows(listOf(null, null, "a", "b", "c", "d")) { it }
        val scores = mapOf("a" to 4, "b" to 1, "c" to 3)
        val sorted = sortSearchRows(raw, SearchSort.Popular, popularity = { scores[it] })
        assertEquals("c", sorted[requireNotNull(searchAppendTargetIndex(raw, sorted, old.last().key))].item)
        val laterFirst = sortSearchRows(raw, SearchSort.Popular, popularity = { if (it == "d") 9 else scores[it] })
        assertEquals("d", laterFirst[requireNotNull(searchAppendTargetIndex(raw, laterFirst, old.last().key))].item)
        assertNull(searchAppendTargetIndex(emptyList<SearchRow<String>>(), emptyList(), "missing"))
        assertNull(searchAppendTargetIndex(raw, sorted, "missing"))
        assertNull(searchAppendTargetIndex(old, old, old.last().key))
    }

    @Test
    fun viewportFollowsKeyAcrossInsertionWithoutStealingUserScroll() {
        val request = SearchAppendRequest("last", "result:0:a")
        assertEquals(true, isSearchAppendPosition(request, listOf("result:0:a", "result:0:b"), false))
        assertEquals(true, isSearchAppendPosition(request, listOf("result:0:b", "result:0:a"), false))
        assertEquals(false, isSearchAppendPosition(request, listOf("result:0:b"), false))
        assertEquals(false, isSearchAppendPosition(request, listOf("result:0:a"), true))
        assertEquals(false, isSearchAppendPosition(request, emptyList(), false))
    }

    @Test
    fun failedOrReplacedPageCannotTargetAnUnrelatedResult() {
        val old = searchRows(listOf(null, "a", "b")) { it }
        val retry = searchRows(listOf(null, "a", "b", "c")) { it }
        val replacement = searchRows(listOf("x", "y")) { it }
        assertNull(searchAppendTargetIndex(old, old, old.last().key))
        assertEquals(3, searchAppendTargetIndex(retry, retry, old.last().key))
        assertNull(searchAppendTargetIndex(replacement, replacement, old.last().key))
    }
}
