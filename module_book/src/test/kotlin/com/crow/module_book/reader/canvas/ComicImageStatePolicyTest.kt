package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException

class ComicImageStatePolicyTest {
    @Test
    fun progressKnownPercentageDeduplicates() {
        val policy = ComicImageProgressPolicy()
        val first = policy.onProgress(percentage = 25, bytesRead = 100L, totalBytes = 400L)
        assertEquals(ComicImageProgressUpdate.KnownPercentage(25, 0.25f), first)
        assertNull(policy.onProgress(percentage = 25, bytesRead = 200L, totalBytes = 400L))
        val next = policy.onProgress(percentage = 50, bytesRead = 200L, totalBytes = 400L)
        assertEquals(ComicImageProgressUpdate.KnownPercentage(50, 0.5f), next)
    }

    @Test
    fun progressZeroPercentWithKnownTotalIsDeterminate() {
        val policy = ComicImageProgressPolicy()
        assertEquals(
            ComicImageProgressUpdate.KnownPercentage(0, 0f),
            policy.onProgress(percentage = 0, bytesRead = 0L, totalBytes = 1024L),
        )
        assertNull(policy.onProgress(percentage = 0, bytesRead = 512L, totalBytes = 1024L))
    }

    @Test
    fun progressUnknownLengthThrottlesByByteStep() {
        val policy = ComicImageProgressPolicy(unknownByteStep = 1024L)
        assertNull(policy.onProgress(percentage = 0, bytesRead = 0L, totalBytes = 0L))
        assertEquals(
            ComicImageProgressUpdate.UnknownBytes(128L),
            policy.onProgress(percentage = 0, bytesRead = 128L, totalBytes = -1L),
        )
        assertNull(policy.onProgress(percentage = 0, bytesRead = 1024L, totalBytes = -1L))
        assertEquals(
            ComicImageProgressUpdate.UnknownBytes(1152L),
            policy.onProgress(percentage = 0, bytesRead = 1152L, totalBytes = -1L),
        )
        assertNull(policy.onProgress(percentage = 0, bytesRead = 1152L, totalBytes = -1L))
    }

    @Test
    fun progressNewListenerReportsFirstPercentage() {
        val firstListener = ComicImageProgressPolicy()
        assertEquals(
            ComicImageProgressUpdate.KnownPercentage(25, 0.25f),
            firstListener.onProgress(percentage = 25, bytesRead = 100L, totalBytes = 400L),
        )
        assertNull(firstListener.onProgress(percentage = 25, bytesRead = 200L, totalBytes = 400L))
        val newListener = ComicImageProgressPolicy()
        assertEquals(
            ComicImageProgressUpdate.KnownPercentage(25, 0.25f),
            newListener.onProgress(percentage = 25, bytesRead = 100L, totalBytes = 400L),
        )
    }

    @Test
    fun receivedBytesFormattingUsesShortUnits() {
        assertEquals("512 B", formatComicReceivedBytes(512L))
        assertEquals("2 KB", formatComicReceivedBytes(2048L))
        assertEquals("1.5 MB", formatComicReceivedBytes(1536L * 1024L))
    }

    @Test
    fun failureClassificationCoversRemoteAndLocalCases() {
        assertEquals(
            ComicImageFailure.TIMEOUT,
            classifyComicImageFailure("https://example.invalid/a.jpg", SocketTimeoutException(), true, false),
        )
        assertEquals(
            ComicImageFailure.NETWORK,
            classifyComicImageFailure("https://example.invalid/a.jpg", ConnectException(), true, false),
        )
        assertEquals(
            ComicImageFailure.NETWORK,
            classifyComicImageFailure("https://example.invalid/a.jpg", UnknownHostException(), true, false),
        )
        assertEquals(
            ComicImageFailure.NETWORK,
            classifyComicImageFailure("https://example.invalid/a.jpg", SocketException(), true, false),
        )
        assertEquals(
            ComicImageFailure.NETWORK,
            classifyComicImageFailure("https://example.invalid/a.jpg", SSLException("tls"), true, false),
        )
        assertEquals(
            ComicImageFailure.IMAGE_UNREADABLE,
            classifyComicImageFailure("https://example.invalid/a.jpg", IOException(), true, false),
        )
        assertEquals(
            ComicImageFailure.IMAGE_UNREADABLE,
            classifyComicImageFailure("https://example.invalid/a.jpg", IllegalArgumentException(), true, false),
        )
        assertEquals(
            ComicImageFailure.IMAGE_UNREADABLE,
            classifyComicImageFailure("https://example.invalid/a.jpg", null, true, false),
        )
        assertEquals(
            ComicImageFailure.LOCAL_FILE_ERROR,
            classifyComicImageFailure("file:///tmp/a.jpg", IOException(), true, false),
        )
        assertEquals(
            ComicImageFailure.LOCAL_FILE_ERROR,
            classifyComicImageFailure("content://media/a", SocketTimeoutException(), true, false),
        )
        assertEquals(
            ComicImageFailure.LOCAL_FILE_ERROR,
            classifyComicImageFailure("/storage/a.jpg", FileNotFoundException(), true, false),
        )
        assertEquals(
            ComicImageFailure.REPAIR_RESTRICTED,
            classifyComicImageFailure("/storage/a.jpg", FileNotFoundException(), false, true),
        )
        assertEquals(
            ComicImageFailure.REPAIR_FAILED,
            classifyComicImageFailure("/storage/a.jpg", IOException(), true, true),
        )
    }

    @Test
    fun failureClassificationHandlesTimeoutInCauseChain() {
        val wrapped = IOException(SocketTimeoutException())
        assertEquals(
            ComicImageFailure.TIMEOUT,
            classifyComicImageFailure("https://example.invalid/a.jpg", wrapped, true, false),
        )
        assertEquals(
            ComicImageFailure.TIMEOUT,
            classifyComicImageFailure(
                "https://example.invalid/a.jpg",
                InterruptedIOException("timeout"),
                true,
                false,
            ),
        )
        assertEquals(
            ComicImageFailure.TIMEOUT,
            classifyComicImageFailure("https://example.invalid/a.jpg", TimeoutException(), true, false),
        )
    }

    @Test(expected = CancellationException::class)
    fun failureClassificationRethrowsCancellation() {
        classifyComicImageFailure(
            "https://example.invalid/a.jpg",
            CancellationException(),
            true,
            false,
        )
    }

    @Test(expected = CancellationException::class)
    fun failureClassificationRethrowsNestedCancellation() {
        classifyComicImageFailure(
            "https://example.invalid/a.jpg",
            IOException(CancellationException()),
            true,
            false,
        )
    }

    @Test(expected = CancellationException::class)
    fun failureClassificationPrefersNestedCancellationOverTimeout() {
        val timeoutWithCancellation =
            InterruptedIOException("timeout").apply {
                initCause(CancellationException())
            }
        classifyComicImageFailure(
            "/storage/a.jpg",
            timeoutWithCancellation,
            true,
            false,
        )
    }

    @Test
    fun onlyAbsoluteRawPathCanRepair() {
        assertTrue(canRepairComicPage("/storage/a.jpg"))
        assertFalse(canRepairComicPage("file:///storage/a.jpg"))
        assertFalse(canRepairComicPage("content://media/a"))
        assertFalse(canRepairComicPage("https://example.invalid/a.jpg"))
    }

    @Test
    fun localImagePathDetectionCoversLocalSchemes() {
        assertTrue(isLocalComicImagePath(" /storage/a.jpg "))
        assertTrue(isLocalComicImagePath("file:///storage/a.jpg"))
        assertTrue(isLocalComicImagePath("content://media/a"))
        assertFalse(isLocalComicImagePath("https://example.invalid/a.jpg"))
    }
}
