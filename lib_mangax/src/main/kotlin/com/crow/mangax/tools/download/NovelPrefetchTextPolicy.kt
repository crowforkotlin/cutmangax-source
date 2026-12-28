package com.crow.mangax.tools.download

/** 小说下一卷预取正文最多读入 2MiB，超过上限交给前台原下载流程。 */
const val NOVEL_PREFETCH_TEXT_MAX_BYTES: Int = 2 * 1024 * 1024

/** 声明长度已知时在读取正文前判断是否超限；未知长度交由流式读取逐段限制。 */
internal fun canAcceptNovelPrefetchContentLength(
    contentLength: Long,
    maxBytes: Int,
): Boolean = maxBytes > 0 && (contentLength < 0L || contentLength <= maxBytes.toLong())

/** 已读字节数超过上限即放弃预取，避免大卷占用内存。 */
internal fun exceedsNovelPrefetchLimit(
    totalBytes: Long,
    maxBytes: Int,
): Boolean = maxBytes <= 0 || totalBytes > maxBytes.toLong()

/** 计算下一次读取长度：最多读到上限后 1 字节用于发现超限，限制实际读入量。 */
internal fun nextNovelPrefetchReadSize(
    totalBytes: Long,
    bufferSize: Int,
    maxBytes: Int,
): Int {
    if (maxBytes <= 0 || bufferSize <= 0 || totalBytes < 0L || totalBytes > maxBytes.toLong()) return 0
    val remainingWithProbe = maxBytes.toLong() - totalBytes + 1L
    return minOf(bufferSize.toLong(), remainingWithProbe).toInt()
}
