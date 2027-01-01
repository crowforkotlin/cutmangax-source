package com.crow.module_home.ui.compose

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUpdatePolicyTest {
    @Test
    fun knownTimesDistinguishMissingNullAndCachedValues() {
        val keys = (0..4).map { SearchTimeKey(0, it.toString()) }
        val date = SearchTime("2026-12-30", 1L)
        val stored = mapOf(keys[0] to date, keys[1] to null)
        val cache = mapOf(keys[2] to date)
        val known = knownSearchTimes(keys, stored, cache::get)
        assertEquals(setOf(keys[0], keys[1], keys[2]), known.keys)
        assertNull(known[keys[1]])
        assertEquals(listOf(keys[3], keys[4]), keys.filterNot { it in known })
        // 失败未返回的键继续留在下一批，重试成功后才计入已检查。
        val retried = knownSearchTimes(keys, stored + (keys[3] to date), cache::get)
        assertEquals(listOf(keys[4]), keys.filterNot { it in retried })
    }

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
