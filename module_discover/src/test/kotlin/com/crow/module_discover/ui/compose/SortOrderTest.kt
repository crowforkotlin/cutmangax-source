package com.crow.module_discover.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class SortOrderTest {
    @Test
    fun sortOrder() {
        assertEquals("-popular", orderParam(true, false))
        assertEquals("-datetime_updated", orderParam(false, false))
        assertEquals("popular", orderParam(true, true))
        assertEquals("datetime_updated", orderParam(false, true))
    }
}
