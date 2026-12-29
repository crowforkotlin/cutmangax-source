package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PrefetchTrackerTest {
    @Test fun lateCallbacksCannotRemoveReplacement() {
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(2) { cancelled.add(it) }
        val urls = setOf("page")
        val old = tracker.reserveWindow(urls).getValue("page")
        tracker.register("page", old, 1)
        tracker.reserveWindow(emptySet())
        val current = tracker.reserveWindow(urls).getValue("page")
        tracker.register("page", current, 2)
        tracker.onFinished("page", old, false)
        assertTrue(tracker.reserveWindow(urls).isEmpty())
        tracker.onFinished("page", old, true)
        tracker.onFinished("page", current, false)
        assertEquals(urls, tracker.reserveWindow(urls).keys)
        assertEquals(listOf(1), cancelled)
    }

    @Test fun clearingBeforeRegistrationCancelsOnlyLateHandle() {
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(2) { cancelled.add(it) }
        val old = tracker.reserveWindow(setOf("a")).getValue("a")
        tracker.clearAll()
        val current = tracker.reserveWindow(setOf("a")).getValue("a")
        tracker.register("a", old, 1)
        tracker.register("a", current, 2)
        assertEquals(listOf(1), cancelled)
        tracker.clearAll()
        assertEquals(listOf(1, 2), cancelled)
    }

    @Test fun synchronousSuccessIsDeduplicatedAndHistoryIsBounded() {
        val tracker = PrefetchTracker<Int>(1) {}
        for (url in listOf("a", "b")) {
            val ticket = tracker.reserveWindow(setOf(url)).getValue(url)
            tracker.onFinished(url, ticket, true)
            tracker.register(url, ticket, 1)
            assertTrue(tracker.reserveWindow(setOf(url)).isEmpty())
        }
        assertEquals(setOf("a"), tracker.reserveWindow(setOf("a", "b")).keys)
    }

    @Test fun windowQueueLimitsInFlightAndDeduplicatesActiveHits() {
        val started = mutableListOf<String>()
        val tracker = PrefetchTracker<Int>(8) {}
        val tickets =
            tracker.reserveWindow(setOf("a", "b", "c"), 2) { url, _ ->
                started.add(url)
            }
        assertEquals(setOf("a", "b", "c"), tickets.keys)
        assertEquals(listOf("a", "b"), started)

        tracker.reserveWindow(setOf("b", "c", "d"), 2) { url, _ ->
            started.add(url)
        }
        assertEquals(listOf("a", "b", "c"), started)

        tracker.onFinished("b", tickets.getValue("b"), true)
        assertEquals(listOf("a", "b", "c", "d"), started)
    }

    @Test fun lowMemoryLimitOneReleasesAndNeverRetriesFailedUrlAutomatically() {
        val started = mutableListOf<String>()
        val tracker = PrefetchTracker<Int>(8) {}
        val tickets =
            tracker.reserveWindow(setOf("a", "b", "c"), 1) { url, _ ->
                started.add(url)
            }
        assertEquals(listOf("a"), started)

        tracker.onFinished("a", tickets.getValue("a"), false)
        assertEquals(listOf("a", "b"), started)
        tracker.onFinished("b", tickets.getValue("b"), false)
        assertEquals(listOf("a", "b", "c"), started)
        tracker.onFinished("c", tickets.getValue("c"), true)
        assertEquals(listOf("a", "b", "c"), started)

        val retry =
            tracker.reserveWindow(setOf("a"), 1) { url, _ ->
                started.add(url)
            }
        assertEquals(setOf("a"), retry.keys)
        assertEquals(listOf("a", "b", "c", "a"), started)
    }

    @Test fun shrinkingOrReversingWindowCancelsObsoleteAndDropsQueued() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        val tickets =
            tracker.reserveWindow(setOf("a", "b", "c"), 2) { url, _ ->
                started.add(url)
            }
        tracker.register("a", tickets.getValue("a"), 1)
        tracker.register("b", tickets.getValue("b"), 2)

        val next =
            tracker.reserveWindow(setOf("d", "c"), 2) { url, _ ->
                started.add(url)
            }
        assertEquals(listOf(1, 2), cancelled)
        assertEquals(listOf("a", "b", "d", "c"), started)
        tracker.register("d", next.getValue("d"), 3)
        tracker.register("c", tickets.getValue("c"), 4)

        tracker.clearAll()
        assertEquals(listOf(1, 2, 3, 4), cancelled)
    }

    @Test fun capShrinkCancelsExcessActiveAndQueuesRemainingUrl() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        val tickets =
            tracker.reserveWindow(setOf("a", "b", "c"), 2) { url, _ ->
                started.add(url)
            }
        tracker.register("a", tickets.getValue("a"), 1)
        tracker.register("b", tickets.getValue("b"), 2)

        tracker.reserveWindow(setOf("a", "b", "c"), 1) { url, _ ->
            started.add(url)
        }
        assertEquals(listOf(2), cancelled)
        assertEquals(listOf("a", "b"), started)

        tracker.onFinished("a", tickets.getValue("a"), true)
        assertEquals(listOf("a", "b", "b"), started)
    }

    @Test fun synchronousSuccessDuringLaunchCancelsLateHandleWithoutDuplicate() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        var nextHandle = 0
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        tracker.reserveWindow(setOf("a", "b", "c"), 2) { url, ticket ->
            started.add(url)
            val handle = ++nextHandle
            if (url == "a") tracker.onFinished(url, ticket, true)
            tracker.register(url, ticket, handle)
        }
        assertEquals(listOf("a", "b", "c"), started)
        assertEquals(listOf(1), cancelled)
        tracker.clearAll()
        assertEquals(listOf(1, 2, 3), cancelled)
    }

    @Test fun launchExceptionReleasesSlotCancelsHandleAndSkipsRetry() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        tracker.reserveWindow(setOf("a", "b"), 1) { url, ticket ->
            started.add(url)
            if (url == "a") {
                tracker.register(url, ticket, 1)
                throw IllegalStateException("enqueue failed")
            }
            tracker.register(url, ticket, 2)
        }
        assertEquals(listOf("a", "b"), started)
        assertEquals(listOf(1), cancelled)
    }

    @Test fun reentrantWindowUpdateInsideLaunchDropsStaleQueue() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        var nextHandle = 0
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        tracker.reserveWindow(setOf("a", "b"), 2) { url, ticket ->
            started.add(url)
            val handle = ++nextHandle
            if (url == "a") {
                tracker.reserveWindow(setOf("c"), 2) { nextUrl, nextTicket ->
                    started.add(nextUrl)
                    tracker.register(nextUrl, nextTicket, ++nextHandle)
                }
            }
            tracker.register(url, ticket, handle)
        }
        assertEquals(listOf("a", "c"), started)
        assertEquals(listOf(1), cancelled)
    }

    @Test fun reentrantClearInsideLaunchStopsQueueAndCancelsLateHandle() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        var nextHandle = 0
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        tracker.reserveWindow(setOf("a", "b"), 2) { url, ticket ->
            started.add(url)
            val handle = ++nextHandle
            if (url == "a") tracker.clearAll()
            tracker.register(url, ticket, handle)
        }
        assertEquals(listOf("a"), started)
        assertEquals(listOf(1), cancelled)
    }

    @Test fun delayedRegistrationAfterFinishOrClearIsCancelled() {
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        val tickets = tracker.reserveWindow(setOf("a", "b"), 2) { _, _ -> }
        tracker.onFinished("a", tickets.getValue("a"), true)
        tracker.register("a", tickets.getValue("a"), 1)
        assertEquals(listOf(1), cancelled)
        tracker.clearAll()
        tracker.register("b", tickets.getValue("b"), 2)
        assertEquals(listOf(1, 2), cancelled)
    }

    @Test fun staleCallbacksAfterClearCannotAffectReplacementTicket() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }
        val oldTickets =
            tracker.reserveWindow(setOf("a"), 2) { url, _ ->
                started.add(url)
            }
        tracker.register("a", oldTickets.getValue("a"), 1)
        tracker.clearAll()

        val newTickets =
            tracker.reserveWindow(setOf("a"), 2) { url, _ ->
                started.add(url)
            }
        tracker.register("a", newTickets.getValue("a"), 2)
        tracker.onFinished("a", oldTickets.getValue("a"), false)
        tracker.onFinished("a", oldTickets.getValue("a"), true)
        assertEquals(listOf("a", "a"), started)
        assertEquals(listOf(1), cancelled)

        tracker.onFinished("a", newTickets.getValue("a"), false)
        tracker.reserveWindow(setOf("a"), 2) { url, _ ->
            started.add(url)
        }
        assertEquals(listOf("a", "a", "a"), started)
    }

    @Test fun emptyWindowClearsQueuedAndInFlightButPreservesSuccessHistory() {
        val started = mutableListOf<String>()
        val cancelled = mutableListOf<Int>()
        val tracker = PrefetchTracker<Int>(8) { cancelled.add(it) }

        val done =
            tracker.reserveWindow(setOf("done"), 1) { url, _ ->
                started.add(url)
            }
        tracker.register("done", done.getValue("done"), 1)
        tracker.onFinished("done", done.getValue("done"), true)

        val current =
            tracker.reserveWindow(setOf("active", "queued"), 1) { url, _ ->
                started.add(url)
            }
        tracker.register("active", current.getValue("active"), 2)
        assertEquals(listOf("done", "active"), started)

        val cleared =
            tracker.reserveWindow(emptySet(), 1) { url, _ ->
                started.add(url)
            }
        assertTrue(cleared.isEmpty())
        assertEquals(listOf(2), cancelled)
        assertEquals(listOf("done", "active"), started)

        val next =
            tracker.reserveWindow(setOf("done", "active", "queued"), 1) { url, _ ->
                started.add(url)
            }
        assertEquals(setOf("active", "queued"), next.keys)
        assertEquals(listOf("done", "active", "active"), started)
        tracker.onFinished("active", next.getValue("active"), false)
        assertEquals(listOf("done", "active", "active", "queued"), started)
    }

    @Test fun deferredCancellationStillReleasesDrainForLaterWindow() {
        val tracker = PrefetchTracker<Int>(8) {}
        val cancellation = CancellationException("cancel")
        try {
            tracker.reserveWindow(setOf("a"), 2) { _, _ -> throw cancellation }
            fail("expected cancellation")
        } catch (expected: CancellationException) {
            assertTrue(expected === cancellation)
        }
        val started = mutableListOf<String>()
        val tickets =
            tracker.reserveWindow(setOf("b"), 1) { url, _ ->
                started.add(url)
            }
        assertEquals(setOf("b"), tickets.keys)
        assertEquals(listOf("b"), started)
    }

    @Test fun launchErrorStillReleasesDrainForNextWindow() {
        val tracker = PrefetchTracker<Int>(8) {}
        try {
            tracker.reserveWindow(setOf("a"), 2) { _, _ -> throw AssertionError("launch failed") }
            fail("expected launch failure")
        } catch (expected: AssertionError) {
            assertEquals("launch failed", expected.message)
        }
        val started = mutableListOf<String>()
        val tickets =
            tracker.reserveWindow(setOf("b"), 1) { url, _ ->
                started.add(url)
            }
        assertEquals(setOf("b"), tickets.keys)
        assertEquals(listOf("b"), started)
    }

    @Test fun concurrentWindowsWithSynchronousCallbacksDoNotLoseQueue() {
        val tracker = PrefetchTracker<Int>(64) {}
        val launched = ConcurrentLinkedQueue<String>()
        val threads = 4
        val iterations = 50
        val executor = Executors.newFixedThreadPool(threads)
        try {
            val start = CountDownLatch(1)
            val futures =
                (0 until threads).map {
                    executor.submit {
                        start.await()
                        repeat(iterations) {
                            tracker.reserveWindow(setOf("a", "b", "c"), 2) { url, ticket ->
                                launched.add(url)
                                tracker.register(url, ticket, url.hashCode())
                                tracker.onFinished(url, ticket, false)
                            }
                        }
                    }
                }
            start.countDown()
            futures.forEach { it.get(10, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
        tracker.reserveWindow(setOf("sentinel"), 1) { url, ticket ->
            launched.add(url)
            tracker.register(url, ticket, url.hashCode())
            tracker.onFinished(url, ticket, false)
        }
        assertTrue(launched.contains("sentinel"))
    }
}

/**
 * 测试内小包装：复用三参窗口实现单参调用语义，生产只保留一个队列。
 */
private fun PrefetchTracker<Int>.reserveWindow(urls: Set<String>): Map<String, Any> = reserveWindow(urls, Int.MAX_VALUE) { _, _ -> }
