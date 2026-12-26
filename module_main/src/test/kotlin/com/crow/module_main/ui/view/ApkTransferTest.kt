package com.crow.module_main.ui.view

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class ApkTransferTest {
    @field:Rule
    @JvmField
    val temp = TemporaryFolder()

    @Test
    fun resumeEightPlusFourMegabytes() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 1)
        val transfer = ApkTransfer(dir, 7, URL)
        val progress = mutableListOf<Pair<Long, Long>>()
        expectIo("network drop should retain received bytes") {
            transfer.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                ETAG,
                FailingInputStream(full, EIGHT_MB),
                { done, total -> progress.add(done to total) },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)
        assertTrue(progress.isNotEmpty())
        assertEquals(EIGHT_MB.toLong() to TWELVE_MB.toLong(), progress.last())

        progress.clear()
        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { done, total -> progress.add(done to total) },
            )
        assertArrayEquals(full, file.readBytes())
        assertEquals(TWELVE_MB.toLong(), file.length())
        assertEquals(0L, transfer.offset)
        assertNull(transfer.validator)
        assertTrue(progress.isNotEmpty())
        assertEquals(TWELVE_MB.toLong() to TWELVE_MB.toLong(), progress.last())
        assertNoPartialFiles("completed transfer should clear partial cache", dir)
    }

    @Test
    fun fullResponseAfterPartialOverwritesFromZero() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 2)
        val transfer = seedPartial(dir, 3, URL, ETAG, full)
        val progress = mutableListOf<Long>()
        val file =
            transfer.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                "\"v2\"",
                ByteArrayInputStream(full),
                { done, _ -> progress.add(done) },
            )
        assertArrayEquals(full, file.readBytes())
        assertEquals(TWELVE_MB.toLong(), file.length())
        assertTrue(progress.isNotEmpty())
        assertTrue(progress.first() < EIGHT_MB.toLong())
        assertEquals(TWELVE_MB.toLong(), progress.last())
        assertEquals(0L, transfer.offset)
        assertNull(transfer.validator)
        assertNoPartialFiles("full overwrite should clear partial cache", dir)
    }

    @Test
    fun emptyFullResponseClearsStalePartial() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 3)
        val transfer = seedPartial(dir, 1, URL, ETAG, full)
        expectIo("empty 200 must fail") {
            transfer.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                ETAG,
                ByteArrayInputStream(ByteArray(0)),
                { _, _ -> },
            )
        }
        assertEquals(0L, transfer.offset)
        assertNull(transfer.validator)
        assertNoPartialFiles("empty 200 should clear old partial", dir)
        assertFalse(File(dir, "update.apk").exists())
    }

    @Test
    fun zeroAndUnknownLengthEmptyResponsesRejected() {
        for ((index, length) in listOf(0L, -1L).withIndex()) {
            val dir = temp.newFolder("empty-$index")
            val transfer = ApkTransfer(dir, 1, URL)
            expectIo("empty response length=$length") {
                transfer.receive(
                    200,
                    length,
                    null,
                    ETAG,
                    ByteArrayInputStream(ByteArray(0)),
                    { _, _ -> },
                )
            }
            assertEquals(0L, transfer.offset)
            assertNull(transfer.validator)
            assertNoPartialFiles("empty response should not leave cache", dir)
            assertFalse(File(dir, "update.apk").exists())
        }
    }

    @Test
    fun truncatedFullResponseRetainsBytesForResume() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 4)
        val transfer = ApkTransfer(dir, 1, URL)
        expectIo("truncated 200 must fail") {
            transfer.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                ETAG,
                ByteArrayInputStream(full, 0, EIGHT_MB),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)
        assertFalse(File(dir, "update.apk").exists())

        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
    }

    @Test
    fun versionChangeDropsStalePartial() {
        val dir = temp.newFolder()
        val old = synthetic(TWELVE_MB, 5)
        val oldTransfer = seedPartial(dir, 1, URL, "\"old\"", old)
        assertEquals("\"old\"", oldTransfer.validator)

        val next = ApkTransfer(dir, 2, URL)
        assertEquals(0L, next.offset)
        assertNull(next.validator)
        assertNoPartialFiles("version change should drop old cache", dir)
        expectIo("206 without current partial must fail") {
            next.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                "\"old\"",
                ByteArrayInputStream(old, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        }

        val fresh = synthetic(TWELVE_MB, 6)
        val file =
            next.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                "\"new\"",
                ByteArrayInputStream(fresh),
                { _, _ -> },
            )
        assertArrayEquals(fresh, file.readBytes())
        assertEquals(TWELVE_MB.toLong(), file.length())
        assertNoPartialFiles("new version should not reuse old cache", dir)
    }

    @Test
    fun urlChangeDropsStalePartial() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 7)
        seedPartial(dir, 1, URL, ETAG, full)
        val other = ApkTransfer(dir, 1, "https://example.test/other.apk")
        assertEquals(0L, other.offset)
        assertNull(other.validator)
        assertNoPartialFiles("url change should drop old cache", dir)
    }

    @Test
    fun invalidRangeAnd416ClearPartial() {
        val full = synthetic(TWELVE_MB, 8)
        val cases =
            listOf(
                BadResponse("missing range", 206, FOUR_MB.toLong(), null, ETAG),
                BadResponse("wrong start", 206, FOUR_MB.toLong(), "bytes 8388607-12582911/12582912", ETAG),
                BadResponse("range length mismatch", 206, FOUR_MB.toLong(), "bytes 8388608-12582910/12582912", ETAG),
                BadResponse("total mismatch", 206, FOUR_MB.toLong(), "bytes 8388608-12582911/12582913", ETAG),
                BadResponse("unknown total", 206, FOUR_MB.toLong(), "bytes 8388608-12582911/*", ETAG),
                BadResponse("unknown length", 206, -1L, "bytes 8388608-12582911/12582912", ETAG),
                BadResponse("etag mismatch", 206, FOUR_MB.toLong(), "bytes 8388608-12582911/12582912", "\"other\""),
                BadResponse("missing etag", 206, FOUR_MB.toLong(), "bytes 8388608-12582911/12582912", null),
                BadResponse("weak etag", 206, FOUR_MB.toLong(), "bytes 8388608-12582911/12582912", "W/\"v1\""),
                BadResponse("http 416", 416, 0L, null, null),
            )
        for ((index, case) in cases.withIndex()) {
            val dir = temp.newFolder("bad-$index")
            val transfer = seedPartial(dir, 1, URL, ETAG, full)
            val body =
                if (case.code == 416) {
                    ByteArrayInputStream(ByteArray(0))
                } else {
                    ByteArrayInputStream(full, EIGHT_MB, FOUR_MB)
                }
            expectIo(case.name) {
                transfer.receive(case.code, case.length, case.range, case.etag, body, { _, _ -> })
            }
            assertEquals(case.name, 0L, transfer.offset)
            assertNull(case.name, transfer.validator)
            assertNoPartialFiles(case.name, dir)
            assertFalse(case.name, File(dir, "update.apk").exists())
        }
    }

    @Test
    fun partialRangeChunkRetainsBytesAndCompletesLater() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 9)
        val transfer = seedPartial(dir, 1, URL, ETAG, full)
        expectIo("non-final 206 must not return half package") {
            transfer.receive(
                206,
                (2 * MB).toLong(),
                "bytes 8388608-10485759/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, 2 * MB),
                { _, _ -> },
            )
        }
        assertEquals((10 * MB).toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)
        assertFalse(File(dir, "update.apk").exists())

        val file =
            transfer.receive(
                206,
                (2 * MB).toLong(),
                "bytes 10485760-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, 10 * MB, 2 * MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
        assertNoPartialFiles("completed chunked transfer should clear cache", dir)
    }

    @Test
    fun unknownLengthFullResponseReadsToEof() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 10)
        val transfer = ApkTransfer(dir, 1, URL)
        val totals = mutableSetOf<Long>()
        var lastDone = 0L
        val file =
            transfer.receive(
                200,
                -1L,
                null,
                ETAG,
                ByteArrayInputStream(full),
                { done, total ->
                    lastDone = done
                    totals.add(total)
                },
            )
        assertArrayEquals(full, file.readBytes())
        assertEquals(TWELVE_MB.toLong(), lastDone)
        assertEquals(setOf(-1L), totals)
        assertEquals(0L, transfer.offset)
        assertNull(transfer.validator)
        assertNoPartialFiles("completed unknown-length transfer should clear cache", dir)
    }

    @Test
    fun weakEtagIsNotExposedAsValidator() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 11)
        val weak = "W/\"weak\""
        val transfer = ApkTransfer(dir, 1, URL)
        expectIo("truncated weak-etag response") {
            transfer.receive(
                200,
                TWELVE_MB.toLong(),
                null,
                weak,
                ByteArrayInputStream(full, 0, EIGHT_MB),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertNull(transfer.validator)

        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                weak,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
        assertNull(transfer.validator)
    }

    @Test
    fun otherHttpErrorLeavesPartialUntouched() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 12)
        val transfer = seedPartial(dir, 1, URL, ETAG, full)
        expectIo("HTTP 500 must be rejected") {
            transfer.receive(
                500,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)
        assertFalse(File(dir, "update.apk").exists())

        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
    }

    @Test
    fun emptyRangeResponseKeepsExistingPartial() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 13)
        val transfer = seedPartial(dir, 1, URL, ETAG, full)
        expectIo("empty 206 must fail") {
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(ByteArray(0)),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)

        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
    }

    @Test
    fun resetClearsPartialAndMetadata() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 14)
        val transfer = seedPartial(dir, 1, URL, ETAG, full)
        transfer.reset()
        assertEquals(0L, transfer.offset)
        assertNull(transfer.validator)
        assertNoPartialFiles("reset should clear cache", dir)
        expectIo("206 after reset must fail") {
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        }
    }

    @Test
    fun unknownLengthPartialResumesWithRangeTotal() {
        val dir = temp.newFolder()
        val full = synthetic(TWELVE_MB, 15)
        val transfer = ApkTransfer(dir, 1, URL)
        expectIo("network drop in unknown-length response") {
            transfer.receive(
                200,
                -1L,
                null,
                ETAG,
                FailingInputStream(full, EIGHT_MB),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        assertEquals(ETAG, transfer.validator)

        val file =
            transfer.receive(
                206,
                FOUR_MB.toLong(),
                "bytes 8388608-12582911/12582912",
                ETAG,
                ByteArrayInputStream(full, EIGHT_MB, FOUR_MB),
                { _, _ -> },
            )
        assertArrayEquals(full, file.readBytes())
        assertNoPartialFiles("resumed unknown-length transfer should clear cache", dir)
    }

    private fun seedPartial(
        dir: File,
        version: Int,
        url: String,
        etag: String,
        full: ByteArray,
    ): ApkTransfer {
        val transfer = ApkTransfer(dir, version, url)
        expectIo("truncated seed response") {
            transfer.receive(
                200,
                full.size.toLong(),
                null,
                etag,
                ByteArrayInputStream(full, 0, EIGHT_MB),
                { _, _ -> },
            )
        }
        assertEquals(EIGHT_MB.toLong(), transfer.offset)
        return transfer
    }

    private fun expectIo(
        message: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (_: IOException) {
            return
        }
        fail(message)
    }

    private fun assertNoPartialFiles(
        message: String,
        dir: File,
    ) {
        val leftovers =
            dir.listFiles()?.filter {
                it.name.endsWith(".part") || it.name.endsWith(".meta") || it.name.endsWith(".tmp")
            } ?: emptyList()
        assertTrue("$message: $leftovers", leftovers.isEmpty())
    }

    private fun synthetic(
        size: Int,
        seed: Int,
    ): ByteArray {
        val bytes = ByteArray(size)
        for (i in bytes.indices) {
            bytes[i] = ((i * 31 + seed * 17) and 0xFF).toByte()
        }
        return bytes
    }

    private data class BadResponse(
        val name: String,
        val code: Int,
        val length: Long,
        val range: String?,
        val etag: String?,
    )

    // 模拟网络中断抛异常而不是 EOF，用于验证已收字节保留。
    private class FailingInputStream(
        private val data: ByteArray,
        private val failAfter: Int,
    ) : InputStream() {
        private var position = 0

        override fun read(): Int {
            if (position >= failAfter) throw IOException("simulated network drop")
            return data[position++].toInt() and 0xFF
        }

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            if (len == 0) return 0
            if (position >= failAfter) throw IOException("simulated network drop")
            val count = minOf(len, failAfter - position)
            System.arraycopy(data, position, b, off, count)
            position += count
            return count
        }
    }

    private companion object {
        private const val MB = 1024 * 1024
        private const val EIGHT_MB = 8 * MB
        private const val FOUR_MB = 4 * MB
        private const val TWELVE_MB = 12 * MB
        private const val URL = "https://example.test/update.apk"
        private const val ETAG = "\"v1\""
    }
}
