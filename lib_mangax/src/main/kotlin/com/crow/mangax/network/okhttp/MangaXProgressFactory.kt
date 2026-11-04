package com.crow.mangax.network.okhttp

import androidx.annotation.MainThread
import java.util.concurrent.ConcurrentHashMap

/**
 * Okhttp进度加载
 *
 * 2023-07-07 22:12:17 周五 下午
 * @author crowforkotlin
 */
class MangaXProgressFactory private constructor (val mUrl: String) {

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
        fun getProgressFactory(url: String): MangaXProgressFactory? {
            return mProgressManagerMap[url]
        }

        /**
         * 创建实例
         *
         * 2024-01-05 01:37:19 周五 上午
         * @author crowforkotlin
         */
        @MainThread
        fun createProgressListener(url: String, progressListener: MangaXProgressListener): MangaXProgressFactory {
            val progressFactory = MangaXProgressFactory(url)
            mProgressManagerMap.remove(url)
            mProgressManagerMap[url] = progressFactory
            return progressFactory.setProgressListener { iUrl, isComplete, percentage, bytesRead, totalBytes -> progressListener.onProgress(iUrl, isComplete, percentage, bytesRead, totalBytes) }
        }

        /**
         * 清空数据
         *
         * 2024-01-05 01:36:05 周五 上午
         * @author crowforkotlin
         */
        fun clear() { mProgressManagerMap.clear() }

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
    val mRequestProgressListener = object : MangaXProgressResponseBody.InternalProgressListener {
        override fun onProgress(url: String, bytesRead: Long, totalBytes: Long) {
            mProgressPercentage = ((bytesRead / totalBytes.toDouble()) * 100).toInt()
            val isComplete = mProgressPercentage >= 100
            if (isComplete) {
                remove()
                removeProgressListener()
            }
            mProgressListener?.onProgress(url, isComplete, mProgressPercentage, bytesRead, totalBytes)
        }
    }

    /**
     * 初始化路径
     *
     * 2024-01-05 01:42:30 周五 上午
     * @author crowforkotlin
     */

    /**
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
        mProgressManagerMap.remove(url)
        return this
    }
}
