package com.crow.module_main.ui.compose.history

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalHistoryTest {
    @Test
    fun displaysSavedPageWithoutShifting() {
        assertEquals("第 1 页", historyProgress("", 1))
        assertEquals("第4.2话 · 第 4 页", historyProgress("第4.2话", 4))
        assertEquals("第 16 页", historyProgress("", 16))
    }

    @Test
    fun chapterOnlyHasNoPageNumber() {
        assertEquals("第4话", historyProgress("第4话", -1))
        assertEquals("章级进度", historyProgress("", 0))
    }
}
