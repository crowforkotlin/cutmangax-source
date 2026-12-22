package com.crow.module_main.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
