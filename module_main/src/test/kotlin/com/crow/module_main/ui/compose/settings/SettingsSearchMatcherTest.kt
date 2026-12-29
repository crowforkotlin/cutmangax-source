package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchMatcherTest {
    @Test
    fun tokenize_blankQueryReturnsEmpty() {
        assertEquals(emptyList<String>(), SettingsSearchMatcher.tokenize(" \t\n "))
    }

    @Test
    fun tokenize_splitsOnWhitespaceAndIgnoresCase() {
        assertEquals(
            listOf("dark", "mode", "深色"),
            SettingsSearchMatcher.tokenize("  Dark\tMODE  深色 "),
        )
    }

    @Test
    fun matches_blankQueryAlwaysMatches() {
        assertTrue(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("   "),
                "外观",
                "主题",
                listOf("深色模式"),
            ),
        )
    }

    @Test
    fun matches_categoryTitleAndKeywordsIgnoreCase() {
        assertTrue(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("主题"),
                "外观",
                "主题",
                emptyList(),
            ),
        )
        assertTrue(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("DaRk"),
                "Appearance",
                "Theme",
                listOf("Dark Mode"),
            ),
        )
        assertTrue(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("dark color"),
                "Appearance",
                "Theme",
                listOf("Dark Mode", "Custom Color"),
            ),
        )
        assertFalse(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("DARK"),
                "外观",
                "主题",
                listOf("深色模式"),
            ),
        )
        assertFalse(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("字体大小"),
                "外观",
                "主题",
                listOf("深色模式"),
            ),
        )
    }

    @Test
    fun matches_allTokensMustMatchAcrossFields() {
        assertTrue(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("外观 深色"),
                "外观",
                "主题",
                listOf("深色模式"),
            ),
        )
        assertFalse(
            SettingsSearchMatcher.matchesTokens(
                SettingsSearchMatcher.tokenize("外观 导出"),
                "外观",
                "主题",
                listOf("深色模式"),
            ),
        )
    }
}
