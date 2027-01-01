package com.crow.mangax.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountHeaderSnapshotTest {
    @Test
    fun onlyCurrentAuthenticatedAccountGetsHeaders() {
        val headers = mapOf("authorization" to "synthetic")
        assertEquals(headers, accountHeaderSnapshot("a", "a", true, headers))
        assertNull(accountHeaderSnapshot("a", "b", true, headers))
        assertNull(accountHeaderSnapshot("a", "a", false, headers))
        assertNull(accountHeaderSnapshot("", "", true, headers))
        assertNull(accountHeaderSnapshot("a", "a", true, emptyMap()))
    }
}
