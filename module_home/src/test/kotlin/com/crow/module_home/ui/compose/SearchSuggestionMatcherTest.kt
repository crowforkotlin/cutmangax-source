package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSuggestionMatcherTest {
    @Test
    fun prefixFirstThenRecentOrderDedupeAndLimit() {
        val history =
            listOf(
                "great fate",
                "Fate Zero",
                "fate   zero",
                "fate stay night",
                "FATE",
                "another great fate",
                "late fate",
            )
        val result = matchSearchSuggestions("  fa te ", history)
        assertEquals(
            listOf("Fate Zero", "fate stay night", "FATE", "great fate", "another great fate"),
            result,
        )
    }

    @Test
    fun ignoresWhitespaceAndCaseForContains() {
        val history = listOf("Great One Piece", "one piece", "ONE PIECE", "unrelated")
        val result = matchSearchSuggestions("ONEpiece", history)
        assertEquals(listOf("one piece", "Great One Piece"), result)
    }

    @Test
    fun handlesChineseAndBlankQueries() {
        val history = listOf("巨人进击", "进击的巨人", "进 击")
        assertEquals(
            listOf("进击的巨人", "进 击", "巨人进击"),
            matchSearchSuggestions("进 击", history),
        )
        assertTrue(matchSearchSuggestions("   ", history).isEmpty())
        assertTrue(matchSearchSuggestions("进击", emptyList()).isEmpty())
    }

    @Test
    fun keepsMostRecentDuplicateAndLimitsFive() {
        val history = listOf("A", "a", "ab", "ac", "ad", "ae", "af", "Ag")
        val result = matchSearchSuggestions("a", history)
        assertEquals(listOf("A", "ab", "ac", "ad", "ae"), result)
    }
}
