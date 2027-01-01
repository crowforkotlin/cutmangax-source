package com.crow.mangax.network.okhttp

import android.os.Handler
import android.os.Looper
import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer

/**
 * 将读取进度合并到主线程，避免长图的逐次读取积压通知。
 *
 * @author crowforkotlin
 */
class MangaXProgressResponseBody(
    private val url: String,
    private val internalProgressListener: InternalProgressListener,
    private val responseBody: ResponseBody,
) : ResponseBody() {
    companion object {
        internal var mHandler: Handler = Handler(Looper.getMainLooper())
    }

    interface InternalProgressListener {
        fun onProgress(
            url: String,
            bytesRead: Long,
            totalBytes: Long,
        )
    }

    private val mBufferedSource: BufferedSource by lazy { source(responseBody.source()).buffer() }

    override fun contentType(): MediaType? = responseBody.contentType()

    override fun contentLength(): Long = responseBody.contentLength()

    override fun source(): BufferedSource = mBufferedSource

    private fun source(source: Source): Source {
        val progress =
            MangaXProgressCoalescer(
                contentLength(),
                { notification -> mHandler.post(notification) },
                { bytesRead, totalBytes -> internalProgressListener.onProgress(url, bytesRead, totalBytes) },
            )
        return object : ForwardingSource(source) {
            override fun read(
                sink: Buffer,
                byteCount: Long,
            ): Long {
                val bytesRead = super.read(sink, byteCount)
                progress.onRead(bytesRead)
                return bytesRead
            }
        }
    }
}
