package com.crow.module_book.reader.chrome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderAccessibilityTest {
    @Test
    fun smallAdjustmentsMoveAtLeastOneStop() {
        assertEquals(1, readerSeekTarget(0.05f, 0, 0, 2, true))
        assertEquals(2, readerSeekTarget(1.05f, 1, 1, 2, true))
        assertEquals(1, readerSeekTarget(1.95f, 2, 1, 2, true))
        assertEquals(4, readerSeekTarget(3.2f, 3, 0, 6, true))
        assertEquals(2, readerSeekTarget(2.8f, 3, 0, 6, true))
        assertEquals(50, readerSeekTarget(50f, 0, 0, 1000, true))
    }

    @Test
    fun boundariesAndInvalidRequestsDoNotSeek() {
        assertEquals(10, readerSeekTarget(99f, 9, 1, 10, true))
        assertEquals(1, readerSeekTarget(-99f, 2, 1, 10, true))
        assertNull(readerSeekTarget(99f, 10, 1, 10, true))
        assertNull(readerSeekTarget(-1f, 1, 1, 10, true))
        assertNull(readerSeekTarget(3f, 3, 1, 10, true))
        assertNull(readerSeekTarget(4f, 3, 1, 10, false))
        assertNull(readerSeekTarget(1f, 1, 1, 1, true))
        assertNull(readerSeekTarget(Float.NaN, 1, 1, 10, true))
        assertNull(readerSeekTarget(Float.POSITIVE_INFINITY, 1, 1, 10, true))
        assertNull(readerSeekTarget(2f, 0, 1, 10, true))
    }
}
