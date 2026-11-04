package com.crow.module_book.ui.adapter.comic.reader

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.viewbinding.ViewBinding
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.asImage
import coil3.decode.BitmapFactoryDecoder
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.ui.adapter.MangaXLoadingViewHolder
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.davemorrissey.labs.subscaleview.decoder.SkiaPooledImageRegionDecoder
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/**
 * ● ComicVH
 *
 * ● 2024/3/28 23:14
 * @author crowforkotlin
 * @formatter:on
 */
open class ComicViewHolderMangaX<VB : ViewBinding>(val lifecycleCoroutineScope: LifecycleCoroutineScope, binding: VB) : MangaXLoadingViewHolder<VB>(binding) {

    lateinit var mSubsamplingScaleImageView: SubsamplingScaleImageView
    lateinit var mLoading: CircularProgressIndicator
    lateinit var mLoadingText: TextView
    private var mLoadingJob: Job? = null


    inline fun initImageListener(crossinline onReady: () -> Unit) {
        mSubsamplingScaleImageView.minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_CUSTOM
        mSubsamplingScaleImageView.addOnImageEventListener(object : OnImageEventListener {
            override fun onImageLoaded() {}
            override fun onPreviewLoadError(e: Throwable) {}
            override fun onPreviewReleased() {}
            override fun onTileLoadError(e: Throwable) {}
            override fun onReady() { onReady() }
            override fun onImageLoadError(e: Throwable) {
                mLoading.isInvisible = true
                mLoadingText.isInvisible = true
            }
        })
    }
    fun initComponent(
        loading: CircularProgressIndicator,
        loadingText: TextView,
        image: SubsamplingScaleImageView,
    ) {
        mLoading = loading
        mLoadingText = loadingText
        mSubsamplingScaleImageView = image
        mSubsamplingScaleImageView.regionDecoderFactory = SkiaPooledImageRegionDecoder.Factory()
    }
    fun loadLongStriptImage(link: String) {
        mLoadingJob?.cancel()
        mLoadingJob = lifecycleCoroutineScope.launch {
            initComponent()
            initItemViewHeight()
            loading(link) {
                mLoading.setProgressCompat(if(this < 0) 0 else this, true)
                mLoadingText.text = it
            }
            loadImage(link)
        }
    }
    fun loadPageImage(link: String) {
        mLoadingJob?.cancel()
        mLoadingJob = lifecycleCoroutineScope.launch {
            initComponent()
            loading(link) {
                mLoading.setProgressCompat(if(this < 0) 0 else this, true)
                mLoadingText.text = it
            }
            loadImage(link)
        }
    }
    private suspend fun loadImage(link: String) {
        coroutineScope {
            async {
                SingletonImageLoader.get(app).execute(
                    ImageRequest.Builder(itemView.context)
                        .listener(
                            onSuccess = { _, _ ->
                                mLoading.isInvisible = true
                                mLoadingText.isInvisible = true
                            },
                            onError = { _, _ ->
                                mLoadingText.text = MangaXProgressFactory.formateProgress(-1)
                                mLoadingJob?.cancel()
                                mLoadingJob = lifecycleCoroutineScope.launch {
                                    delay(500L)
                                    loadImage(link)
                                }
                            },
                        )
                        .data(link)
                        .decoderFactory { result, option, loader->
                            Decoder { DecodeResult( image = BitmapFactory.decodeStream(result.source.source().inputStream()).toDrawable(option.context.resources).asImage(), false) }
                        }
                        .build()
                )
            }.await().also { result ->

                result.image?.let { drawable ->
                    val bitmap = drawable.toBitmap()
                    mSubsamplingScaleImageView.setImage(ImageSource.Bitmap(bitmap, isCached = true))
                }
            }
        }
    }
    private fun initItemViewHeight(): Boolean {
        val isInitTaskHeight = itemView.tag == null
        if (isInitTaskHeight) {
            itemView.tag = itemView
            itemView.updateLayoutParams<ViewGroup.LayoutParams> {
                height = itemView.resources.displayMetrics.heightPixels shr 1
            }
        } else {
            itemView.updateLayoutParams<ViewGroup.LayoutParams> {
                height = itemView.resources.displayMetrics.heightPixels shr 1
            }
        }
        return isInitTaskHeight
    }

    private fun initComponent() {
        mSubsamplingScaleImageView.recycle()
        mLoading.isVisible = true
        mLoadingText.isVisible = true
        mLoadingText.text = MangaXProgressFactory.PERCENT_0
        mLoading.progress = 0
    }
}