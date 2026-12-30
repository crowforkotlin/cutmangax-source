package com.crow.module_main.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleFlightTest {
    @Test
    fun concurrentRequestsShareOnlyInFlightWork() =
        runBlocking {
            val flight = SingleFlight<Int>()
            val release = CompletableDeferred<Unit>()
            var calls = 0
            val first =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        release.await()
                        ++calls
                    }
                }
            val other = async(start = CoroutineStart.UNDISPATCHED) { flight.await { ++calls } }
            release.complete(Unit)
            assertEquals(1, first.await())
            assertEquals(1, other.await())
            assertEquals(2, flight.await { ++calls })
        }

    @Test
    fun activeWaitersRetryOnceTogetherWhenLeaderCancelled() =
        runBlocking {
            val flight = SingleFlight<Int>()
            val firstRelease = CompletableDeferred<Unit>()
            val retryRelease = CompletableDeferred<Unit>()
            val retryStarted = CompletableDeferred<Unit>()
            var calls = 0
            val leader =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        firstRelease.await()
                        1
                    }
                }
            val first =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        retryStarted.complete(Unit)
                        retryRelease.await()
                        7
                    }
                }
            val second =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        retryStarted.complete(Unit)
                        retryRelease.await()
                        7
                    }
                }
            assertEquals(1, calls)
            leader.cancelAndJoin()
            withTimeout(5_000) { retryStarted.await() }
            retryRelease.complete(Unit)
            assertEquals(7, first.await())
            assertEquals(7, second.await())
            assertEquals(2, calls)
        }

    @Test
    fun waiterCancellationDoesNotDisturbLeaderOrNextCall() =
        runBlocking {
            val flight = SingleFlight<Int>()
            val release = CompletableDeferred<Unit>()
            var calls = 0
            val leader =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        release.await()
                        11
                    }
                }
            val waiter =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        99
                    }
                }
            waiter.cancel()
            val error = runCatching { waiter.await() }.exceptionOrNull()
            assertTrue(error is CancellationException)
            release.complete(Unit)
            assertEquals(11, leader.await())
            assertEquals(
                12,
                flight.await {
                    calls++
                    12
                },
            )
            assertEquals(2, calls)
        }

    @Test
    fun activeWaiterRetriesAtMostOnceWhenMergedRequestKeepsCancelling() =
        runBlocking {
            val flight = SingleFlight<Int>()
            val release = CompletableDeferred<Unit>()
            var calls = 0
            val leader =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        release.await()
                        1
                    }
                }
            val waiter =
                async(start = CoroutineStart.UNDISPATCHED) {
                    flight.await {
                        calls++
                        throw CancellationException("retry cancelled")
                    }
                }
            release.completeExceptionally(CancellationException("leader cancelled"))
            val leaderError = runCatching { leader.await() }.exceptionOrNull()
            assertTrue(leaderError is CancellationException)
            val waiterError = runCatching { waiter.await() }.exceptionOrNull()
            assertTrue(waiterError is CancellationException)
            assertEquals(2, calls)
        }
}
