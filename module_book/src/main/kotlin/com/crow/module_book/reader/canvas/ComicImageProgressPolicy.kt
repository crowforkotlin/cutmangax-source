package com.crow.module_book.reader.canvas

import java.util.Locale

internal const val COMIC_IMAGE_UNKNOWN_BYTE_STEP = 64L * 1024L
private const val UNKNOWN_PERCENTAGE = -1

/**
 * 进度回调的轻量更新；仅在文本或进度需要变化时返回，避免每个数据块都触发格式化与重组。
 */
internal sealed interface ComicImageProgressUpdate {
    data class KnownPercentage(
        val percentage: Int,
        val fraction: Float,
    ) : ComicImageProgressUpdate

    data class UnknownBytes(
        val bytesRead: Long,
    ) : ComicImageProgressUpdate
}

/**
 * 纯进度策略：已知总长度只按百分比去重；未知长度（回调 percentage=0 且 totalBytes<=0）
 * 保持不定环，并按接收字节间隔限频，首次收到字节立即上报一次。
 */
internal class ComicImageProgressPolicy(
    private val unknownByteStep: Long = COMIC_IMAGE_UNKNOWN_BYTE_STEP,
) {
    private var lastKnownPercentage = UNKNOWN_PERCENTAGE
    private var lastReportedBytes = 0L

    fun onProgress(
        percentage: Int,
        bytesRead: Long,
        totalBytes: Long,
    ): ComicImageProgressUpdate? {
        if (totalBytes > 0L && percentage in 0..100) {
            if (percentage == lastKnownPercentage) return null
            lastKnownPercentage = percentage
            return ComicImageProgressUpdate.KnownPercentage(
                percentage = percentage,
                fraction = percentage / 100f,
            )
        }
        return onUnknownBytes(bytesRead)
    }

    private fun onUnknownBytes(bytesRead: Long): ComicImageProgressUpdate? {
        if (bytesRead <= 0L) return null
        // 字节回退视为新请求起点；同一请求内按固定字节间隔限频，避免每块都格式化。
        if (bytesRead >= lastReportedBytes && lastReportedBytes > 0L) {
            if (bytesRead - lastReportedBytes < unknownByteStep) return null
        }
        lastReportedBytes = bytesRead
        return ComicImageProgressUpdate.UnknownBytes(bytesRead)
    }
}

/**
 * 未知长度只显示已接收量，采用短单位减少窄屏双页和大字体下的换行。
 */
internal fun formatComicReceivedBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    return when {
        safeBytes >= 1024L * 1024L ->
            String.format(Locale.US, "%.1f MB", safeBytes / 1024.0 / 1024.0)
        safeBytes >= 1024L ->
            String.format(Locale.US, "%.0f KB", safeBytes / 1024.0)
        else -> "$safeBytes B"
    }
}
