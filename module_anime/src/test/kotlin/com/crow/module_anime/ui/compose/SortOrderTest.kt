package com.crow.module_anime.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class SortOrderTest {
    @Test
    fun sortOrder() {
        assertEquals("-popular", orderOf(true, false))
        assertEquals("-datetime_updated", orderOf(false, false))
        assertEquals("popular", orderOf(true, true))
        assertEquals("datetime_updated", orderOf(false, true))
    }
}
