package com.crow.mangax.ui.adapter

import androidx.viewbinding.ViewBinding
import com.crow.base.ui.recyclerView.BaseViewHolder
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * ● LoadingVH
 *
 * ● 2024/3/28 23:04
 * @author crowforkotlin
 * @formatter:on
 */
open class MangaXLoadingViewHolder<VB : ViewBinding>(
    loadingVB: VB,
) : BaseViewHolder<VB>(loadingVB) {
    var mLoadingFactory: MangaXProgressFactory? = null

    inline fun loading(
        link: String,
        crossinline onProgress: Int.(String) -> Unit,
    ) {
        loadingWithBytes(link) { percentage, _, _ ->
            percentage.onProgress(MangaXProgressFactory.formateProgress(percentage))
        }
    }

    /**
     * 注册进度监听，并把「已读字节数」也交给调用方。
     *
     * key 必须与拦截器用的 `request.url.toString()` 一致：那是 OkHttp 规范化后的串，
     * 而这里拿到的是业务侧拼出来的原串。两者只要有一处差别（重复斜杠、百分号编码、
     * 默认端口被省略……）查表就落空，进度永远是 0%。所以这里也过一次 `toHttpUrl()`。
     *
     * 另外 Content-Length 缺失时（分块传输）百分比算不出来，调用方可以用字节数兜底。
     */
    inline fun loadingWithBytes(
        link: String,
        crossinline onProgress: (percentage: Int, bytesRead: Long, totalBytes: Long) -> Unit,
    ) {
        mLoadingFactory
            ?.removeProgressListener()
            ?.remove()

        val key = runCatching { link.toHttpUrl().toString() }.getOrDefault(link)
        mLoadingFactory =
            MangaXProgressFactory.createProgressListener(key) { _, _, percentage, bytesRead, totalBytes ->
                onProgress(percentage, bytesRead, totalBytes)
            }
    }
}
