package com.crow.mangax.network.okhttp

import androidx.annotation.MainThread
import java.util.concurrent.ConcurrentHashMap

/**
 * Okhttp进度加载
 *
 * 2023-07-07 22:12:17 周五 下午
 * @author crowforkotlin
 */
class MangaXProgressFactory private constructor(
    val mUrl: String,
) {
    companion object {
        const val PERCENT_0 = "0%"

        /**
         * 存储映射Url : Instance
         *
         * 2024-01-05 01:38:02 周五 上午
         * @author crowforkotlin
         */
        private val mProgressManagerMap: ConcurrentHashMap<String, MangaXProgressFactory> = ConcurrentHashMap()

        /**
         * 获取实例
         *
         * 2024-01-05 01:37:51 周五 上午
         * @author crowforkotlin
         */
        fun getProgressFactory(url: String): MangaXProgressFactory? = mProgressManagerMap[url]

        /**
         * 创建实例
         *
         * 2024-01-05 01:37:19 周五 上午
         * @author crowforkotlin
         */
        @MainThread
        fun createProgressListener(
            url: String,
            progressListener: MangaXProgressListener,
        ): MangaXProgressFactory {
            // 与拦截器里那条 "img progress factory for ... -> bool" 对照：
            // 这里打印注册时用的 key，那边打印查询用的 key，两边不一致就是查不到的原因。
            if (com.crow.mangax.BuildConfig.DEBUG) {
                android.util.Log.d("CutmangaxProgress", "register $url")
            }
            val progressFactory = MangaXProgressFactory(url).setProgressListener(progressListener)
            mProgressManagerMap[url] = progressFactory
            return progressFactory
        }

        /**
         * 清空数据
         *
         * 2024-01-05 01:36:05 周五 上午
         * @author crowforkotlin
         */
        fun clear() {
            mProgressManagerMap.clear()
        }

        /**
         * 格式化字符串
         *
         * 2024-01-05 01:36:38 周五 上午
         * @author crowforkotlin
         */
        fun formateProgress(progress: Int) = "$progress%"
    }

    /**
     * 监听回调
     *
     * 2024-01-05 01:39:01 周五 上午
     * @author crowforkotlin
     */
    private var mProgressListener: MangaXProgressListener? = null

    /**
     * 进度百分比
     *
     * 2024-01-05 01:39:23 周五 上午
     * @author crowforkotlin
     */
    private var mProgressPercentage: Int = -1

    /**
     * 进度监听实现类
     *
     * 2024-01-05 01:39:41 周五 上午
     * @author crowforkotlin
     */
    val mRequestProgressListener =
        object : MangaXProgressResponseBody.InternalProgressListener {
            override fun onProgress(
                url: String,
                bytesRead: Long,
                totalBytes: Long,
            ) {
                val safeBytesRead = bytesRead.coerceAtLeast(0L)
                // 未知长度在读到 EOF 前保持 0%；ResponseBody 在 EOF 时传入实际总长度。
                val isComplete = totalBytes >= 0L && safeBytesRead >= totalBytes
                mProgressPercentage =
                    when {
                        isComplete -> 100
                        totalBytes > 0L -> ((safeBytesRead.toDouble() / totalBytes) * 100).toInt().coerceIn(0, 99)
                        else -> 0
                    }
                val listener = mProgressListener
                try {
                    listener?.onProgress(url, isComplete, mProgressPercentage, safeBytesRead, totalBytes)
                } finally {
                    if (isComplete) {
                        remove()
                        // 回调中重新设置的监听器不属于本次请求的清理对象。
                        if (mProgressListener === listener) removeProgressListener()
                    }
                }
            }
        }

    /**
     * 初始化路径
     *
     * 2024-01-05 01:42:30 周五 上午
     * @author crowforkotlin

     * 设置进度监听器
     *
     * 2024-01-05 01:33:07 周五 上午
     * @author crowforkotlin
     */
    fun setProgressListener(listener: MangaXProgressListener): MangaXProgressFactory {
        mProgressListener = listener
        return this
    }

    /**
     * 移除进度回调监听器
     *
     * 2024-01-05 01:32:19 周五 上午
     * @author crowforkotlin
     */
    @MainThread
    fun removeProgressListener(): MangaXProgressFactory {
        mProgressListener = null
        return this
    }

    /**
     * 移除Key
     *
     * 2024-01-05 01:31:21 周五 上午
     * @author crowforkotlin
     */
    @MainThread
    fun remove(url: String = mUrl): MangaXProgressFactory {
        mProgressManagerMap.remove(url, this)
        return this
    }
}
