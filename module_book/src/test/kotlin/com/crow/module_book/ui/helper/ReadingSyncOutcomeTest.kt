package com.crow.module_book.ui.helper

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReadingSyncOutcomeTest {
    @Test
    fun onlyExplicitSuccessClearsPending() {
        assertEquals(ReadingSyncOutcome.SUCCESS, readingSyncOutcome(200, httpError = false))
        assertEquals(ReadingSyncOutcome.KEEP, readingSyncOutcome(200, httpError = true))
        assertEquals(ReadingSyncOutcome.KEEP, readingSyncOutcome(210, httpError = false))
        assertEquals(ReadingSyncOutcome.RETRY, readingSyncOutcome(210, httpError = false, message = "请求频繁"))
        assertEquals(ReadingSyncOutcome.DISCARD, readingSyncOutcome(210, httpError = false, message = "作品已下架"))
        assertEquals(ReadingSyncOutcome.KEEP, readingSyncOutcome(210, httpError = false, message = "未知错误"))
        for (code in listOf(408, 429, 500, 503)) {
            assertEquals(ReadingSyncOutcome.RETRY, readingSyncOutcome(code, httpError = false))
            assertEquals(ReadingSyncOutcome.RETRY, readingSyncOutcome(code, httpError = true))
        }
        assertEquals(ReadingSyncOutcome.RETRY, readingSyncOutcome(null, httpError = false))
        for (code in listOf(401, 403, 400, 404, 422, 999)) {
            assertEquals(ReadingSyncOutcome.KEEP, readingSyncOutcome(code, httpError = false))
            assertEquals(ReadingSyncOutcome.KEEP, readingSyncOutcome(code, httpError = true))
        }
        assertEquals(ReadingSyncOutcome.DISCARD, readingSyncOutcome(410, httpError = false))
        assertEquals(ReadingSyncOutcome.DISCARD, readingSyncOutcome(410, httpError = true))
    }

    @Test
    fun retriesAreBoundedAndStopOnSuccessOrAuthenticationFailure() =
        runBlocking {
            val waits = mutableListOf<Long>()
            var attempts = 0
            val result =
                runReadingSyncAttempts(wait = { waits += it }) {
                    attempts++
                    if (attempts < 3) ReadingSyncOutcome.RETRY else ReadingSyncOutcome.SUCCESS
                }
            assertEquals(ReadingSyncOutcome.SUCCESS, result)
            assertEquals(listOf(0L, 2_000L, 8_000L), waits)
            assertEquals(3, attempts)
            attempts = 0
            assertEquals(
                ReadingSyncOutcome.RETRY,
                runReadingSyncAttempts(wait = {}) {
                    attempts++
                    ReadingSyncOutcome.RETRY
                },
            )
            assertEquals(3, attempts)
            attempts = 0
            assertEquals(
                ReadingSyncOutcome.KEEP,
                runReadingSyncAttempts(wait = {}) {
                    attempts++
                    ReadingSyncOutcome.KEEP
                },
            )
            assertEquals(1, attempts)
        }

    @Test
    fun cancellationPropagatesWithoutRetry() =
        runBlocking {
            var attempts = 0
            try {
                runReadingSyncAttempts(wait = {}) {
                    attempts++
                    throw CancellationException("取消")
                }
                fail("取消应向上传递")
            } catch (_: CancellationException) {
                assertEquals(1, attempts)
            }
        }

    @Test
    fun oldOrDeletedRequestCannotClearNewProgress() {
        val old = Job()
        val current = Job()
        assertTrue(ownsReadingSync(current, current, "new", "new"))
        assertFalse(ownsReadingSync(current, old, "new", "old"))
        assertFalse(ownsReadingSync(null, old, null, "old"))
        assertFalse(ownsReadingSync(current, current, "new", "old"))
        old.cancel()
        current.cancel()
    }
}
