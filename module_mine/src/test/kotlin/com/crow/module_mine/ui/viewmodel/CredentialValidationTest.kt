package com.crow.module_mine.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CredentialValidationTest {
    @Test
    fun credentialValidation() {
        assertNull(validCredential("12345"))
        assertNull(validCredential("abc def"))
        assertEquals("123456", validCredential("123456"))
    }
}
