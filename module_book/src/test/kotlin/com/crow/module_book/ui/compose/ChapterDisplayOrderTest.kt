package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterDisplayOrderTest {
    @Test
    fun ascendingKeepsSourceOrder() {
        val source = listOf("1", "2", "3")
        assertEquals(source, chapterDisplayOrder(source, descending = false))
    }

    @Test
    fun descendingReversesWithoutMutatingSource() {
        val source = mutableListOf("1", "2", "3")
        assertEquals(listOf("3", "2", "1"), chapterDisplayOrder(source, descending = true))
        assertEquals(listOf("1", "2", "3"), source)
    }

    @Test
    fun directionChangesAlwaysDeriveFromSource() {
        val source = listOf("1", "2", "3")
        assertEquals(listOf("3", "2", "1"), chapterDisplayOrder(source, descending = true))
        assertEquals(source, chapterDisplayOrder(source, descending = false))
    }

    @Test
    fun emptyAndSingleChapterRemainStable() {
        assertEquals(emptyList<String>(), chapterDisplayOrder(emptyList<String>(), descending = true))
        assertEquals(listOf("only"), chapterDisplayOrder(listOf("only"), descending = true))
    }
}
