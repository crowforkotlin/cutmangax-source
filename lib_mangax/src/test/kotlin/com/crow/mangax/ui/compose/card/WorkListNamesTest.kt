package com.crow.mangax.ui.compose.card

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkListNamesTest {
    @Test
    fun trimsAndDeduplicatesInOrder() {
        assertEquals("A, B", workListNames(false, listOf(" A ", "", "B", "A", "  ")) { it })
    }

    @Test
    fun gridDoesNotEvaluateNames() {
        assertEquals("", workListNames(true, listOf(1, 2)) { error("Unexpected name lookup") })
    }

    @Test
    fun sharedNamesSkipEmptyAndDuplicates() {
        assertEquals("A, B", workNames(listOf(" A ", "", "B", "A")) { it })
    }
}
