package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelProgressKeyTest {
    @Test fun oldKeysBelongOnlyToGuests() {
        assertEquals("N-PROGRESS-book-1", NovelProgressStore.key("", "book", "1"))
        val keys = listOf("", "alice", "bob").map { NovelProgressStore.key(it, "book", "1") }
        assertEquals(3, keys.distinct().size)
    }

    @Test fun delimitersInNamesCannotAliasOtherBooks() {
        val first = NovelProgressStore.key("a", "b:c", "d")
        assertTrue(first != NovelProgressStore.key("a:b", "c", "d"))
        assertTrue(first != NovelProgressStore.key("a", "b", "c:d"))
    }
}
