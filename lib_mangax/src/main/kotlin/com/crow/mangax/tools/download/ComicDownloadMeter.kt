package com.crow.mangax.tools.download

import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil

/** 单次漫画任务的新页吞吐估算结果，仅随队列内存快照传递。 */
internal data class DownloadRateEstimate(
    val bytesPerSecond: Long,
    val remainingSeconds: Long,
)

/**
 * 每次漫画执行创建的轻量协程上下文采样器。
 *
 * 只累计真正下载成功的新页耗时与字节数；本地缓存页、失败页和修复页不进入样本。
 */
internal class ComicDownloadMeter : CoroutineContext.Element {
    companion object Key : CoroutineContext.Key<ComicDownloadMeter> {
        private const val MIN_SAMPLE_PAGES = 2
        private const val MIN_SAMPLE_NANOS = 1_000_000_000L

        // 饱和加法避免累计字节或耗时在极大样本下回绕为负。
        private fun saturatingAdd(
            left: Long,
            right: Long,
        ): Long {
            if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE
            return left + right
        }
    }

    override val key: CoroutineContext.Key<*> get() = Key

    private var pageCount = 0
    private var totalBytes = 0L
    private var totalNanos = 0L

    @Synchronized
    fun recordPage(
        elapsedNanos: Long,
        byteCount: Long,
    ) {
        if (byteCount <= 0L) return
        pageCount = if (pageCount == Int.MAX_VALUE) Int.MAX_VALUE else pageCount + 1
        totalBytes = saturatingAdd(totalBytes, byteCount)
        totalNanos = saturatingAdd(totalNanos, elapsedNanos.coerceAtLeast(0L))
    }

    @Synchronized
    fun estimate(
        totalPages: Int,
        savedPages: Int,
    ): DownloadRateEstimate? {
        if (totalPages <= 0 || savedPages < 0) return null
        val remainingPages = totalPages - savedPages
        if (remainingPages <= 0) return null
        // 至少两页且累计达到一秒，避免单页抖动与除法分母为零。
        if (pageCount < MIN_SAMPLE_PAGES || totalNanos < MIN_SAMPLE_NANOS) return null
        if (totalBytes <= 0L) return null
        val bytesPerSecond = averageBytesPerSecond(totalBytes, totalNanos) ?: return null
        val remainingSeconds = estimateRemainingSeconds(totalNanos, pageCount, remainingPages) ?: return null
        return DownloadRateEstimate(bytesPerSecond, remainingSeconds)
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000.0

/** 使用双精度浮点估算吞吐，避免逐页构造大整数；结果截断并饱和到 Long 范围。 */
internal fun averageBytesPerSecond(
    totalBytes: Long,
    elapsedNanos: Long,
): Long? {
    if (totalBytes <= 0L || elapsedNanos <= 0L) return null
    // 先转 Double 再乘十亿，避免 Long 乘法溢出；极慢速度截断为零时保底为 1 B/s。
    val quotient = totalBytes.toDouble() * NANOS_PER_SECOND / elapsedNanos.toDouble()
    val bytesPerSecond = saturatingFloorToLong(quotient)
    return if (bytesPerSecond <= 0L) 1L else bytesPerSecond
}

/** 按新页平均耗时乘余页数向上取整，避免剩余时间显示为零；结果饱和到 Long 范围。 */
internal fun estimateRemainingSeconds(
    elapsedNanos: Long,
    sampledPages: Int,
    remainingPages: Int,
): Long? {
    if (elapsedNanos <= 0L || sampledPages <= 0 || remainingPages <= 0) return null
    // 分子分母都用 Double 计算，避免耗时乘余页数时溢出；再向上取整并饱和。
    val numerator = elapsedNanos.toDouble() * remainingPages.toDouble()
    val denominator = sampledPages.toDouble() * NANOS_PER_SECOND
    val seconds = ceil(numerator / denominator)
    if (seconds.isNaN()) return null
    if (seconds <= 1.0) return 1L
    return saturatingFloorToLong(seconds)
}

// 正数向下截断，超过 Long 上限时饱和，避免浮点转整型回绕。
private fun saturatingFloorToLong(value: Double): Long {
    if (value >= Long.MAX_VALUE.toDouble()) return Long.MAX_VALUE
    if (value <= 0.0) return 0L
    return value.toLong()
}
