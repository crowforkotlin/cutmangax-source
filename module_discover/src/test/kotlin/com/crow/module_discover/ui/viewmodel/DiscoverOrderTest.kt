package com.crow.module_discover.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverOrderTest {
    @Test
    fun onlyDirectionMayChangeForBrowse() {
        val query = DiscoverQuery("-popular", "theme", "region")
        assertTrue(query.canReverseTo(query.copy(order = "popular")))
        assertTrue(query.copy(order = "popular").canReverseTo(query))
        assertFalse(query.canReverseTo(query))
        assertFalse(query.canReverseTo(query.copy(order = "datetime_updated")))
        assertFalse(query.canReverseTo(query.copy(order = "popular", theme = "other")))
        assertFalse(query.canReverseTo(query.copy(order = "popular", region = "other")))
    }

    @Test
    fun categoryKeepsTypeAuthorAndFilters() {
        val query = CategoryFilter(false, "theme", "-datetime_updated", "region", "author")
        val reversed = query.copy(ordering = "datetime_updated")
        assertTrue(query.canReverseTo(reversed))
        assertFalse(query.canReverseTo(reversed.copy(novel = true)))
        assertFalse(query.canReverseTo(reversed.copy(author = "other")))
        assertFalse(query.canReverseTo(reversed.copy(region = "")))
        assertFalse(query.canReverseTo(reversed.copy(theme = "other")))
        assertFalse(query.canReverseTo(reversed.copy(ordering = "popular")))
    }
}
