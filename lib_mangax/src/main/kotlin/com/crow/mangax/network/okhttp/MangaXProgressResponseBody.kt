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
 * Okhttp ResponseBody
 *
 * 2024-01-05 01:29:15 周五 上午
 * @author crowforkotlin
 */
class MangaXProgressResponseBody(
    private val url: String,
    private val internalProgressListener: InternalProgressListener,
    private val responseBody: ResponseBody,
) : ResponseBody() {
    companion object {
        // MainLopper 用于在UI线程中执行...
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
        return object : ForwardingSource(source) {
            var mTotalBytesRead: Long = 0
            var mLastTotalBytesRead: Long = 0
            var mCompleted: Boolean = false

            override fun read(
                sink: Buffer,
                byteCount: Long,
            ): Long {
                val bytesRead = super.read(sink, byteCount)
                if (bytesRead > 0L) mTotalBytesRead += bytesRead
                val isComplete = bytesRead == -1L
                if (!mCompleted && (mLastTotalBytesRead != mTotalBytesRead || isComplete)) {
                    mLastTotalBytesRead = mTotalBytesRead
                    mCompleted = isComplete
                    // 捕获本次读取的值，避免主线程执行回调时读到后续读取的累计值。
                    val totalBytesRead = mTotalBytesRead
                    val reportedLength = contentLength()
                    // 未知/零长度仅在 EOF 时用实际长度通知完成；读取期间不计算百分比。
                    val totalBytes =
                        when {
                            reportedLength > 0L -> reportedLength
                            isComplete -> totalBytesRead
                            else -> -1L
                        }
                    mHandler.post {
                        internalProgressListener.onProgress(url, totalBytesRead, totalBytes)
                    }
                }
                return bytesRead
            }
        }
    }
}
