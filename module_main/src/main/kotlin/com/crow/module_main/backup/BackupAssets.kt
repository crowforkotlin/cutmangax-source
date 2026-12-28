package com.crow.module_main.backup

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * 备份里的字体与背景图字节统一用 Base64 塞进 JSON。
 *
 * 用 Kotlin 标准库实现而不是 android.util.Base64：纯 JVM 单测可以直接覆盖编解码与坏数据分支。
 */
@OptIn(ExperimentalEncodingApi::class)
object BackupAssets {
    const val DEFAULT_MAX_BYTES: Long = 16L * 1024 * 1024

    fun encode(bytes: ByteArray): String = Base64.encode(bytes)

    /**
     * 坏 Base64 或解码后超过上限返回 null，由调用方计入跳过数量，不能让整份备份恢复失败。
     *
     * 先按编码长度计算解码后的字节数，超限时直接返回，不分配解码缓冲区。
     */
    @JvmOverloads
    fun decode(
        text: String,
        maxBytes: Long = DEFAULT_MAX_BYTES,
    ): ByteArray? {
        if (maxBytes < 0L || text.isBlank()) return null
        val padding =
            when {
                text.endsWith("==") -> 2
                text.endsWith("=") -> 1
                else -> 0
            }
        val dataLength = text.length - padding
        if (dataLength <= 0 || dataLength % 4 == 1) return null
        val decodedLength =
            (dataLength / 4).toLong() * 3L +
                when (dataLength % 4) {
                    2 -> 1L
                    3 -> 2L
                    else -> 0L
                }
        if (decodedLength > maxBytes) return null
        return runCatching { Base64.decode(text) }.getOrNull()
    }
}
