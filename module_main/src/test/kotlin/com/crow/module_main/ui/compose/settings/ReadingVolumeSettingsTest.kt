package com.crow.module_main.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import com.crow.base.R as UiR
import com.crow.module_book.R as bookR
import com.crow.module_main.R as MainR

class ReadingVolumeSettingsTest {
    @Test
    fun reverseVolumeSearchLocatesBothIndependentControls() {
        val entries =
            buildSettingsSearchEntries(
                resolveString = {
                    when (it) {
                        UiR.string.base_ui_comic -> "漫画"
                        UiR.string.base_ui_novel -> "轻小说"
                        bookR.string.book_reader_reverse_volume_key_page -> "反转音量键翻页"
                        MainR.string.settings_search_volume_reverse_keywords -> "反向 反转 音量键 翻页"
                        else -> "设置$it"
                    }
                },
                isVisible = { true },
            )

        fun matches(query: String) = searchSettingsControls(entries, SettingsSearchMatcher.tokenize(query))
        assertEquals(listOf(SettingsTab.NOVEL), matches("轻小说 反向").map { it.tab })
        assertEquals(listOf(SettingsTab.COMIC), matches("漫画 反转").map { it.tab })
        val exact = matches("反转音量键翻页")
        assertEquals(listOf(SettingsTab.COMIC, SettingsTab.NOVEL), exact.map { it.tab })
        assertEquals(
            listOf("book_reader_reverse_volume_key_page", "book_reader_reverse_volume_key_page"),
            exact.map { it.itemKey },
        )
    }
}
