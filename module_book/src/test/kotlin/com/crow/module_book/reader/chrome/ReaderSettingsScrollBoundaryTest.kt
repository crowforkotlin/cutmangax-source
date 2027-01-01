package com.crow.module_book.reader.chrome

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderSettingsScrollBoundaryTest {
    @Test
    fun upwardRemainderStaysInSettings() {
        val consumed =
            ReaderSettingsScrollBoundary.onPostScroll(
                consumed = Offset.Zero,
                available = Offset(4f, -12f),
                source = NestedScrollSource.UserInput,
            )
        assertEquals(Offset(0f, -12f), consumed)
    }

    @Test
    fun downwardRemainderCanReachSheet() =
        runBlocking {
            assertEquals(
                Offset.Zero,
                ReaderSettingsScrollBoundary.onPostScroll(
                    consumed = Offset.Zero,
                    available = Offset(0f, 12f),
                    source = NestedScrollSource.UserInput,
                ),
            )
            assertEquals(
                Velocity(0f, -20f),
                ReaderSettingsScrollBoundary.onPostFling(Velocity.Zero, Velocity(4f, -20f)),
            )
            assertEquals(
                Velocity.Zero,
                ReaderSettingsScrollBoundary.onPostFling(Velocity.Zero, Velocity(0f, 20f)),
            )
        }
}
