package com.crow.mangax.network.okhttp

import androidx.annotation.MainThread
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 同一地址的多个界面需要各自管理监听生命周期。
 *
 * @author crowforkotlin
 */
class MangaXProgressFactory private constructor(
    private val mUrl: String,
    private val subscription: Subscription? = null,
) {
    private class Subscription(
        @Volatile var listener: MangaXProgressListener?,
    )

    companion object {
        private val waiting = mutableMapOf<String, MutableList<Subscription>>()
        private val lock = Any()

        /** 请求领取等待中的订阅，避免迟到通知更新后来注册的界面。 */
        fun takeProgressListener(url: String): MangaXProgressResponseBody.InternalProgressListener? {
            val snapshot = synchronized(lock) { waiting.remove(url) } ?: return null
            return object : MangaXProgressResponseBody.InternalProgressListener {
                override fun onProgress(
                    url: String,
                    bytesRead: Long,
                    totalBytes: Long,
                ) {
                    val safeBytesRead = bytesRead.coerceAtLeast(0L)
                    val isComplete = totalBytes >= 0L && safeBytesRead >= totalBytes
                    val percentage =
                        when {
                            isComplete -> 100
                            totalBytes > 0L -> ((safeBytesRead.toDouble() / totalBytes) * 100).toInt().coerceIn(0, 99)
                            else -> 0
                        }
                    for (index in snapshot.indices) {
                        snapshot[index].listener?.onProgress(url, isComplete, percentage, safeBytesRead, totalBytes)
                    }
                }
            }
        }

        @MainThread
        fun createProgressListener(
            url: String,
            progressListener: MangaXProgressListener,
        ): MangaXProgressFactory {
            val key = url.toHttpUrlOrNull()?.toString() ?: return MangaXProgressFactory(url)
            val subscription = Subscription(progressListener)
            synchronized(lock) {
                waiting.getOrPut(key) { mutableListOf() }.add(subscription)
            }
            return MangaXProgressFactory(key, subscription)
        }

        fun formateProgress(progress: Int) = "$progress%"
    }

    @MainThread
    fun remove() {
        val entry = subscription ?: return
        if (entry.listener == null) return
        synchronized(lock) {
            if (entry.listener == null) return
            entry.listener = null
            val subscriptions = waiting[mUrl]
            if (subscriptions != null && subscriptions.remove(entry) && subscriptions.isEmpty()) {
                waiting.remove(mUrl)
            }
        }
    }
}
