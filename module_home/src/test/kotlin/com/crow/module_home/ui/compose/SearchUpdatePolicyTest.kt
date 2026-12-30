package com.crow.module_home.ui.compose

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUpdatePolicyTest {
    @Test
    fun parsesVerifiedFormatsAndRejectsMissingOrInvalidDates() {
        val day = parseSearchTime("2026-12-30")!!
        val time = parseSearchTime("2026-12-30 01:00:00")!!
        assertEquals(3_600_000L, time.millis - day.millis)
        assertNull(parseSearchTime(null))
        assertNull(parseSearchTime("2026-02-30"))
    }

    @Test
    fun cacheIsScopedByTypeAndExpires() {
        var now = 0L
        val cache = SearchTimeCache { now }
        val key = SearchTimeKey(0, "a")
        val time = parseSearchTime("2026-12-30")!!
        cache.put(key, time)
        assertEquals(time, cache.get(key))
        assertNull(cache.get(SearchTimeKey(1, "a")))
        now = 300_000L
        assertNull(cache.get(key))
    }

    @Test
    fun batchIsBoundedAndMissingDatesDoNotBlockLaterItems() =
        runBlocking {
            val keys = (0..15).map { SearchTimeKey(0, it.toString()) }
            val result = fetchSearchTimes(keys, SearchTimeCache()) { if (it.path == "0") null else "2026-12-30" }
            assertFalse(result.failed)
            assertEquals(10, result.completed.size)
            assertTrue(result.completed.containsKey(keys[0]))
            assertNull(result.completed[keys[0]])
        }

    @Test
    fun networkFailureStopsBatchAndLeavesUnfinishedItemsForRetry() =
        runBlocking {
            val keys = (0..15).map { SearchTimeKey(1, it.toString()) }
            val result = fetchSearchTimes(keys, SearchTimeCache()) { throw IllegalStateException() }
            assertTrue(result.failed)
            assertTrue(result.completed.isEmpty())
        }
}
