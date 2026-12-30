package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.crow.base.R as UiR
import com.crow.module_book.R as bookR
import com.crow.module_main.R as MainR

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

    @Test
    fun search_realIndex_queryPageListsDetailSizeAndTapTurnAcrossTabs() {
        val entries = realIndexEntries()
        val expectedKeys = listOf("base_ui_detail_size", "base_ui_tap_turn")
        assertEquals(expectedKeys, matchSettingsEntries(entries, "页").map { it.key })
        val results = searchSettingsControls(entries, SettingsSearchMatcher.tokenize("页"))
        assertEquals(expectedKeys, results.map { it.itemKey })
        assertEquals(listOf("详情页字号", "点击左右翻页"), results.map { it.title })
        assertEquals(
            listOf(SettingsTab.INTERFACE, SettingsTab.NOVEL),
            results.map { it.tab },
        )
    }

    @Test
    fun search_realIndex_queryDianMatchesTapTurnOnly() {
        val entries = realIndexEntries()
        assertEquals(
            listOf("base_ui_tap_turn"),
            matchSettingsEntries(entries, "点").map { it.key },
        )
        assertEquals(
            listOf("base_ui_tap_turn"),
            searchSettingsControls(entries, SettingsSearchMatcher.tokenize("点")).map { it.itemKey },
        )
    }

    @Test
    fun search_realIndex_autoFormatTitleAndHintLocateNovelSetting() {
        val entries = realIndexEntries(resolveAutoFormat = true)
        for (query in listOf("自动排版", "按字号调整")) {
            val result =
                searchSettingsControls(entries, SettingsSearchMatcher.tokenize(query))
                    .single { it.itemKey == "book_novel_auto_format" }
            assertEquals(SettingsTab.NOVEL, result.tab)
            assertEquals("自动排版", result.title)
        }
    }

    @Test
    fun search_realIndex_combinationTokensAndWhitespaceMatch() {
        val entries = realIndexEntries()
        assertEquals(
            listOf("base_ui_tap_turn"),
            searchSettingsControls(
                entries,
                SettingsSearchMatcher.tokenize("  \t小说   点 "),
            ).map { it.itemKey },
        )
        assertEquals(
            listOf("base_ui_detail_size"),
            searchSettingsControls(
                entries,
                SettingsSearchMatcher.tokenize("界面 字号"),
            ).map { it.itemKey },
        )
    }

    @Test
    fun search_realIndex_blankQueryReturnsEmpty() {
        val entries = realIndexEntries()
        assertTrue(searchSettingsControls(entries, SettingsSearchMatcher.tokenize(" \t\n ")).isEmpty())
        assertTrue(matchSettingsEntries(entries, "   ").isEmpty())
    }

    @Test
    fun search_dependencyDescriptionOnlyWhenResolvedToAnotherRow() {
        val visibleResult =
            searchSettingsControls(
                dependencyEntries(visible = true),
                SettingsSearchMatcher.tokenize("单页"),
            ).single()
        assertEquals("漫画", visibleResult.description)
        val hiddenResult =
            searchSettingsControls(
                dependencyEntries(visible = false),
                SettingsSearchMatcher.tokenize("单页"),
            ).single()
        assertEquals("漫画 · 关联「翻页方向」", hiddenResult.description)
    }

    @Test
    fun search_realIndex_coversEveryDeclaredControlInOrder() {
        val entries =
            buildSettingsSearchEntries(
                resolveString = { resId -> "设置项$resId" },
                isVisible = { true },
            )
        val expectedKeys = settingsSearchItemsByTab.values.flatten().map { it.key }
        assertEquals(expectedKeys, entries.map { it.key })
        assertEquals(
            settingsSearchItemsByTab.flatMap { (tab, items) -> items.map { tab to it.key } },
            entries.map { it.tab to it.key },
        )
        val results = searchSettingsControls(entries, SettingsSearchMatcher.tokenize("项"))
        assertEquals(expectedKeys, results.map { it.itemKey })
    }

    @Test
    fun search_realIndex_structureIsCompleteAndResolvable() {
        assertEquals(SettingsTab.entries.toSet(), settingsSearchItemsByTab.keys)
        settingsSearchItemsByTab.forEach { (tab, items) ->
            val keySet = items.map { it.key }.toSet()
            assertEquals("$tab 内键必须唯一", items.size, keySet.size)
            items.forEach { item ->
                item.dependencyKey?.let { assertTrue("$tab 缺少依赖目标 $it", it in keySet) }
                item.locateKey?.let { assertTrue("$tab 缺少定位目标 $it", it in keySet) }
            }
        }
    }

    /** 本地 JVM 无 Android Context，用资源 ID 到文案的纯函数构造真实索引条目 */
    private fun realIndexEntries(resolveAutoFormat: Boolean = false): List<SettingsSearchEntry> =
        buildSettingsSearchEntries(
            resolveString = { resId ->
                when (resId) {
                    SettingsTab.INTERFACE.titleRes -> "界面"
                    SettingsTab.NOVEL.titleRes -> "小说"
                    UiR.string.base_ui_detail_size -> "详情页字号"
                    UiR.string.base_ui_tap_turn -> "点击左右翻页"
                    bookR.string.book_novel_auto_format -> if (resolveAutoFormat) "自动排版" else "设置项$resId"
                    bookR.string.book_novel_auto_format_hint -> if (resolveAutoFormat) "按字号调整" else "设置项$resId"
                    else -> "设置项$resId"
                }
            },
            isVisible = { true },
        )

    private fun dependencyEntries(visible: Boolean): List<SettingsSearchEntry> =
        buildSettingsSearchEntries(
            resolveString = { resId ->
                when (resId) {
                    SettingsTab.COMIC.titleRes -> "漫画"
                    bookR.string.book_reader_first_page_alone -> "单页模式"
                    bookR.string.book_read_direction -> "翻页方向"
                    MainR.string.settings_search_dependency -> "关联「%1\$s」"
                    else -> "设置项$resId"
                }
            },
            isVisible = { item -> item.key != "book_reader_first_page_alone" || visible },
        )
}
