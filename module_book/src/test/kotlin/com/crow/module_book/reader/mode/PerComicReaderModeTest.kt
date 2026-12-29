package com.crow.module_book.reader.mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerComicReaderModeTest {
    @Test
    fun keyRequiresOnlyWorkIdentityAndAllowsGuestAccount() {
        assertNotNull(perComicReaderModeKey("", "uuid", "path"))
        assertNotNull(perComicReaderModeKey("", "", "path"))
        assertNotNull(perComicReaderModeKey("   ", "uuid", "path"))
        assertNull(perComicReaderModeKey("account", "", ""))
        assertNull(perComicReaderModeKey("account", " ", "  "))
    }

    @Test
    fun keyPrefersComicUuidAndFallsBackToPathword() {
        val byUuid = perComicReaderModeKey("account", "uuid-1", "path-1")
        val blankUuid = perComicReaderModeKey("account", "", "path-1")
        assertEquals(byUuid, perComicReaderModeKey("account", "uuid-1", "path-2"))
        assertNotEquals(byUuid, blankUuid)
        assertEquals(blankUuid, perComicReaderModeKey("account", "  ", "path-1"))
        assertNotEquals(blankUuid, perComicReaderModeKey("account", "", "path-2"))
    }

    @Test
    fun keySeparatesUuidAndPathwordSourcesWithSameName() {
        val byUuid = perComicReaderModeKey("account", "same", "")
        val byPathword = perComicReaderModeKey("account", "", "same")
        assertNotEquals(byUuid, byPathword)
        assertNotEquals(
            perComicReaderModeKey("", "same", ""),
            perComicReaderModeKey("", "", "same"),
        )
    }

    @Test
    fun keySeparatesGuestFromUserNamedGuest() {
        val guest = perComicReaderModeKey("", "uuid", "")
        val namedGuest = perComicReaderModeKey("guest", "uuid", "")
        assertNotNull(guest)
        assertNotEquals(guest, namedGuest)
        assertNotEquals(
            perComicReaderModeKey("", "uuid", ""),
            perComicReaderModeKey("0", "uuid", ""),
        )
    }

    @Test
    fun keySeparatesFieldsByLengthToAvoidCollisions() {
        val left = perComicReaderModeKey("a", "bc", "")
        val right = perComicReaderModeKey("ab", "c", "")
        assertNotEquals(left, right)
        assertNotEquals(
            perComicReaderModeKey("a:b", "c", ""),
            perComicReaderModeKey("a", "b:c", ""),
        )
        assertNotEquals(
            perComicReaderModeKey("guest", "uuid", ""),
            perComicReaderModeKey("member", "uuid", ""),
        )
    }

    @Test
    fun modeBoundaryAcceptsOnlyZeroToSeven() {
        assertTrue(isValidReaderMode(READER_MODE_MIN))
        assertTrue(isValidReaderMode(READER_MODE_MAX))
        assertFalse(isValidReaderMode(-1))
        assertFalse(isValidReaderMode(8))
        assertEquals(0, storedPerComicReaderMode(0))
        assertEquals(7, storedPerComicReaderMode(7))
        assertNull(storedPerComicReaderMode(-1))
        assertNull(storedPerComicReaderMode(8))
    }

    @Test
    fun resolveFallsBackToGlobalModeWhenOverrideMissingOrInvalid() {
        assertEquals(3, resolveReaderMode(null, 3))
        assertEquals(6, resolveReaderMode(6, 3))
        assertEquals(2, resolveReaderMode(-1, 2))
        assertEquals(2, resolveReaderMode(8, 2))
        assertEquals(0, resolveReaderMode(0, 7))
        assertEquals(7, resolveReaderMode(7, 0))
        assertEquals(4, resolveReaderMode(storedPerComicReaderMode(-1), 4))
    }
}
