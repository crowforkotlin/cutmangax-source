package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
