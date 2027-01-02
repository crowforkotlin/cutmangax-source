package com.crow.module_main.ui.viewmodel

import com.crow.module_main.network.UpdateCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

private const val CHECK_INTERVAL_MS = 4 * 60 * 60_000L
private const val PARTIAL_RETRY_MS = 15 * 60_000L
private const val FAILED_RETRY_MS = 5 * 60_000L

class UpdateReport(
    val check: UpdateCheck?,
    val manual: Boolean,
    val checkedAt: Long = System.currentTimeMillis(),
)

/** 手动与自动检查共用前台宿主。公告或系统界面占用窗口时，保留结果直到实际展示。 */
class UpdateMonitor(
    private val check: suspend () -> Result<UpdateCheck>,
    private val elapsed: () -> Long,
) {
    private val checking = MutableStateFlow(false)
    val checkingManually = checking.asStateFlow()
    private val last = MutableStateFlow<UpdateReport?>(null)
    val lastCheck = last.asStateFlow()
    private val prompt = MutableStateFlow<UpdateReport?>(null)
    val pending = prompt.asStateFlow()
    private val nextCheckAt = MutableStateFlow(0L)

    internal fun remainingDelayMillis(): Long = (nextCheckAt.value - elapsed()).coerceAtLeast(0)

    fun consume(value: UpdateReport) {
        prompt.compareAndSet(value, null)
    }

    suspend fun checkManually() {
        if (!checking.compareAndSet(false, true)) return
        try {
            runCheck(manual = true)
        } finally {
            checking.value = false
        }
    }

    suspend fun monitor(enabled: StateFlow<Boolean>) {
        enabled.collectLatest { active ->
            if (!active) {
                nextCheckAt.value = 0L
                prompt.update { it?.takeIf(UpdateReport::manual) }
                return@collectLatest
            }
            while (currentCoroutineContext().isActive) {
                val scheduled = nextCheckAt.value
                val remaining = remainingDelayMillis()
                if (remaining > 0) {
                    // 手动检查可能改变重试时间，等待中的旧周期也需要随之调整。
                    withTimeoutOrNull(remaining) { nextCheckAt.first { it != scheduled } }
                    continue
                }
                runCheck(manual = false)
            }
        }
    }

    private suspend fun runCheck(manual: Boolean) {
        val result =
            try {
                check().getOrThrow()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        currentCoroutineContext().ensureActive()
        nextCheckAt.value =
            elapsed() +
            when {
                result == null -> FAILED_RETRY_MS
                result.partial -> PARTIAL_RETRY_MS
                else -> CHECK_INTERVAL_MS
            }
        // 合并请求时手动回调可能先完成，不能把同一次检查重新标成自动或弹第二次。
        val previousCheck = last.value
        if (!manual && (checking.value || (result != null && previousCheck?.manual == true && previousCheck.check === result))) return
        val report = UpdateReport(result, manual)
        last.value = report
        if (manual) {
            prompt.value = report
        } else {
            prompt.update { previous ->
                if (previous?.manual == true) previous else report.takeIf { result?.hasUpdate == true }
            }
        }
    }
}
