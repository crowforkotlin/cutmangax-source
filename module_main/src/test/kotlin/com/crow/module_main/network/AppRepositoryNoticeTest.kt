package com.crow.module_main.network

import com.crow.mangax.config.ConfigTransportUnavailable
import com.crow.module_main.model.config.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRepositoryNoticeTest {
    private val notice = Notice(version = 7, content = "更新")

    @Test
    fun freshSnapshotReturnsUncachedWithoutOnlineRequest() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(Result.success(notice)),
                    online = listOf(Result.failure(IllegalStateException("unexpected"))),
                )
            assertEquals(NoticeDisplay(notice, cached = false), harness.load())
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS), harness.ages)
            assertEquals(0, harness.onlineCalls)
        }

    @Test
    fun transportUnavailableFallsBackToVerifiedSnapshot() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(cacheMiss(), Result.success(notice)),
                    online = listOf(transportFailure()),
                )
            assertEquals(NoticeDisplay(notice, cached = true), harness.load())
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS, NOTICE_STALE_MAX_AGE_MS), harness.ages)
            assertEquals(1, harness.onlineCalls)
        }

    @Test
    fun validationFailureDoesNotFallBackOrRetry() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(cacheMiss()),
                    online = listOf(Result.failure(IllegalArgumentException("invalid"))),
                )
            assertNull(harness.load())
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS), harness.ages)
            assertEquals(1, harness.onlineCalls)
        }

    @Test
    fun transportUnavailableWithoutSnapshotRetriesOnce() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = null,
                    online = listOf(transportFailure(), Result.success(notice)),
                )
            assertEquals(NoticeDisplay(notice, cached = false), harness.load())
            assertEquals(emptyList<Long>(), harness.ages)
            assertEquals(2, harness.onlineCalls)
        }

    @Test
    fun transportUnavailableStopsAfterSingleRetry() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(cacheMiss(), cacheMiss()),
                    online = listOf(transportFailure(), transportFailure()),
                )
            assertNull(harness.load())
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS, NOTICE_STALE_MAX_AGE_MS), harness.ages)
            assertEquals(2, harness.onlineCalls)
        }

    @Test
    fun cancellationInsideFreshResultPropagates() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(Result.failure(CancellationException("cancelled"))),
                    online = listOf(Result.success(notice)),
                )
            assertCancellation(harness)
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS), harness.ages)
            assertEquals(0, harness.onlineCalls)
        }

    @Test
    fun cancellationInsideOnlineResultDoesNotFallBack() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = listOf(cacheMiss()),
                    online = listOf(Result.failure(CancellationException("cancelled"))),
                )
            assertCancellation(harness)
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS), harness.ages)
            assertEquals(1, harness.onlineCalls)
        }

    @Test
    fun cancellationInsideStaleResultDoesNotRetry() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached =
                        listOf(
                            cacheMiss(),
                            Result.failure(CancellationException("cancelled")),
                        ),
                    online = listOf(transportFailure()),
                )
            assertCancellation(harness)
            assertEquals(listOf(NOTICE_FRESH_MAX_AGE_MS, NOTICE_STALE_MAX_AGE_MS), harness.ages)
            assertEquals(1, harness.onlineCalls)
        }

    @Test
    fun cancellationInsideRetryResultPropagates() =
        runBlocking {
            val harness =
                DisplayHarness(
                    cached = null,
                    online =
                        listOf(
                            transportFailure(),
                            Result.failure(CancellationException("cancelled")),
                        ),
                )
            assertCancellation(harness)
            assertEquals(emptyList<Long>(), harness.ages)
            assertEquals(2, harness.onlineCalls)
        }

    private suspend fun assertCancellation(harness: DisplayHarness) {
        val error = runCatching { harness.load() }.exceptionOrNull()
        assertTrue(error is CancellationException)
    }

    private fun cacheMiss(): Result<Notice> = Result.failure(IllegalStateException("miss"))

    private fun transportFailure(): Result<Notice> = Result.failure(ConfigTransportUnavailable(java.io.IOException("offline")))

    private class DisplayHarness(
        private val cached: List<Result<Notice>>?,
        private val online: List<Result<Notice>>,
    ) {
        val ages = mutableListOf<Long>()
        var onlineCalls = 0
            private set
        private var cacheCalls = 0
        private var onlineIndex = 0

        suspend fun load(): NoticeDisplay? {
            val entries = cached
            val readCached: (suspend (Long) -> Result<Notice>)? =
                if (entries == null) {
                    null
                } else {
                    { maxAgeMillis ->
                        ages += maxAgeMillis
                        entries[cacheCalls++]
                    }
                }
            return loadNoticeForDisplay(
                readCached = readCached,
                loadOnline = {
                    onlineCalls++
                    online[onlineIndex++]
                },
                retryDelayMillis = 0L,
            )
        }
    }
}
