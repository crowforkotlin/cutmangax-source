package com.crow.module_home.ui.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationOwnershipTest {
    @Test
    fun oldCompletionCannotClearNewLoadingOrWriteAfterRefresh() =
        runBlocking {
            val ownership = RecommendationOwnership()
            val old = ownership.begin()
            val release = CompletableDeferred<Unit>()
            var loading = true
            var writes = 0
            val request =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        withContext(NonCancellable) {
                            release.await()
                            if (ownership.owns(old)) writes++
                        }
                    } finally {
                        ownership.finish(old) { loading = false }
                    }
                }
            ownership.attach(old, request)
            ownership.invalidate()
            val current = ownership.begin()
            val nextJob = Job()
            ownership.attach(current, nextJob)
            release.complete(Unit)
            request.join()
            assertTrue(request.isCancelled)
            assertEquals(0, writes)
            assertTrue(loading)
            assertTrue(ownership.owns(current))
            assertFalse(ownership.owns(old))
            ownership.invalidate()
            assertTrue(nextJob.isCancelled)
        }

    @Test
    fun currentRequestRetainsOwnershipUntilReplacement() {
        val ownership = RecommendationOwnership()
        val token = ownership.begin()
        assertTrue(ownership.owns(token))
        val next = ownership.begin()
        assertFalse(ownership.owns(token))
        assertTrue(ownership.owns(next))
        var released = false
        assertFalse(ownership.finish(token) { released = true })
        assertFalse(released)
        assertTrue(ownership.finish(next) { released = true })
        assertTrue(released)
    }

    @Test
    fun loadSignalsCoverEmptyRefreshRetryAndFurtherPages() {
        assertEquals(0, recommendationLoadSignal(0, -1, true))
        assertEquals(-1, recommendationLoadSignal(1, -1, true))
        assertEquals(-1, recommendationLoadSignal(10, 7, true, distance = 2))
        assertEquals(10, recommendationLoadSignal(10, 8, true, distance = 2))
        assertEquals(-1, recommendationLoadSignal(0, -1, false))
        assertEquals(10, recommendationLoadSignal(10, 5, true))
        assertEquals(-1, recommendationLoadSignal(20, 5, true))
        assertEquals(20, recommendationLoadSignal(20, 15, true))
        assertEquals(30, recommendationLoadSignal(30, 25, true))
    }

    @Test
    fun staleExceptionCannotFailOrContinueCurrentRequest() =
        runBlocking {
            val ownership = RecommendationOwnership()
            val old = ownership.begin()
            val release = CompletableDeferred<Unit>()
            var failed = false
            var continued = false
            val request =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    withContext(NonCancellable) {
                        release.await()
                        try {
                            error("旧请求失败")
                        } catch (_: IllegalStateException) {
                            ownership.ifOwned(old) { failed = true }
                            ownership.ifOwned(old) { continued = true }
                        }
                    }
                }
            ownership.attach(old, request)
            ownership.invalidate()
            val current = ownership.begin()
            release.complete(Unit)
            request.join()
            assertTrue(ownership.owns(current))
            assertFalse(failed)
            assertFalse(continued)
        }
}
