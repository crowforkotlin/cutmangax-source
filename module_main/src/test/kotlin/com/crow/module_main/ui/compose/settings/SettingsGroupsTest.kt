package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.crow.module_book.R as bookR
import com.crow.module_main.R as MainR

class SettingsGroupsTest {
    @Test
    fun interfaceControlsFollowTheirGroups() {
        val items = settingsSearchItemsByTab.getValue(SettingsTab.INTERFACE)

        fun section(key: String) = items.first { it.key == key }.sectionTitleRes
        assertEquals(MainR.string.settings_group_start_shelf, section("base_ui_recent_first"))
        assertEquals(com.crow.base.R.string.base_ui_display, section("base_ui_simplify"))
        assertEquals(com.crow.base.R.string.base_ui_font, section("base_ui_detail_size"))
        assertTrue(items.indexOfFirst { it.key == "base_ui_font" } < items.indexOfFirst { it.key == "base_ui_detail_size" })
    }

    @Test
    fun readingControlsKeepStableKeysAndSharedGroups() {
        for (tab in listOf(SettingsTab.COMIC, SettingsTab.NOVEL)) {
            val items = settingsSearchItemsByTab.getValue(tab)
            for (key in listOf("book_reader_keep_screen_on", "book_reader_break_reminder")) {
                assertEquals(MainR.string.settings_group_reading_assist, items.first { it.key == key }.sectionTitleRes)
            }
        }
        val comic = settingsSearchItemsByTab.getValue(SettingsTab.COMIC)
        assertEquals(bookR.string.book_image, comic.first { it.key == "book_prefetch_count" }.sectionTitleRes)
        assertEquals(bookR.string.book_reader_group_click, comic.first { it.key == "book_reader_volume_key_page" }.sectionTitleRes)
        val novel = settingsSearchItemsByTab.getValue(SettingsTab.NOVEL)
        assertEquals(bookR.string.book_reader_group_click, novel.first { it.key == "base_ui_volume_turn" }.sectionTitleRes)
    }

    @Test
    fun projectAndFeedbackSearchResolveToAboutRows() {
        val strings =
            mapOf(
                SettingsTab.ABOUT.titleRes to "关于",
                MainR.string.main_about_project to "GitHub 项目地址",
                MainR.string.main_about_feedback to "反馈邮箱",
            )
        val entries = buildSettingsSearchEntries(resolveString = { strings[it].orEmpty() }, isVisible = { true })

        fun matches(query: String) = matchSettingsEntries(entries, query).map { it.tab to it.key }

        assertEquals(listOf(SettingsTab.ABOUT to "main_about_project"), matches("github"))
        assertEquals(listOf(SettingsTab.ABOUT to "main_about_feedback"), matches("关于 邮箱"))
    }

    @Test
    fun localizedSearchDistinguishesDetailAndNovelTextSize() {
        val strings =
            mapOf(
                SettingsTab.INTERFACE.titleRes to "界面与字体",
                SettingsTab.COMIC.titleRes to "漫画",
                SettingsTab.NOVEL.titleRes to "轻小说",
                com.crow.base.R.string.base_ui_detail_size to "详情页字号",
                com.crow.base.R.string.base_ui_font_size to "字体大小",
                com.crow.base.R.string.base_ui_text_size to "正文字号",
                MainR.string.settings_group_reading_assist to "阅读辅助",
                bookR.string.book_reader_break_reminder to "阅读休息提醒",
            )
        val entries = buildSettingsSearchEntries(resolveString = { strings[it].orEmpty() }, isVisible = { true })

        fun matches(query: String) = matchSettingsEntries(entries, query).map { it.tab to it.key }

        assertEquals(listOf(SettingsTab.NOVEL to "base_ui_text_size"), matches("正文字号"))
        assertTrue((SettingsTab.INTERFACE to "base_ui_detail_size") in matches("界面 字号"))
        assertEquals(
            listOf(SettingsTab.COMIC to "book_reader_break_reminder", SettingsTab.NOVEL to "book_reader_break_reminder"),
            matches("阅读辅助 休息"),
        )
    }
}
