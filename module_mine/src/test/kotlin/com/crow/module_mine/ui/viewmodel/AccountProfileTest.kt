package com.crow.module_mine.ui.viewmodel

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountProfileTest {
    @Test
    fun registrationKeepsTheActualCalendarDay() {
        assertEquals("2024-02-29", accountCreatedDate("2024-02-29T23:59:59.999999Z"))
        assertEquals("2025-01-31", accountCreatedDate("2025-01-31T23:30:00-07:00"))
        assertEquals("2025-12-08", accountCreatedDate("2025-12-08 10:30:00"))
        assertEquals("2025-06-18", accountCreatedDate("2025-06-18"))
    }

    @Test
    fun missingOrInvalidDatesHaveNoDisplayValue() {
        for (raw in listOf("", "null", "2023-02-29", "2025-13-31", "2025-1-02", "2024-03-04bad")) {
            assertNull(raw, accountCreatedDate(raw))
        }
    }

    @Test
    fun avatarUpdateUsesThePlainPathOnly() {
        assertEquals("avatar/a.png", uploadedAvatarUrl(JsonPrimitive("avatar/a.png")))
        assertNull(uploadedAvatarUrl(JsonNull))
        assertNull(uploadedAvatarUrl(JsonPrimitive(12)))
        assertNull(uploadedAvatarUrl(JsonPrimitive("  ")))
    }
}
