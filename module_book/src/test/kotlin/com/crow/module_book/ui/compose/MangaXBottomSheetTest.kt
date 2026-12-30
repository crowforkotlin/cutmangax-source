package com.crow.module_book.ui.compose

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaXBottomSheetTest {
    @Test
    fun contentAndFixedUseTheSameAvailableHeight() {
        assertEquals(480f, bottomSheetHeight(800.dp, BottomSheetSize.Content).value, 0.01f)
        assertEquals(480f, bottomSheetHeight(800.dp, BottomSheetSize.Fixed).value, 0.01f)
    }

    @Test
    fun compactWindowsKeepRoomForControls() {
        assertEquals(200.dp, bottomSheetHeight(200.dp, BottomSheetSize.Content))
        assertEquals(288f, bottomSheetHeight(320.dp, BottomSheetSize.Fixed).value, 0.01f)
    }

    @Test
    fun fullUsesAllAvailableHeight() {
        assertEquals(800.dp, bottomSheetHeight(800.dp, BottomSheetSize.Full))
    }

    @Test
    fun zeroAvailableHeightStaysZero() {
        BottomSheetSize.entries.forEach { size ->
            assertEquals(0.dp, bottomSheetHeight(0.dp, size))
        }
    }
}
