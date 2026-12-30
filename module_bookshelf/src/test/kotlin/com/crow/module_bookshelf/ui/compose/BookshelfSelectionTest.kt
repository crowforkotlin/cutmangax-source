package com.crow.module_bookshelf.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfSelectionTest {
    private val available = setOf("a", "b", "c")

    @Test
    fun toggleAndExitWhenLastItemIsRemoved() {
        val selected = BookshelfSelectionState().toggle("a", available).toggle("b", available)
        assertEquals(setOf("a", "b"), selected.keys)
        assertTrue(selected.active)
        val empty = selected.toggle("a", available).toggle("b", available)
        assertFalse(empty.active)
    }

    @Test
    fun selectAllAndInvertOnlyWithinCurrentScope() {
        val selected = BookshelfSelectionState(setOf("a", "outside"))
        val filtered = setOf("a", "b")
        assertEquals(filtered, selected.selectAll(filtered).keys)
        assertEquals(setOf("b"), selected.invert(filtered).keys)
        assertFalse(selected.selectAll(filtered).invert(filtered).active)
    }

    @Test
    fun missingBlankAndDuplicateKeysAreIgnored() {
        val keys = bookshelfSelectionKeys(listOf(null, "", "  ", "a", "a", "b")) { it }
        assertEquals(setOf("a", "b"), keys)
        val selected = BookshelfSelectionState().toggle(null, keys).toggle("outside", keys)
        assertFalse(selected.active)
    }

    @Test
    fun refreshDropsMissingKeysAndAppendDoesNotSelectNewItems() {
        val selected = BookshelfSelectionState().selectAll(setOf("a", "b"))
        assertEquals(setOf("a", "b"), selected.reconcile(available).keys)
        assertEquals(setOf("b"), selected.reconcile(setOf("b", "c")).keys)
        assertFalse(selected.reconcile(emptySet()).active)
    }

    @Test
    fun toggleRemovesStaleKeysBeforeApplyingChanges() {
        val selected = BookshelfSelectionState(setOf("a", "outside"))
        assertEquals(setOf("a", "b"), selected.toggle("b", available).keys)
    }
}
