package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ProtocolException
import javax.net.ssl.SSLHandshakeException

class AutoBackupRetryPolicyTest {
    @Test
    fun managedContentMustMatchAndStayWithinLimit() {
        val bytes = byteArrayOf(1, 2, 3)
        val digest = AutoBackupRetryPolicy.digest(bytes)
        assertTrue(AutoBackupRetryPolicy.matches(bytes, digest))
        assertFalse(AutoBackupRetryPolicy.matches(byteArrayOf(1, 2, 4), digest))
        assertFalse(AutoBackupRetryPolicy.validSize(0))
        assertTrue(AutoBackupRetryPolicy.validSize(BackupCodec.MAX_BYTES))
        assertFalse(AutoBackupRetryPolicy.validSize(BackupCodec.MAX_BYTES + 1))
    }

    @Test
    fun backoffIsExponentialAndBounded() {
        assertNull(AutoBackupRetryPolicy.delayMillis(0))
        assertEquals(900_000L, AutoBackupRetryPolicy.delayMillis(1))
        assertEquals(1_800_000L, AutoBackupRetryPolicy.delayMillis(2))
        assertEquals(3_600_000L, AutoBackupRetryPolicy.delayMillis(3))
        assertNull(AutoBackupRetryPolicy.delayMillis(4))
    }

    @Test
    fun onlyTemporaryFailuresRetry() {
        val policy = AutoBackupRetryPolicy
        for (code in listOf(408, 425, 429, 500, 502, 503, 504)) {
            assertTrue(policy.isTemporary(WebDavHttpException(code, "")))
        }
        for (code in listOf(400, 401, 403, 404, 409, 501)) {
            assertFalse(policy.isTemporary(WebDavHttpException(code, "")))
        }
        assertTrue(policy.isTemporary(IOException()))
        assertFalse(policy.isTemporary(SSLHandshakeException("")))
        assertFalse(policy.isTemporary(ProtocolException()))
        assertFalse(policy.isTemporary(IllegalArgumentException()))
    }

    @Test
    fun cancellationReplacementAndSuccessDoNotRetry() {
        val policy = AutoBackupRetryPolicy
        assertTrue(policy.isCurrent("a", "a"))
        assertFalse(policy.isCurrent("a", "b"))
        assertFalse(policy.isCurrent(null, null))
        assertTrue(policy.isAuthorized("binding", "binding", true))
        assertFalse(policy.isAuthorized("binding", "other", true))
        assertFalse(policy.isAuthorized("binding", "binding", false))
        assertFalse(policy.isAuthorized(null, null, true))
        assertEquals(AutoBackupRetryPolicy.Result.OBSOLETE, policy.result(false, false, 1, IOException()))
        assertEquals(AutoBackupRetryPolicy.Result.OBSOLETE, policy.result(true, true, 1, null))
        assertEquals(AutoBackupRetryPolicy.Result.SUCCESS, policy.result(true, false, 1, null))
        assertEquals(AutoBackupRetryPolicy.Result.RETRY, policy.result(true, false, 3, IOException()))
        assertEquals(AutoBackupRetryPolicy.Result.FAILED, policy.result(true, false, 4, IOException()))
        assertEquals(AutoBackupRetryPolicy.Result.FAILED, policy.result(true, false, 1, WebDavHttpException(401, "")))
    }
}
