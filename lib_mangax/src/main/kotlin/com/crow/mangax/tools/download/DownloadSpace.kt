package com.crow.mangax.tools.download

import android.content.Context
import android.os.StatFs
import java.io.File
import com.crow.mangax.R as mangaR

/**
 * 下载容量检查的公共策略与分区探测。
 *
 * 下载根统一位于 `context.filesDir/downloads`，只读取应用内部存储所在分区的可用空间，
 * 不申请外部存储权限。探测失败时按未知空间优雅降级，不阻断下载。
 */
object DownloadSpace {
    /** 未知总大小时预留的安全余量（32 MiB）。 */
    const val UNKNOWN_SIZE_RESERVE_BYTES: Long = 32L * 1024L * 1024L

    /** 未知长度响应分段检查步长（1 MiB），避免按每个缓冲区反复探测。 */
    const val STREAM_CHECK_STEP_BYTES: Long = 1024L * 1024L

    /** 与既有下载存储保持一致的下载根目录名。 */
    const val DOWNLOAD_DIR_NAME: String = "downloads"

    /**
     * 纯策略：可用空间在保留 [reserveBytes] 余量后是否仍能写入 [requiredBytes]。
     *
     * 负数需求按 0 处理（表示大小未知）；用减法比较避免 `required + reserve` 溢出。
     * 可用空间不超过余量时视为不足，保证未知大小下载仍有实际可写空间。
     */
    fun canWrite(
        availableBytes: Long,
        requiredBytes: Long,
        reserveBytes: Long = UNKNOWN_SIZE_RESERVE_BYTES,
    ): Boolean {
        if (availableBytes <= 0L) return false
        val required = requiredBytes.coerceAtLeast(0L)
        val reserve = reserveBytes.coerceAtLeast(0L)
        if (availableBytes <= reserve) return false
        return availableBytes - reserve >= required
    }

    /** 纯策略：未知长度响应累计达到步长后再检查，避免每个 buffer 都探测分区。 */
    fun shouldCheckStreamSpace(
        bytesSinceLastCheck: Long,
        stepBytes: Long = STREAM_CHECK_STEP_BYTES,
    ): Boolean = stepBytes > 0L && bytesSinceLastCheck >= stepBytes

    /**
     * 纯策略：按 UTF-8 规则估算字符序列字节数，避免为统计大小再分配整段文本字节数组。
     *
     * 代理对按 4 字节计算；孤立代理项按替换字符的 3 字节保守估算，防止低估。
     */
    fun utf8ByteLength(text: CharSequence): Long {
        var bytes = 0L
        var index = 0
        val length = text.length
        while (index < length) {
            val char = text[index]
            val code = char.code
            when {
                code <= 0x7F -> bytes += 1L
                code <= 0x7FF -> bytes += 2L
                char.isHighSurrogate() && index + 1 < length && text[index + 1].isLowSurrogate() -> {
                    bytes += 4L
                    index++
                }
                else -> bytes += 3L
            }
            index++
        }
        return bytes
    }

    /** 纯策略：小说写入前需要计入的 UTF-8 正文与 meta 序列化开销。 */
    fun novelRequiredBytes(
        text: CharSequence,
        meta: CharSequence,
    ): Long = utf8ByteLength(text) + utf8ByteLength(meta)

    /** 下载根目录；与既有存储路径保持一致，不创建目录、不扫描文件。 */
    fun downloadRoot(context: Context): File = File(context.filesDir, DOWNLOAD_DIR_NAME)

    /**
     * 探测下载分区可用字节数；优先探测已存在的下载根，否则回退到同分区的 filesDir。
     * 探测异常或结果无效时返回 null，由调用方按未知空间优雅降级。
     */
    fun availableBytes(context: Context): Long? =
        try {
            val root = downloadRoot(context)
            val probeDir = if (root.exists()) root else context.filesDir
            val available = StatFs(probeDir.path).availableBytes
            available.takeIf { it >= 0L }
        } catch (_: Exception) {
            null
        }

    /**
     * 写入前检查：空间不足时返回本地化失败文案；空间未知或充足时返回 null。
     * [requiredBytes] 为 0 表示总大小未知，仍保留 32 MiB 余量。
     */
    fun lowSpaceMessage(
        context: Context,
        requiredBytes: Long = 0L,
    ): String? {
        val available = availableBytes(context) ?: return null
        return if (canWrite(available, requiredBytes)) {
            null
        } else {
            context.getString(mangaR.string.download_space_insufficient)
        }
    }
}
