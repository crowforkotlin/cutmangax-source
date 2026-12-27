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
    fun encode(bytes: ByteArray): String = Base64.encode(bytes)

    /** 坏 Base64 返回 null，由调用方计入跳过数量，不能让整份备份恢复失败。 */
    fun decode(text: String): ByteArray? =
        runCatching {
            if (text.isBlank()) null else Base64.decode(text)
        }.getOrNull()
}
