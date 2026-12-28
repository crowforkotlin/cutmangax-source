package com.crow.module_main.model.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseContentTest {
    @Test
    fun nullContentIsHidden() {
        assertNull(releaseContentOrNull(null))
    }

    @Test
    fun emptyContentIsHidden() {
        assertNull(releaseContentOrNull(""))
    }

    @Test
    fun whitespaceOnlyContentIsHidden() {
        assertNull(releaseContentOrNull(" \t\r\n "))
    }

    @Test
    fun multilineContentIsPreserved() {
        val content = "第一行\n第二行\n第三行"
        assertEquals(content, releaseContentOrNull(content))
    }

    @Test
    fun leadingAndTrailingWhitespaceIsPreserved() {
        val content = "  首尾空白保留\n正文  "
        assertEquals(content, releaseContentOrNull(content))
    }
}
