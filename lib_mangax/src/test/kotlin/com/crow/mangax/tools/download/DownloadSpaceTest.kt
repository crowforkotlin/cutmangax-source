package com.crow.mangax.tools.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSpaceTest {
    @Test
    fun constantsMatchReserveAndStreamStep() {
        assertEquals(32L * 1024L * 1024L, DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES)
        assertEquals(1024L * 1024L, DownloadSpace.STREAM_CHECK_STEP_BYTES)
    }

    @Test
    fun unknownSizeRequiresMoreThanReserve() {
        assertFalse(DownloadSpace.canWrite(0L, 0L))
        assertFalse(DownloadSpace.canWrite(-1L, 0L))
        assertFalse(DownloadSpace.canWrite(DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES, 0L))
        assertTrue(DownloadSpace.canWrite(DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES + 1L, 0L))
    }

    @Test
    fun knownSizeKeepsReserveAtBoundary() {
        val reserve = DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES
        val required = 5L * 1024L * 1024L
        assertTrue(DownloadSpace.canWrite(required + reserve, required))
        assertFalse(DownloadSpace.canWrite(required + reserve - 1L, required))
    }

    @Test
    fun negativeRequiredSizeIsTreatedAsUnknown() {
        val reserve = DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES
        assertTrue(DownloadSpace.canWrite(reserve + 1L, -1L))
        assertFalse(DownloadSpace.canWrite(reserve, -1L))
        assertTrue(DownloadSpace.canWrite(100L, 100L, reserveBytes = -1L))
    }

    @Test
    fun overflowSafeBoundaries() {
        val reserve = DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES
        assertFalse(DownloadSpace.canWrite(Long.MAX_VALUE, Long.MAX_VALUE))
        assertFalse(DownloadSpace.canWrite(Long.MAX_VALUE, Long.MAX_VALUE - reserve + 1L))
        assertTrue(DownloadSpace.canWrite(Long.MAX_VALUE, Long.MAX_VALUE - reserve))
        assertTrue(DownloadSpace.canWrite(Long.MAX_VALUE, Long.MAX_VALUE, reserveBytes = 0L))
        assertFalse(DownloadSpace.canWrite(Long.MAX_VALUE, 1L, reserveBytes = Long.MAX_VALUE))
    }

    @Test
    fun streamCheckRunsByMibStep() {
        val step = DownloadSpace.STREAM_CHECK_STEP_BYTES
        assertFalse(DownloadSpace.shouldCheckStreamSpace(0L))
        assertFalse(DownloadSpace.shouldCheckStreamSpace(step - 1L))
        assertTrue(DownloadSpace.shouldCheckStreamSpace(step))
        assertTrue(DownloadSpace.shouldCheckStreamSpace(Long.MAX_VALUE))
        assertFalse(DownloadSpace.shouldCheckStreamSpace(step, stepBytes = 0L))
    }

    @Test
    fun utf8ByteLengthMatchesValidText() {
        assertEquals(0L, DownloadSpace.utf8ByteLength(""))
        assertEquals(3L, DownloadSpace.utf8ByteLength("abc"))
        assertEquals(2L, DownloadSpace.utf8ByteLength("\u00E9"))
        assertEquals(3L, DownloadSpace.utf8ByteLength("中"))
        assertEquals(4L, DownloadSpace.utf8ByteLength("😀"))
        val sample = "A中é😀"
        assertEquals(sample.toByteArray(Charsets.UTF_8).size.toLong(), DownloadSpace.utf8ByteLength(sample))
    }

    @Test
    fun unpairedSurrogateIsCountedConservatively() {
        assertEquals(3L, DownloadSpace.utf8ByteLength("\uD800"))
        assertEquals(3L, DownloadSpace.utf8ByteLength("\uDC00"))
        assertEquals(4L, DownloadSpace.utf8ByteLength("\uD83D\uDE00"))
    }

    @Test
    fun novelRequiredBytesIncludesUtf8TextAndMeta() {
        val text = "正文😀"
        val meta = "{\"name\":\"卷\"}"
        val textBytes = text.toByteArray(Charsets.UTF_8).size.toLong()
        val metaBytes = meta.toByteArray(Charsets.UTF_8).size.toLong()
        val expected = textBytes + metaBytes
        assertEquals(expected, DownloadSpace.novelRequiredBytes(text, meta))
        assertEquals(0L, DownloadSpace.novelRequiredBytes("", ""))
        assertTrue(
            DownloadSpace.canWrite(
                expected + DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES,
                DownloadSpace.novelRequiredBytes(text, meta),
            ),
        )
        assertFalse(
            DownloadSpace.canWrite(
                expected + DownloadSpace.UNKNOWN_SIZE_RESERVE_BYTES - 1L,
                DownloadSpace.novelRequiredBytes(text, meta),
            ),
        )
    }
}
