package com.crow.module_bookshelf.ui.compose

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateBadgeTest {
    @Test
    fun updateBadge() {
        assertTrue(showUpdateBadge(true, "2", "1"))
        assertFalse(showUpdateBadge(false, "2", "1"))
        assertFalse(showUpdateBadge(true, "2", "2"))
        assertFalse(showUpdateBadge(true, "2", ""))
        assertFalse(showUpdateBadge(true, "", "1"))
    }
}
