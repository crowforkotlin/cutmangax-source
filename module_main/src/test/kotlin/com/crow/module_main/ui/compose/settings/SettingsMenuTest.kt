package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.crow.base.R as UiR
import com.crow.module_main.R as MainR
import com.crow.module_mine.R as MineR

class SettingsMenuTest {
    @Test
    fun groupsContainEveryDestinationOnce() {
        val items = settingsMenuGroups().flatMap { it.entries }
        assertEquals(SettingsTab.entries.size, items.size)
        assertEquals(SettingsTab.entries.toSet(), items.map { it.tab }.toSet())
        assertEquals(SettingsTab.MINE, items.first().tab)
        assertEquals(SettingsTab.ABOUT, items.last().tab)
    }

    @Test
    fun accountMenuIsSearchableBeforeAndAfterLogin() {
        val keywords = SettingsMenuItem.MINE.keywords
        assertTrue(MineR.string.mine_login in keywords)
        assertTrue(MineR.string.mine_exit in keywords)
        assertTrue(MineR.string.mine_info in keywords)
        assertTrue(MineR.string.mine_change_icon in keywords)
    }

    @Test
    fun groupsKeepRelatedRoutesTogether() {
        assertEquals(
            listOf(
                listOf(SettingsMenuItem.MINE),
                listOf(SettingsMenuItem.INTERFACE, SettingsMenuItem.THEME),
                listOf(SettingsMenuItem.COMIC, SettingsMenuItem.NOVEL),
                listOf(SettingsMenuItem.SITE, SettingsMenuItem.PROXY),
                listOf(SettingsMenuItem.STORAGE, SettingsMenuItem.BACKUP),
                listOf(SettingsMenuItem.UPDATE, SettingsMenuItem.ABOUT),
            ),
            settingsMenuGroups().map { it.entries },
        )
    }

    @Test
    fun storageSearchFindsCacheAndBackup() {
        val entries = settingsMenuGroups().flatMap { it.entries }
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
        val items = settingsMenuGroups().flatMap { it.entries }
        items.forEach { item -> assertEquals(item.tab.titleRes, item.titleRes) }
        assertTrue(UiR.string.base_ui_interface in SettingsMenuItem.INTERFACE.keywords)
        assertTrue(UiR.string.base_ui_server_title in SettingsMenuItem.SITE.keywords)
        assertTrue(UiR.string.base_ui_proxy_title in SettingsMenuItem.PROXY.keywords)
        assertTrue(UiR.string.base_ui_storage in SettingsMenuItem.STORAGE.keywords)
    }
}
