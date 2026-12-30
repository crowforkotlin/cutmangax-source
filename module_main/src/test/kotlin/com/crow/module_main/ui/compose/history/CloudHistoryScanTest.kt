package com.crow.module_main.ui.compose.history

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CloudHistoryScanTest {
    @Test
    fun oversizedPageLeavesProgressUnchanged() =
        runBlocking {
            val state = CloudHistoryScan<String>().advance(listOf("a", "b"), 2, { it }, { true })
            try {
                runCloudHistoryScan(
                    initial = state,
                    limit = 2,
                    fetch = { listOf("c", "d", "e") },
                    key = { it },
                    matches = { true },
                    onPage = { error("Unexpected publication") },
                    pause = {},
                )
                error("Expected invalid page")
            } catch (_: IllegalArgumentException) {
                assertEquals(2, state.offset)
                assertEquals(listOf("a", "b"), state.matches)
            }
        }

    @Test
    fun cancelledScanCanResumeWithoutDuplicates() =
        runBlocking {
            val state = CloudHistoryScan<String>()
            val paused = CompletableDeferred<Unit>()
            val job =
                launch {
                    runCloudHistoryScan(
                        initial = state,
                        limit = 2,
                        fetch = { listOf("a", "b") },
                        key = { it },
                        matches = { true },
                        onPage = {},
                        pause = {
                            paused.complete(Unit)
                            awaitCancellation()
                        },
                    )
                }
            paused.await()
            job.cancelAndJoin()
            runCloudHistoryScan(
                initial = state,
                limit = 2,
                fetch = { offset -> if (offset == 2) listOf("b", "c") else emptyList() },
                key = { it },
                matches = { true },
                onPage = {},
                pause = {},
            )
            assertEquals(listOf("a", "b", "c"), state.matches)
        }

    @Test
    fun memoryRejectsStaleQueriesAndAccounts() {
        val memory = CloudHistoryMemory<String>()
        val old = memory.load("one", "token", "first")
        old.advance(listOf("a"), 2, { it }, { true })
        assertEquals(listOf("a"), memory.load("one", "token", "first").matches)
        val next = memory.load("two", "token", "first")
        old.advance(listOf("b"), 2, { it }, { true })
        assertEquals(0, next.offset)
        assertEquals(0, memory.load("two", "token", "second").offset)
        assertEquals(0, memory.load("two", "other", "second").offset)
    }

    @Test
    fun scansAcrossPagesAndDeduplicatesBeforeMatching() {
        var state = CloudHistoryScan<String>()
        state = state.advance(listOf("a", "b"), 2, { it }, { it != "a" })
        assertEquals(2, state.offset)
        assertEquals(listOf("b"), state.matches)
        state = state.advance(listOf("b", "c"), 2, { it }, { true })
        assertEquals(listOf("b", "c"), state.matches)
        assertEquals(4, state.offset)
        state = state.advance(listOf("c", "b"), 2, { it }, { true })
        assertEquals(CloudScanEnd.REPEATED_PAGE, state.end)
    }

    @Test
    fun emptyAndBoundedPagesTerminateWithoutTrustingTotal() {
        val empty = CloudHistoryScan<String>().advance(emptyList(), 2, { it }, { true })
        assertEquals(CloudScanEnd.EMPTY, empty.end)
        val short = CloudHistoryScan<String>().advance(listOf("a"), 2, { it }, { true })
        assertNull(short.end)
        assertEquals(1, short.offset)
        val bounded = CloudHistoryScan<String>().advance(listOf("a", "b"), 2, { it }, { true }, maxPages = 1)
        assertEquals(CloudScanEnd.LIMIT, bounded.end)
    }

    @Test
    fun failureRetainsProgressAndRetryStartsAtFailedOffset() =
        runBlocking {
            var state = CloudHistoryScan<String>()
            val offsets = mutableListOf<Int>()
            try {
                runCloudHistoryScan(
                    initial = state,
                    limit = 2,
                    fetch = { offset ->
                        offsets.add(offset)
                        if (offset == 0) listOf("a", "b") else throw IOException("offline")
                    },
                    key = { it },
                    matches = { true },
                    onPage = { state = it },
                    pause = {},
                )
            } catch (_: IOException) {
                assertEquals(2, state.offset)
            }
            runCloudHistoryScan(
                initial = state,
                limit = 2,
                fetch = { offset ->
                    offsets.add(offset)
                    emptyList()
                },
                key = { it },
                matches = { true },
                onPage = { state = it },
                pause = {},
            )
            assertEquals(listOf(0, 2, 2), offsets)
            assertEquals(listOf("a", "b"), state.matches)
            assertEquals(CloudScanEnd.EMPTY, state.end)
        }

    @Test
    fun cancellationDoesNotPublishAnInFlightPage() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            var published = false
            val job =
                launch {
                    runCloudHistoryScan<String>(
                        initial = CloudHistoryScan(),
                        limit = 2,
                        fetch = {
                            started.complete(Unit)
                            awaitCancellation()
                        },
                        key = { it },
                        matches = { true },
                        onPage = { published = true },
                        pause = {},
                    )
                }
            started.await()
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            assertNull(CloudHistoryScan<String>().end)
            assertEquals(false, published)
        }
}
