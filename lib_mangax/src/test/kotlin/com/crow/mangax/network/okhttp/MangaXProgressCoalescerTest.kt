package com.crow.mangax.network.okhttp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MangaXProgressCoalescerTest {
    private class Fixture(
        length: Long,
    ) {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val events = mutableListOf<Pair<Long, Long>>()
        val progress =
            MangaXProgressCoalescer(length, { queue.add(it) }) { read, total ->
                events.add(read to total)
            }

        fun dispatch() {
            checkNotNull(queue.poll()).run()
        }
    }

    @Test
    fun frequentReadsKeepOneNotificationAndDeliverFinalValueOnce() {
        val fixture = Fixture(1000L)
        repeat(1000) { fixture.progress.onRead(1L) }
        fixture.progress.onRead(-1L)
        assertEquals(1, fixture.queue.size)
        fixture.dispatch()
        assertEquals(listOf(1000L to 1000L), fixture.events)
        fixture.progress.onRead(-1L)
        assertTrue(fixture.queue.isEmpty())
    }

    @Test
    fun knownLengthCompletesBeforeEofWithoutRepeating() {
        val fixture = Fixture(10L)
        fixture.progress.onRead(4L)
        fixture.dispatch()
        fixture.progress.onRead(6L)
        fixture.dispatch()
        fixture.progress.onRead(-1L)
        assertEquals(listOf(4L to 10L, 10L to 10L), fixture.events)
        assertTrue(fixture.queue.isEmpty())
    }

    @Test
    fun unknownAndZeroLengthsCompleteOnlyAtEof() {
        for (length in listOf(-1L, 0L)) {
            val fixture = Fixture(length)
            fixture.progress.onRead(3L)
            fixture.dispatch()
            fixture.progress.onRead(0L)
            assertTrue(fixture.queue.isEmpty())
            fixture.progress.onRead(-1L)
            fixture.dispatch()
            fixture.progress.onRead(-1L)
            assertEquals(listOf(3L to -1L, 3L to 3L), fixture.events)
            assertTrue(fixture.queue.isEmpty())
        }
    }

    @Test
    fun emptyUnknownLengthCompletesAtEof() {
        val fixture = Fixture(0L)
        fixture.progress.onRead(0L)
        assertTrue(fixture.queue.isEmpty())
        fixture.progress.onRead(-1L)
        fixture.dispatch()
        assertEquals(listOf(0L to 0L), fixture.events)
    }

    @Test
    fun shortKnownLengthDoesNotReportCompletion() {
        val fixture = Fixture(10L)
        fixture.progress.onRead(4L)
        fixture.dispatch()
        fixture.progress.onRead(-1L)
        assertEquals(listOf(4L to 10L), fixture.events)
        assertTrue(fixture.queue.isEmpty())
    }

    @Test
    fun updatesDuringCallbackAreDeliveredOnNextDispatch() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val events = mutableListOf<Pair<Long, Long>>()
        lateinit var progress: MangaXProgressCoalescer
        progress =
            MangaXProgressCoalescer(10L, { queue.add(it) }) { read, total ->
                events.add(read to total)
                if (read == 2L) {
                    progress.onRead(3L)
                    progress.onRead(5L)
                    assertTrue(queue.isEmpty())
                }
            }
        progress.onRead(2L)
        val first = checkNotNull(queue.poll())
        first.run()
        val second = checkNotNull(queue.poll())
        assertSame(first, second)
        second.run()
        assertEquals(listOf(2L to 10L, 10L to 10L), events)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun concurrentUpdateDuringDispatchDoesNotLoseTerminalNotification() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val started = CountDownLatch(1)
        val updated = CountDownLatch(1)
        val events = mutableListOf<Pair<Long, Long>>()
        val progress =
            MangaXProgressCoalescer(10L, { queue.add(it) }) { read, total ->
                events.add(read to total)
                if (read == 1L) {
                    started.countDown()
                    assertTrue(updated.await(5, TimeUnit.SECONDS))
                }
            }
        val worker =
            thread(isDaemon = true) {
                if (started.await(5, TimeUnit.SECONDS)) {
                    repeat(9) { progress.onRead(1L) }
                }
                updated.countDown()
            }
        progress.onRead(1L)
        checkNotNull(queue.poll()).run()
        worker.join(5000)
        assertEquals(1, queue.size)
        checkNotNull(queue.poll()).run()
        progress.onRead(-1L)
        assertEquals(listOf(1L to 10L, 10L to 10L), events)
        assertTrue(queue.isEmpty())
    }
}
