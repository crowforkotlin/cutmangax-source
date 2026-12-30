package com.crow.mangax.tools.download

import kotlinx.coroutines.ensureActive
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil

/**
 * 单次小说正文下载的速率采样器。
 *
 * 调用方是非挂起函数，因此这里不提供 suspend 入口，而是通过协程上下文主动检查取消状态。
 */
internal class NovelDownloadMeter(
    private val clock: () -> Long = System::nanoTime,
    private val onSample: (bytesPerSecond: Long, remainingSeconds: Long?, fraction: Float?) -> Unit,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<NovelDownloadMeter> {
        private const val SAMPLE_INTERVAL_NANOS = 500_000_000L
    }

    /**
     * 读取完整响应体并在读取过程中按时间节流回报速率。
     *
     * 每次调用独立计时，避免同一采样器复用时把上一次的字节或耗时混入本次速率。
     */
    fun readBytes(
        body: ResponseBody,
        context: CoroutineContext,
    ): ByteArray {
        context.ensureActive()
        val contentLength = body.contentLength()
        val startedNanos = clock()
        var lastSampleNanos = startedNanos
        var totalBytes = 0L
        // 包装原始数据源，在每次真实读取前后检查取消，避免取消后继续消费正文。
        val meteredSource =
            object : ForwardingSource(body.source()) {
                override fun read(
                    sink: Buffer,
                    byteCount: Long,
                ): Long {
                    context.ensureActive()
                    val read = super.read(sink, byteCount)
                    // 读取返回后再检查一次，确保读取期间被取消时不会把数据交给调用方。
                    context.ensureActive()
                    if (read > 0L) {
                        totalBytes = saturatingAdd(totalBytes, read)
                        val nowNanos = clock()
                        // 单调时间每满 500 毫秒采样一次，短流不额外触发回调。
                        if (nowNanos - lastSampleNanos >= SAMPLE_INTERVAL_NANOS) {
                            val elapsedNanos = nowNanos - startedNanos
                            val bytesPerSecond = averageBytesPerSecond(totalBytes, elapsedNanos)
                            if (bytesPerSecond != null) {
                                lastSampleNanos = nowNanos
                                emitSample(bytesPerSecond, totalBytes, contentLength)
                            }
                        }
                    }
                    return read
                }
            }
        // 使用原始声明长度重建响应体，保留 bytes() 对长度不符的校验，再统一读取为字节数组。
        return meteredSource
            .buffer()
            .asResponseBody(body.contentType(), body.contentLength())
            .bytes()
    }

    private fun emitSample(
        bytesPerSecond: Long,
        totalBytes: Long,
        contentLength: Long,
    ) {
        if (contentLength < 0L) {
            // 未知长度无法推算剩余时间与进度，只回报当前平均速率。
            onSample(bytesPerSecond, null, null)
            return
        }
        val remainingBytes = (contentLength - totalBytes).coerceAtLeast(0L)
        val remainingSeconds = estimateRemainingSeconds(remainingBytes, bytesPerSecond)
        val fraction =
            if (contentLength == 0L) {
                1f
            } else {
                (totalBytes.toDouble() / contentLength.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        onSample(bytesPerSecond, remainingSeconds, fraction)
    }
}

/** 剩余时间按剩余字节除以当前速率向上取整，避免未完成时显示为零秒。 */
private fun estimateRemainingSeconds(
    remainingBytes: Long,
    bytesPerSecond: Long,
): Long {
    if (remainingBytes <= 0L) return 0L
    if (bytesPerSecond <= 0L) return Long.MAX_VALUE
    val seconds = ceil(remainingBytes.toDouble() / bytesPerSecond.toDouble())
    if (seconds.isNaN()) return 0L
    if (seconds >= Long.MAX_VALUE.toDouble()) return Long.MAX_VALUE
    return seconds.toLong()
}

// 饱和加法避免极大累计字节在 Long 范围内回绕为负数。
private fun saturatingAdd(
    left: Long,
    right: Long,
): Long {
    if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE
    return left + right
}
