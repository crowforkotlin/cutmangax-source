package com.crow.mangax.ui.adapter

import androidx.viewbinding.ViewBinding
import com.crow.base.ui.recyclerView.BaseViewHolder
import com.crow.mangax.network.okhttp.MangaXProgressFactory

/**
 * ● LoadingVH
 *
 * ● 2024/3/28 23:04
 * @author crowforkotlin
 * @formatter:on
 */
open class MangaXLoadingViewHolder<VB: ViewBinding>(loadingVB: VB) : BaseViewHolder<VB>(loadingVB) {

    var mLoadingFactory: MangaXProgressFactory? = null

    inline fun loading(link: String, crossinline onProgress: Int.(String) -> Unit) {

        mLoadingFactory
            ?.removeProgressListener()
            ?.remove()

        mLoadingFactory = MangaXProgressFactory.createProgressListener(link) { _, _, percentage, _, _ ->
            percentage.onProgress(MangaXProgressFactory.formateProgress(percentage))
        }
    }
}