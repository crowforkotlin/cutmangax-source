package com.crow.module_main.backup

import java.io.IOException
import java.net.ProtocolException
import javax.net.ssl.SSLException

internal object AutoBackupRetryPolicy {
    fun digest(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }

    fun validSize(size: Long): Boolean = size in 1..BackupCodec.MAX_BYTES

    fun matches(
        bytes: ByteArray,
        expected: String,
    ): Boolean = validSize(bytes.size.toLong()) && digest(bytes) == expected

    const val MAX_ATTEMPTS = 4
    const val INITIAL_BACKOFF_MS = 15 * 60_000L

    fun delayMillis(attempts: Int): Long? = if (attempts in 1 until MAX_ATTEMPTS) INITIAL_BACKOFF_MS * (1L shl (attempts - 1)) else null

    fun isTemporary(error: Throwable): Boolean =
        when (error) {
            is WebDavHttpException -> error.code in setOf(408, 425, 429, 500, 502, 503, 504)
            is SSLException, is ProtocolException -> false
            is IOException -> true
            else -> false
        }

    fun isCurrent(
        expected: String?,
        current: String?,
    ): Boolean = expected != null && expected == current

    fun isAuthorized(
        binding: String?,
        currentBinding: String?,
        enabled: Boolean,
    ): Boolean = enabled && binding != null && binding == currentBinding

    enum class Result { SUCCESS, RETRY, FAILED, OBSOLETE }

    fun result(
        current: Boolean,
        cancelled: Boolean,
        attempts: Int,
        error: Throwable?,
    ): Result =
        when {
            !current || cancelled -> Result.OBSOLETE
            error == null -> Result.SUCCESS
            isTemporary(error) && delayMillis(attempts) != null -> Result.RETRY
            else -> Result.FAILED
        }
}
