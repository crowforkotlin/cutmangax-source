package com.crow.module_main.ui.viewmodel

import com.crow.module_main.model.config.Changelog
import com.crow.module_main.model.config.Release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ReleaseHistoryTest {
    private val version = Release(versionCode = 5, versionName = "1.1.0")

    @Test
    fun bothEntriesAndRepeatedRefreshShareOneActiveRequest() =
        runBlocking {
            var calls = 0
            val pending = CompletableDeferred<Result<Changelog>>()
            val history =
                ReleaseHistory(this) {
                    calls++
                    pending.await()
                }
            assertTrue(history.state.value.loading)
            history.load()
            history.load()
            history.load(refresh = true)
            yield()
            assertEquals(1, calls)
            assertEquals(HistoryLoad.LOADING, history.state.value.load)
            pending.complete(Result.success(Changelog(listOf(version))))
            yield()
            history.load()
            yield()
            assertEquals(1, calls)
            assertEquals(ReleaseHistoryState(HistoryLoad.READY, listOf(version)), history.state.value)
        }

    @Test
    fun initialFailureCanRetryAndRealEmptyHistoryStaysEmptyOnReentry() =
        runBlocking {
            var calls = 0
            val history =
                ReleaseHistory(this) {
                    if (calls++ == 0) Result.failure(IOException("offline")) else Result.success(Changelog())
                }
            history.load()
            yield()
            assertTrue(history.state.value.failed)
            assertFalse(history.state.value.loading)
            history.load(refresh = true)
            assertFalse(history.state.value.failed)
            yield()
            assertEquals(ReleaseHistoryState(HistoryLoad.READY), history.state.value)
            history.load()
            yield()
            assertEquals(2, calls)
        }

    @Test
    fun failedRefreshKeepsReadableEntriesUntilRetrySucceeds() =
        runBlocking {
            val order = listOf(version, Release(versionCode = 7))
            var calls = 0
            val history =
                ReleaseHistory(this) {
                    when (calls++) {
                        0 -> Result.success(Changelog(order))
                        1 -> throw IOException("offline")
                        else -> Result.success(Changelog(listOf(version)))
                    }
                }
            history.load()
            yield()
            history.load(refresh = true)
            assertEquals(order, history.state.value.releases)
            yield()
            assertEquals(ReleaseHistoryState(HistoryLoad.FAILED, order), history.state.value)
            history.load(refresh = true)
            yield()
            assertEquals(ReleaseHistoryState(HistoryLoad.READY, listOf(version)), history.state.value)
        }

    @Test
    fun cancellationIsNotReportedAsFailedHistory() =
        runBlocking {
            val history = ReleaseHistory(this) { Result.failure(CancellationException()) }
            history.load()
            yield()
            assertEquals(ReleaseHistoryState(), history.state.value)
        }
}
