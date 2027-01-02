package com.crow.module_main.ui.compose.update

import com.crow.module_main.model.config.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReleaseEntriesTest {
    @Test
    fun missingAndRepeatedCodesPreserveOrderWithIndependentKeys() {
        val releases = listOf(Release(versionCode = 5), Release(), Release(versionCode = 5), Release())
        val entries = releaseEntries(releases)
        assertEquals(releases, entries.map { it.release })
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
        assertNotEquals(entries.first().key, entries[2].key)
    }

    @Test
    fun insertingANewVersionDoesNotResetOlderExpansionKeys() {
        val existing = listOf(Release(versionCode = 3), Release(versionCode = 2))
        val refreshed = listOf(Release(versionCode = 4)) + existing
        assertEquals(releaseEntries(existing), releaseEntries(refreshed).drop(1))
    }
}
