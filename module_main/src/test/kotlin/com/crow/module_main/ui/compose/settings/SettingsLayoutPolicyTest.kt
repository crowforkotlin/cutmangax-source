package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsLayoutPolicyTest {
    @Test
    fun twoPanes_useActualWidthBoundary() {
        assertFalse(settingsUsesTwoPanes(599.9f))
        assertTrue(settingsUsesTwoPanes(600f))
        assertTrue(settingsUsesTwoPanes(840f))
    }

    @Test
    fun selectedTab_survivesChangingPaneCount() {
        assertNull(settingsSinglePaneTab(false, null))
        for (tab in SettingsTab.entries) {
            assertNull(settingsSinglePaneTab(true, tab))
            assertEquals(tab, settingsSinglePaneTab(false, tab))
        }
    }
}
