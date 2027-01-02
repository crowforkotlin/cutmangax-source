package com.crow.module_main.ui.viewmodel

import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.network.UpdateCheck
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpdateMonitorTest {
    private val result = UpdateCheck(UpdateInfo(latest = Release(versionCode = 9)), partial = false, hasUpdate = true)

    @Test
    fun checksOnFirstForegroundAndOnlyWhenDueAfterResuming() =
        runBlocking {
            var now = 100L
            var checks = 0
            val monitor =
                UpdateMonitor({
                    checks++
                    Result.success(result)
                }, { now })
            val enabled = MutableStateFlow(true)
            val first = launch { monitor.monitor(enabled) }
            val pending = withTimeout(2000) { monitor.pending.filterNotNull().first() }
            assertFalse(pending.manual)
            assertEquals(1, checks)
            first.cancelAndJoin()
            assertEquals(result, monitor.pending.value?.check)
            monitor.consume(pending)
            assertEquals(pending, monitor.lastCheck.value)
            now += 4 * 60 * 60_000L - 1
            assertEquals(1L, monitor.remainingDelayMillis())
            now++
            val resumed = launch { monitor.monitor(enabled) }
            withTimeout(2000) { monitor.pending.filterNotNull().first() }
            resumed.cancelAndJoin()
            assertEquals(2, checks)
        }

    @Test
    fun automaticNoUpdateOrFailureOnlyChangesSettingsStatus() =
        runBlocking {
            val nothingNew = result.copy(hasUpdate = false)
            listOf(Result.success(nothingNew), Result.failure(IOException("offline"))).forEach { response ->
                val monitor = UpdateMonitor({ response }, { 0L })
                val job = launch { monitor.monitor(MutableStateFlow(true)) }
                val status = withTimeout(2000) { monitor.lastCheck.filterNotNull().first() }
                assertEquals(response.getOrNull(), status.check)
                assertFalse(status.manual)
                assertNull(monitor.pending.value)
                job.cancelAndJoin()
            }
        }

    @Test
    fun switchingOffCancelsAnInFlightCheckAndManualStillWorks() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            var count = 0
            val monitor =
                UpdateMonitor(
                    check = {
                        if (++count == 1) {
                            started.complete(Unit)
                            try {
                                awaitCancellation()
                            } finally {
                                cancelled.complete(Unit)
                            }
                        }
                        Result.success(result)
                    },
                    elapsed = { 0L },
                )
            val enabled = MutableStateFlow(false)
            val job = launch { monitor.monitor(enabled) }
            yield()
            assertEquals(0, count)
            enabled.value = true
            withTimeout(2000) { started.await() }
            enabled.value = false
            withTimeout(2000) { cancelled.await() }
            assertNull(monitor.pending.value)
            monitor.checkManually()
            assertEquals(2, count)
            assertTrue(monitor.pending.value?.manual == true)
            job.cancelAndJoin()
        }

    @Test
    fun manualAndAutomaticResultsDoNotReopenAnAlreadyHandledPrompt() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val releaseResult = CompletableDeferred<Unit>()
            val monitor =
                UpdateMonitor(
                    check = {
                        if (!started.isCompleted) {
                            started.complete(Unit)
                            releaseResult.await()
                        }
                        Result.success(result)
                    },
                    elapsed = { 100L },
                )
            val job = launch { monitor.monitor(MutableStateFlow(true)) }
            withTimeout(2000) { started.await() }
            monitor.checkManually()
            val manual = requireNotNull(monitor.pending.value)
            monitor.consume(manual)
            releaseResult.complete(Unit)
            yield()
            assertNull(monitor.pending.value)
            assertEquals(manual, monitor.lastCheck.value)
            job.cancelAndJoin()
        }

    @Test
    fun manuallyCheckingTwiceWhileBusyOnlyStartsOnce() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            var checks = 0
            val monitor =
                UpdateMonitor(
                    check = {
                        checks++
                        gate.await()
                        Result.success(result)
                    },
                    elapsed = { 100L },
                )
            val first = launch { monitor.checkManually() }
            withTimeout(2000) { monitor.checkingManually.first { it } }
            monitor.checkManually()
            assertEquals(1, checks)
            gate.complete(Unit)
            first.join()
            assertFalse(monitor.checkingManually.value)
            assertEquals(result, monitor.pending.value?.check)
        }

    @Test
    fun errorsRetrySoonerAndOnlyManualFailuresAskForFeedback() =
        runBlocking {
            var reply = Result.failure<UpdateCheck>(IOException("offline"))
            val monitor = UpdateMonitor({ reply }, { 1234L })
            monitor.checkManually()
            val failed = requireNotNull(monitor.pending.value)
            assertTrue(failed.manual)
            assertNull(failed.check)
            assertEquals(5 * 60_000L, monitor.remainingDelayMillis())
            reply = Result.success(result.copy(partial = true))
            monitor.checkManually()
            monitor.consume(failed)
            assertTrue(
                monitor.pending.value
                    ?.check
                    ?.partial == true,
            )
            assertEquals(15 * 60_000L, monitor.remainingDelayMillis())
            reply = Result.success(result)
            monitor.checkManually()
            assertEquals(4 * 60 * 60_000L, monitor.remainingDelayMillis())
        }
}
