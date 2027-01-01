package com.crow.module_discover.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowseLoadPolicyTest {
    @Test
    fun restoresPathsBeforeTagsAndKeepsThemWhenTagsReorder() {
        val query = DiscoverQuery("-popular", "theme-b", "region-b")
        assertEquals(query, resolveBrowseQuery(true, query, null, null))
        assertEquals(
            query,
            resolveBrowseQuery(true, query, listOf("theme-b", "theme-a"), listOf("region-b", "region-a")),
        )
        assertEquals(
            query,
            resolveBrowseQuery(true, query, listOf("theme-a", "theme-b"), listOf("region-a", "region-b")),
        )
    }

    @Test
    fun clearsOnlyConfirmedMissingPathsAndDoesNothingWhileHidden() {
        val query = DiscoverQuery("-popular", "theme-b", "region-b")
        assertEquals(query.copy(theme = ""), resolveBrowseQuery(true, query, listOf("theme-a"), null))
        assertEquals(
            query.copy(region = ""),
            resolveBrowseQuery(true, query, null, listOf("region-a")),
        )
        assertNull(resolveBrowseQuery(false, query, emptyList(), emptyList()))
    }

    @Test
    fun keepsSelectedTagVisibleAfterMovingBeyondInitialLimit() {
        val tags = (0..30).map(Int::toString)
        assertEquals(tags.take(25) + "30", visibleBrowseTags(tags, "30") { it })
        assertEquals(tags.take(25), visibleBrowseTags(tags, "3") { it })
    }

    @Test
    fun categoryRestoresRegionUntilLoadedAndOnlyClearsConfirmedMissingRegion() {
        val savedRegion = "region-b"
        assertEquals("region-b", resolveBrowsePath(savedRegion, null))
        assertEquals("region-b", resolveBrowsePath(savedRegion, listOf("region-a", "region-b")))
        assertEquals("region-b", resolveBrowsePath(savedRegion, listOf("region-b", "region-a")))
        assertEquals("", resolveBrowsePath(savedRegion, listOf("region-a")))
    }
}
