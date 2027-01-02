package com.crow.module_anime.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeDiscoverQueryTest {
    private val query = AnimeDiscoverQuery("-popular", "2024", "theme")

    @Test
    fun onlyCompleteMatchingQueriesCanBeReused() {
        val reversed = query.copy(order = "popular")
        assertTrue(query.canReuseFor(reversed, fullyLoaded = true))
        assertFalse(query.canReuseFor(reversed, fullyLoaded = false))
        assertFalse(query.canReuseFor(reversed.copy(order = "datetime_updated"), fullyLoaded = true))
        assertFalse(query.canReuseFor(reversed.copy(year = "2025"), fullyLoaded = true))
        assertFalse(query.canReuseFor(reversed.copy(theme = "other"), fullyLoaded = true))
    }

    @Test
    fun reversingAndReturningUsesOriginalSourceOrder() {
        assertTrue(query.isReversedFor("popular"))
        assertFalse(query.isReversedFor("-popular"))
        assertFalse(query.isReversedFor("datetime_updated"))
    }
}
