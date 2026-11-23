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
            override fun onReady() {
                // 图片真正可画了才收圈。
                // 原来是在 Coil 的 onSuccess 里收——那时只是下载/解码完成，还没 setImage，
                // 于是圈先消失、图后出现（"图片突然出现"就是这段空档）。
                mLoading.isInvisible = true
                mLoadingText.isInvisible = true
                onReady()
            }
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
            showProgress(link)
            loadImage(link)
        }
    }
    fun loadPageImage(link: String) {
        mLoadingJob?.cancel()
        mLoadingJob = lifecycleCoroutineScope.launch {
            initComponent()
            showProgress(link)
            loadImage(link)
        }
    }
    /**
     * 把下载进度写到指示器与文字上。
     *
     * 三种情况要分开显示：能算出百分比就给百分比；服务器用分块传输（没有
     * Content-Length）时百分比永远是 0，这时给已下载字节数，至少能看出在动；
     * 失败时给 -1%（沿用原约定）。
     */
    private fun showProgress(link: String) {
        loadingWithBytes(link) { percentage, bytesRead, totalBytes ->
            mLoading.setProgressCompat(if (percentage < 0) 0 else percentage, true)
            mLoadingText.text = when {
                percentage < 0 -> MangaXProgressFactory.formateProgress(-1)
                totalBytes > 0L -> MangaXProgressFactory.formateProgress(percentage)
                bytesRead > 0L -> formatBytes(bytesRead)
                else -> MangaXProgressFactory.PERCENT_0
            }
        }
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format("%.1fM", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> String.format("%.0fK", bytes / 1024.0)
        else -> "${bytes}B"
    }

    private suspend fun loadImage(link: String) {
        coroutineScope {
            async {
                SingletonImageLoader.get(app).execute(
                    ImageRequest.Builder(itemView.context)
                        .listener(
                            // 收圈交给 SubsamplingScaleImageView 的 onReady（图真正可画时），
                            // 这里不再提前收，否则会先空一帧再出图
                            onSuccess = { _, _ -> },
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

                val drawable = result.image
                if (drawable == null) {
                    // 没有图可画：收圈并提示，别让圈一直转
                    mLoading.isInvisible = true
                    mLoadingText.text = MangaXProgressFactory.formateProgress(-1)
                } else {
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