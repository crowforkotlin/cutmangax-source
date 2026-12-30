package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext

class NovelDownloadMeterTest {
    @Test
    fun reportsCurrentRateInsteadOfAccumulatedBytes() {
        val payload = ByteArray(400) { 'a'.code.toByte() }
        var nowNanos = 0L
        val samples = mutableListOf<Sample>()
        val meter =
            NovelDownloadMeter(
                clock = { nowNanos },
                onSample = { bytesPerSecond, remainingSeconds, fraction ->
                    samples += Sample(bytesPerSecond, remainingSeconds, fraction)
                },
            )
        // 每读入 100 字节才推进 0.5 秒，模拟四次均匀到达的数据块。
        val body =
            bodyOf(
                data = payload,
                contentLength = payload.size.toLong(),
                chunkSize = 100,
                onRead = { nowNanos += 500_000_000L },
            )

        val result = meter.readBytes(body, EmptyCoroutineContext)

        assertArrayEquals(payload, result)
        // 速率必须是当前平均 200 B/s，而不是把累计字节 100/200/300/400 直接交给回调。
        assertEquals(listOf(200L, 200L, 200L, 200L), samples.map { it.bytesPerSecond })
        assertEquals(listOf<Long?>(2L, 1L, 1L, 0L), samples.map { it.remainingSeconds })
        assertFraction(0.25f, samples[0].fraction)
        assertFraction(0.5f, samples[1].fraction)
        assertFraction(0.75f, samples[2].fraction)
        assertFraction(1f, samples[3].fraction)
    }

    @Test
    fun preservesContent() {
        val payload = "小说正文第一段\n第二段内容".toByteArray(Charsets.UTF_8)
        val samples = mutableListOf<Sample>()
        val meter =
            NovelDownloadMeter(
                clock = { 0L },
                onSample = { bytesPerSecond, remainingSeconds, fraction ->
                    samples += Sample(bytesPerSecond, remainingSeconds, fraction)
                },
            )
        val body =
            bodyOf(
                data = payload,
                contentLength = payload.size.toLong(),
                chunkSize = 7,
            )

        val result = meter.readBytes(body, EmptyCoroutineContext)

        assertArrayEquals(payload, result)
        assertTrue(samples.isEmpty())
    }

    @Test
    fun throttlesShortStream() {
        val payload = ByteArray(300) { 'b'.code.toByte() }
        var nowNanos = 0L
        val samples = mutableListOf<Sample>()
        val meter =
            NovelDownloadMeter(
                clock = { nowNanos },
                onSample = { bytesPerSecond, remainingSeconds, fraction ->
                    samples += Sample(bytesPerSecond, remainingSeconds, fraction)
                },
            )
        // 三次读取共推进 300 毫秒，始终未达到 500 毫秒节流窗口，不应产生采样。
        val body =
            bodyOf(
                data = payload,
                contentLength = payload.size.toLong(),
                chunkSize = 100,
                onRead = { nowNanos += 100_000_000L },
            )

        val result = meter.readBytes(body, EmptyCoroutineContext)

        assertArrayEquals(payload, result)
        assertTrue(samples.isEmpty())
    }

    @Test
    fun reportsRateOnlyWhenContentLengthIsUnknown() {
        val payload = ByteArray(200) { 'c'.code.toByte() }
        var nowNanos = 0L
        val samples = mutableListOf<Sample>()
        val meter =
            NovelDownloadMeter(
                clock = { nowNanos },
                onSample = { bytesPerSecond, remainingSeconds, fraction ->
                    samples += Sample(bytesPerSecond, remainingSeconds, fraction)
                },
            )
        val body =
            bodyOf(
                data = payload,
                contentLength = -1L,
                chunkSize = 100,
                onRead = { nowNanos += 500_000_000L },
            )

        val result = meter.readBytes(body, EmptyCoroutineContext)

        assertArrayEquals(payload, result)
        assertEquals(listOf(200L, 200L), samples.map { it.bytesPerSecond })
        assertTrue(samples.all { it.remainingSeconds == null && it.fraction == null })
    }

    @Test
    fun cancelsBeforeReadingWhenContextIsInactive() {
        val payload = ByteArray(100) { 'd'.code.toByte() }
        val source = ChunkedSource(payload, chunkSize = 100)
        val body = source.buffer().asResponseBody("text/plain".toMediaType(), payload.size.toLong())
        val job = Job()
        job.cancel()
        val meter = NovelDownloadMeter(onSample = { _, _, _ -> })

        val error = runCatching { meter.readBytes(body, EmptyCoroutineContext + job) }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertEquals(0, source.readCalls)
    }

    @Test
    fun cancelsAfterReadWhenContextBecomesInactive() {
        val payload = ByteArray(100) { 'e'.code.toByte() }
        val job = Job()
        // 数据源返回数据的同一时刻取消任务，验证读取后的取消检查仍然生效。
        val source = ChunkedSource(payload, chunkSize = 100, onRead = { job.cancel() })
        val body = source.buffer().asResponseBody("text/plain".toMediaType(), payload.size.toLong())
        val meter = NovelDownloadMeter(onSample = { _, _, _ -> })

        val error = runCatching { meter.readBytes(body, EmptyCoroutineContext + job) }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertEquals(1, source.readCalls)
    }

    @Test
    fun rejectsContentLengthMismatch() {
        val payload = ByteArray(300) { 'f'.code.toByte() }
        val samples = mutableListOf<Sample>()
        val meter =
            NovelDownloadMeter(
                clock = { 0L },
                onSample = { bytesPerSecond, remainingSeconds, fraction ->
                    samples += Sample(bytesPerSecond, remainingSeconds, fraction)
                },
            )
        // 声明 400 字节但实际只提供 300 字节，bytes() 必须抛出 IO 异常而不是返回残缺内容。
        val body =
            bodyOf(
                data = payload,
                contentLength = 400L,
                chunkSize = 100,
            )

        val error = runCatching { meter.readBytes(body, EmptyCoroutineContext) }.exceptionOrNull()

        assertTrue(error is IOException)
        assertTrue(samples.isEmpty())
    }

    private fun assertFraction(
        expected: Float,
        actual: Float?,
    ) {
        assertEquals(expected, requireNotNull(actual), 0.0001f)
    }

    private fun bodyOf(
        data: ByteArray,
        contentLength: Long,
        chunkSize: Int,
        onRead: () -> Unit = {},
    ): ResponseBody {
        val source = ChunkedSource(data, chunkSize, onRead)
        return source.buffer().asResponseBody("text/plain".toMediaType(), contentLength)
    }
}

private data class Sample(
    val bytesPerSecond: Long,
    val remainingSeconds: Long?,
    val fraction: Float?,
)

// 按固定块大小返回数据并记录实际读取次数，便于精确控制每次读取间隔与取消时机。
private class ChunkedSource(
    private val data: ByteArray,
    private val chunkSize: Int,
    private val onRead: () -> Unit = {},
) : Source {
    var readCalls = 0
        private set

    private var offset = 0

    override fun read(
        sink: Buffer,
        byteCount: Long,
    ): Long {
        readCalls++
        if (offset >= data.size) return -1L
        onRead()
        val remaining = data.size - offset
        val count = minOf(byteCount, chunkSize.toLong(), remaining.toLong()).toInt()
        sink.write(data, offset, count)
        offset += count
        return count.toLong()
    }

    override fun timeout(): Timeout = Timeout.NONE

    override fun close() = Unit
}
