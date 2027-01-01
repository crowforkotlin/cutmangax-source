package com.crow.module_book.ui.helper

import com.crow.mangax.model.resp.ResultErrorKind
import com.crow.mangax.model.resp.classifyResultError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

internal enum class ReadingSyncOutcome { SUCCESS, RETRY, KEEP, DISCARD }

/** 业务码 210 需结合文案区分限流与作品失效，未知错误保留待传记录。 */
internal fun readingSyncOutcome(
    code: Int?,
    httpError: Boolean,
    message: String = "",
): ReadingSyncOutcome =
    when {
        code == null -> ReadingSyncOutcome.RETRY
        !httpError && code == 200 -> ReadingSyncOutcome.SUCCESS
        code == 401 || code == 403 -> ReadingSyncOutcome.KEEP
        code == 410 -> ReadingSyncOutcome.DISCARD
        code == 408 || code == 429 || code in 500..599 -> ReadingSyncOutcome.RETRY
        httpError -> ReadingSyncOutcome.KEEP
        else ->
            when (classifyResultError(code, message)) {
                ResultErrorKind.WORK_GONE -> ReadingSyncOutcome.DISCARD
                ResultErrorKind.LIMITED -> ReadingSyncOutcome.RETRY
                ResultErrorKind.OFFICIAL, ResultErrorKind.REJECTED -> ReadingSyncOutcome.KEEP
            }
    }

/** 有限重试结束后仍保留待传记录，交由后续阅读或下次登录补传。 */
internal suspend fun runReadingSyncAttempts(
    wait: suspend (Long) -> Unit = { delay(it) },
    attempt: suspend () -> ReadingSyncOutcome,
): ReadingSyncOutcome {
    for (interval in listOf(0L, 2_000L, 8_000L)) {
        wait(interval)
        val outcome = attempt()
        if (outcome != ReadingSyncOutcome.RETRY) return outcome
    }
    return ReadingSyncOutcome.RETRY
}

/** 取消后的旧请求不得清理后来提交的进度。 */
internal fun ownsReadingSync(
    current: Job?,
    owner: Job?,
    stored: String?,
    id: String,
): Boolean = owner != null && current === owner && stored == id
