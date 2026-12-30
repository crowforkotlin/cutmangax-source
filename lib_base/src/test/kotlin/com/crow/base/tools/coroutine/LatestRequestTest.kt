package com.crow.base.tools.coroutine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LatestRequestTest {
    @Test
    fun cachedSelectionInvalidatesPendingGroupAndSegment() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val requests = LatestRequest<Pair<String, Int>>(scope)
                val cancelled = CompletableDeferred<Unit>()
                var calls = 0
                requests.launch("group-a" to 100) {
                    calls++
                    try {
                        CompletableDeferred<Unit>().await()
                    } finally {
                        cancelled.complete(Unit)
                    }
                }
                requests.launch("group-a" to 100) { calls++ }
                requests.cancel()
                cancelled.await()
                requests.launch("group-b" to 200) {
                    calls++
                    CompletableDeferred<Unit>().await()
                }
                assertEquals(2, calls)
                requests.cancel()
                requests.launch("group-b" to 200) { calls++ }
                assertEquals(3, calls)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun oldCompletionDoesNotClearNewRequest() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val requests = LatestRequest<String>(scope)
                val oldRelease = CompletableDeferred<Unit>()
                val oldDone = CompletableDeferred<Unit>()
                val newRelease = CompletableDeferred<Unit>()
                var newCalls = 0
                requests.launch("old") {
                    try {
                        withContext(NonCancellable) { oldRelease.await() }
                    } finally {
                        oldDone.complete(Unit)
                    }
                }
                requests.launch("new") {
                    newCalls++
                    newRelease.await()
                }
                oldRelease.complete(Unit)
                withTimeout(5_000) { oldDone.await() }
                requests.launch("new") { newCalls++ }
                assertEquals(1, newCalls)
                assertTrue(requests.isRunning)
                assertTrue(newRelease.complete(Unit))
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun concurrentSameKeySharesWorkAndDifferentKeyReplacesIt() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val requests = LatestRequest<String>(scope)
                val calls = AtomicInteger()
                val started = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val finished = CompletableDeferred<Unit>()
                val oldFinished = CompletableDeferred<Unit>()
                val results = java.util.concurrent.CopyOnWriteArrayList<String>()
                val workers =
                    List(30) {
                        launch(Dispatchers.Default) {
                            requests.launch("first") {
                                calls.incrementAndGet()
                                started.complete(Unit)
                                try {
                                    withContext(NonCancellable) { release.await() }
                                    currentCoroutineContext().ensureActive()
                                    results.add("first")
                                } finally {
                                    oldFinished.complete(Unit)
                                }
                            }
                        }
                    }
                workers.forEach { it.join() }
                withTimeout(5_000) { started.await() }
                requests.launch("second") {
                    results.add("second")
                    finished.complete(Unit)
                }
                withTimeout(5_000) { finished.await() }
                release.complete(Unit)
                withTimeout(5_000) { oldFinished.await() }
                assertEquals(1, calls.get())
                assertEquals(listOf("second"), results)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun cancellationAndFailureAllowRetry() =
        runBlocking {
            val errors = AtomicInteger()
            val scope =
                CoroutineScope(
                    SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> errors.incrementAndGet() },
                )
            try {
                val requests = LatestRequest<String>(scope)
                val started = CompletableDeferred<Unit>()
                val cancelled = CompletableDeferred<Unit>()
                requests.launch("a") {
                    started.complete(Unit)
                    try {
                        CompletableDeferred<Unit>().await()
                    } finally {
                        cancelled.complete(Unit)
                    }
                }
                started.await()
                assertTrue(requests.isRunning)
                requests.cancel()
                cancelled.await()
                assertFalse(requests.isRunning)
                var attempts = 0
                requests.launch("a") {
                    attempts++
                    error("failure")
                }
                requests.launch("a") { attempts++ }
                assertEquals(2, attempts)
                assertEquals(1, errors.get())
            } finally {
                scope.cancel()
            }
        }
}
