package com.crow.mangax.network.okhttp

/** 每个响应只保留最新进度，通知执行期间发生的更新会在下一次派发。 */
internal class MangaXProgressCoalescer(
    private val contentLength: Long,
    private val post: (Runnable) -> Unit,
    private val onProgress: (Long, Long) -> Unit,
) {
    private val lock = Any()
    private var bytesRead = 0L
    private var completed = false
    private var scheduled = false
    private var dirty = false
    private var totalBytes = -1L

    private val notification =
        Runnable {
            val read: Long
            val total: Long
            synchronized(lock) {
                read = bytesRead
                total = totalBytes
                dirty = false
            }
            try {
                onProgress(read, total)
            } finally {
                val again =
                    synchronized(lock) {
                        if (!dirty) scheduled = false
                        dirty
                    }
                if (again) enqueue()
            }
        }

    fun onRead(count: Long) {
        val shouldPost =
            synchronized(lock) {
                if (completed || count == 0L) return
                if (count < 0L) {
                    completed = true
                    if (contentLength > 0L) return
                } else {
                    bytesRead += count
                    completed = contentLength > 0L && bytesRead >= contentLength
                }
                totalBytes =
                    when {
                        contentLength > 0L -> contentLength
                        completed -> bytesRead
                        else -> -1L
                    }
                dirty = true
                if (scheduled) {
                    false
                } else {
                    scheduled = true
                    true
                }
            }
        if (shouldPost) enqueue()
    }

    private fun enqueue() {
        post(notification)
    }
}
