package com.crow.mangax.network.okhttp

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class MangaXProgressFactoryTest {
    private val handles = mutableListOf<MangaXProgressFactory>()
    private val url = "https://example.test/image"

    private fun subscribe(
        key: String = url,
        listener: MangaXProgressListener,
    ): MangaXProgressFactory = MangaXProgressFactory.createProgressListener(key, listener).also { handles.add(it) }

    private fun capture(key: String = url): MangaXProgressResponseBody.InternalProgressListener =
        requireNotNull(MangaXProgressFactory.takeProgressListener(key))

    @After
    fun release() {
        handles.forEach { it.remove() }
    }

    @Test
    fun requestsOwnSeparateSubscriptionsEvenWhenResponsesArriveInReverse() {
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        val a = subscribe { _, _, percent, _, _ -> first.add(percent) }
        val requestA = capture()
        subscribe { _, _, percent, _, _ -> second.add(percent) }
        val requestB = capture()
        requestB.onProgress(url, 8, 10)
        requestA.onProgress(url, 2, 10)
        assertEquals(listOf(20), first)
        assertEquals(listOf(80), second)
        subscribe { _, _, _, _, _ -> }
        a.remove()
        assertTrue(MangaXProgressFactory.takeProgressListener(url) != null)
        requestA.onProgress(url, 10, 10)
        assertEquals(listOf(20), first)
    }

    @Test
    fun oneRequestBroadcastsUntilEachHandleIsReleased() {
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        val a = subscribe { _, _, percent, _, _ -> first.add(percent) }
        val b = subscribe { _, _, percent, _, _ -> second.add(percent) }
        val request = capture()
        assertNull(MangaXProgressFactory.takeProgressListener(url))
        request.onProgress(url, 2, 10)
        a.remove()
        request.onProgress(url, 5, 10)
        b.remove()
        request.onProgress(url, 10, 10)
        assertEquals(listOf(20), first)
        assertEquals(listOf(20, 50), second)
    }

    @Test
    fun callbackCanRemoveItself() {
        val events = mutableListOf<String>()
        lateinit var first: MangaXProgressFactory
        first =
            subscribe { _, _, _, _, _ ->
                events.add("first")
                first.remove()
            }
        subscribe { _, _, _, _, _ -> events.add("second") }
        val request = capture()
        request.onProgress(url, 1, 2)
        request.onProgress(url, 2, 2)
        assertEquals(listOf("first", "second", "second"), events)
    }

    @Test
    fun unknownLengthAndOtherAddressesRemainIndependent() {
        val events = mutableListOf<Pair<Boolean, Int>>()
        val other = mutableListOf<Int>()
        subscribe { _, complete, percent, _, _ -> events.add(complete to percent) }
        val otherUrl = "https://example.test/other"
        subscribe(otherUrl) { _, _, percent, _, _ -> other.add(percent) }
        val request = capture()
        request.onProgress(url, -1, -1)
        request.onProgress(url, 7, -1)
        request.onProgress(url, 10, 10)
        request.onProgress(url, 0, 0)
        assertEquals(listOf(false to 0, false to 0, true to 100, true to 100), events)
        assertTrue(other.isEmpty())
        capture(otherUrl).onProgress(otherUrl, 1, 2)
        assertEquals(listOf(50), other)
    }

    @Test
    fun registrationUsesNetworkUrlNormalization() {
        val events = mutableListOf<Int>()
        subscribe("HTTPS://EXAMPLE.TEST:443/a b") { _, _, percent, _, _ -> events.add(percent) }
        val normalized = "https://example.test/a%20b"
        capture(normalized).onProgress(normalized, 1, 2)
        assertEquals(listOf(50), events)
        val empty = subscribe("") { _, _, _, _, _ -> }
        val local = subscribe("file:///tmp/image") { _, _, _, _, _ -> }
        empty.remove()
        local.remove()
        assertNull(MangaXProgressFactory.takeProgressListener(""))
        assertNull(MangaXProgressFactory.takeProgressListener("file:///tmp/image"))
    }

    @Test
    fun concurrentCaptureDoesNotClaimLaterRegistrations() {
        val captured = CountDownLatch(1)
        val registered = CountDownLatch(1)
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        subscribe { _, _, percent, _, _ -> first.add(percent) }
        val worker =
            FutureTask {
                try {
                    val request = capture()
                    captured.countDown()
                    check(registered.await(5, TimeUnit.SECONDS))
                    request.onProgress(url, 4, 10)
                } finally {
                    captured.countDown()
                }
            }
        Thread(worker).apply {
            isDaemon = true
            start()
        }
        try {
            assertTrue(captured.await(5, TimeUnit.SECONDS))
            subscribe { _, _, percent, _, _ -> second.add(percent) }
            registered.countDown()
            worker.get(5, TimeUnit.SECONDS)
        } finally {
            registered.countDown()
            worker.cancel(true)
        }
        capture().onProgress(url, 6, 10)
        assertEquals(listOf(40), first)
        assertEquals(listOf(60), second)
    }

    @Test
    fun removingOneWaitingHandlePreservesTheOthers() {
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        subscribe { _, _, percent, _, _ -> first.add(percent) }
        val removed = subscribe { _, _, _, _, _ -> }
        subscribe { _, _, percent, _, _ -> second.add(percent) }
        removed.remove()
        capture().onProgress(url, 5, 10)
        assertEquals(listOf(50), first)
        assertEquals(listOf(50), second)
    }

    @Test
    fun removingUnclaimedLastHandleReleasesAddress() {
        val handle = subscribe { _, _, _, _, _ -> }
        handle.remove()
        assertNull(MangaXProgressFactory.takeProgressListener(url))
    }
}
