package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.crow.base.R as UiR
import com.crow.module_main.R as MainR

class SettingsMenuTest {
    @Test
    fun groupsContainEveryDestinationOnce() {
        val groups = settingsMenuGroups(showMine = false)
        val items = groups.flatMap { it.entries }
        assertEquals(items.size, items.distinct().size)
        assertEquals(SettingsTab.values().toSet(), items.mapNotNull { it.tab }.toSet())
        assertEquals(listOf(SettingsMenuItem.ABOUT), items.filter { it.tab == null })
        assertFalse(SettingsMenuItem.MINE in items)
        val signedIn = settingsMenuGroups(showMine = true).flatMap { it.entries }
        assertEquals(listOf(SettingsMenuItem.MINE) + items, signedIn)
        assertTrue(
            signedIn
                .filter { it.tab != null }
                .groupBy { it.tab }
                .values
                .all { it.size == 1 },
        )
    }

    @Test
    fun groupsKeepRelatedRoutesTogether() {
        assertEquals(
            listOf(
                listOf(SettingsMenuItem.INTERFACE, SettingsMenuItem.THEME),
                listOf(SettingsMenuItem.COMIC, SettingsMenuItem.NOVEL),
                listOf(SettingsMenuItem.SITE, SettingsMenuItem.PROXY),
                listOf(SettingsMenuItem.STORAGE, SettingsMenuItem.BACKUP),
                listOf(SettingsMenuItem.UPDATE, SettingsMenuItem.ABOUT),
            ),
            settingsMenuGroups(showMine = false).map { it.entries },
        )
    }

    @Test
    fun storageSearchFindsCacheAndBackup() {
        val entries = settingsMenuGroups(showMine = false).flatMap { it.entries }
        val matched =
            entries.filter { item ->
                SettingsSearchMatcher.matchesTokens(
                    tokens = SettingsSearchMatcher.tokenize("存储"),
                    category = "",
                    title = "",
                    keywords = item.keywords.map { if (it == MainR.string.settings_menu_storage_keyword) "存储" else "" },
                )
            }
        assertEquals(listOf(SettingsMenuItem.STORAGE, SettingsMenuItem.BACKUP), matched)
    }

    @Test
    fun titlesUseTabResourcesAndKeepPreviousNamesSearchable() {
        val items = settingsMenuGroups(showMine = true).flatMap { it.entries }
        items.forEach { item -> item.tab?.let { assertEquals(it.titleRes, item.titleRes) } }
        assertTrue(UiR.string.base_ui_interface in SettingsMenuItem.INTERFACE.keywords)
        assertTrue(UiR.string.base_ui_server_title in SettingsMenuItem.SITE.keywords)
        assertTrue(UiR.string.base_ui_proxy_title in SettingsMenuItem.PROXY.keywords)
        assertTrue(UiR.string.base_ui_storage in SettingsMenuItem.STORAGE.keywords)
    }
}
