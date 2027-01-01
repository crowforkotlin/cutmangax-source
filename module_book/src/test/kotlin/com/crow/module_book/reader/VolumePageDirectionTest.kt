package com.crow.module_book.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumePageDirectionTest {
    @Test
    fun mapsPhysicalKeysWithAndWithoutReversal() {
        assertEquals(-1, volumePageDirection(volumeUp = true, reversed = false))
        assertEquals(1, volumePageDirection(volumeUp = false, reversed = false))
        assertEquals(1, volumePageDirection(volumeUp = true, reversed = true))
        assertEquals(-1, volumePageDirection(volumeUp = false, reversed = true))
    }
}
