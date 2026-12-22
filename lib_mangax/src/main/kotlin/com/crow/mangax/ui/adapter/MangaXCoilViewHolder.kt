package com.crow.mangax.ui.adapter

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.viewbinding.ViewBinding
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator

open class MangaXCoilViewHolder<VB : ViewBinding>(
    val binding: VB,
) : MangaXLoadingViewHolder<VB>(binding) {
    companion object {
        val mRegex = Regex("""\.(jpg|jpeg|png|gif|webp|jfif)(\.\d+x\d+\..+)""", RegexOption.IGNORE_CASE)

        fun getOriginalCover(url: String): String = url.replace(mRegex, ".$1")
    }

    protected lateinit var mLoading: CircularProgressIndicator
    protected lateinit var mLoadingText: TextView
    protected lateinit var mImage: ImageView
    protected lateinit var mSubsamplingScaleImageView: SubsamplingScaleImageView
    protected lateinit var mRetry: MaterialButton

    fun initComponent(
        loading: CircularProgressIndicator,
        text: TextView,
        image: ImageView? = null,
        button: MaterialButton? = null,
        subsamplingScaleImageView: SubsamplingScaleImageView? = null,
    ) {
        mLoading = loading
        mLoading.setVisibilityAfterHide(View.INVISIBLE)
        mLoadingText = text
        if (image != null) {
            mImage = image
        }
        if (button != null) {
            mRetry = button
        }
        if (subsamplingScaleImageView != null) {
            mSubsamplingScaleImageView = subsamplingScaleImageView
        }
    }

    fun loadCoverImage(url: String) {
        val cover = if (MangaXPreferencesConfig.mCoverOriginal) getOriginalCover(url) else url
        mLoading.isVisible = true
        mLoadingText.isVisible = true
        mLoadingText.text = MangaXProgressFactory.PERCENT_0
        mLoading.progress = 0
        loading(cover) { mLoadingText.text = it }
        app.imageLoader.enqueue(
            ImageRequest
                .Builder(itemView.context)
                .listener(
                    onSuccess = { _, _ ->
                        mLoading.isInvisible = true
                        mLoadingText.isInvisible = true
                    },
                    onError = { _, _ -> mLoadingText.text = "-1%" },
                ).data(cover)
                .target(mImage)
                .build(),
        )
    }
}
