package com.crow.base.tools.extensions

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class FlowExtTest {
    @Test
    fun protocolFailuresUseSafeMessages() {
        assertEquals("rate limited", responseFailure(403, false) { "rate limited" }?.message)
        assertEquals("HTTP status code: 500", responseFailure(500, false) { error("unused") }?.message)
        assertEquals("HTTP status code: 204", responseFailure(204, false) { error("unused") }?.message)
        assertEquals("HTTP status code: 200", responseFailure(200, false) { error("unused") }?.message)
        assertNull(responseFailure(200, true) { error("unused") })
    }

    @Test
    fun responseFailureAndSuccessReachCollector() =
        runBlocking {
            val success = channelFlow<String> { processing(Response.success("ok")) }.toList()
            assertEquals(listOf("ok"), success)
            try {
                channelFlow<String> { processing(Response.error(500, "private body".toResponseBody())) }.toList()
                fail("Expected HTTP failure")
            } catch (expected: IOException) {
                assertEquals("HTTP status code: 500", expected.message)
            }
            try {
                channelFlow<String> { processing(Response.success<String>(null)) }.toList()
                fail("Expected empty response failure")
            } catch (expected: IOException) {
                assertEquals("HTTP status code: 200", expected.message)
            }
        }

    @Test
    fun cancellationRemainsCancellation() =
        runBlocking {
            try {
                channelFlow<String> { throw CancellationException("cancelled") }.toList()
                fail("Expected cancellation")
            } catch (expected: CancellationException) {
                assertEquals("cancelled", expected.message)
            }
        }
}
