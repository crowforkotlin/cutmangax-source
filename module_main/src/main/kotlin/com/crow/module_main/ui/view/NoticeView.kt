package com.crow.module_main.ui.view

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleCoroutineScope
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.click.BaseIEventInterval
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_main.databinding.MainNoticeLayoutBinding
import com.crow.module_main.model.config.Notice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

fun Context.showNoticeDialog(
    layoutInflater: LayoutInflater,
    isForce: Boolean,
    dismissCallback: (() -> Unit)? = null,
    retry: () -> Unit,
): Pair<MainNoticeLayoutBinding, AlertDialog> {
    val binding = layoutInflater.getNoticeBinding()
    return binding to
        newMaterialDialog { dialog ->
            (binding.scrollview.layoutParams as ConstraintLayout.LayoutParams).matchConstraintMaxHeight =
                (resources.displayMetrics.heightPixels / 1.5).toInt()
            if (!isForce) {
                binding.close.animateFadeIn()
                binding.close.isClickable = true
            }
            binding.close.setClickListener { dismissCallback?.invoke() }
            binding.readed.setClickListener { dismissCallback?.invoke() }
            binding.retry.setClickListener { retry() }
            dialog.setCancelable(false)
            dialog.setView(binding.root)
        }
}

fun LayoutInflater.getNoticeBinding() = MainNoticeLayoutBinding.inflate(this)

fun Context.showNoticeDialog(
    layoutInflater: LayoutInflater,
    lifecycleScope: LifecycleCoroutineScope,
    response: Notice,
    dismissCallback: () -> Unit,
) {
    lifecycleScope.launch {
        var noticeDialog: AlertDialog? = null
        val version: Long = MangaXPreferencesConfig.mNoticeVersion
        val remoteVersion: Long = response.version
        if (version >= remoteVersion) return@launch
        val binding = layoutInflater.getNoticeBinding()
        (binding.scrollview.layoutParams as ConstraintLayout.LayoutParams).matchConstraintMaxHeight =
            (resources.displayMetrics.heightPixels / 1.5).toInt()
        launch {
            app.imageLoader.execute(
                ImageRequest
                    .Builder(app)
                    .data(com.crow.mangax.R.drawable.base_icon_app) // 加载的图片地址或占位符
                    .decoderFactory { result, option, _ ->
                        Decoder {
                            DecodeResult(
                                image =
                                    BitmapFactory
                                        .decodeStream(
                                            result.source.source().inputStream(),
                                        ).toDrawable(option.context.resources)
                                        .asImage(),
                                false,
                            )
                        }
                    }.target { binding.icon.setImageBitmap((it as BitmapDrawable).bitmap) }
                    .build(),
            )
            app.imageLoader.execute(
                ImageRequest
                    .Builder(app)
                    .data(response.avatar) // 加载的图片地址或占位符
                    .decoderFactory { result, option, _ ->
                        Decoder {
                            DecodeResult(
                                image =
                                    BitmapFactory
                                        .decodeStream(
                                            result.source.source().inputStream(),
                                        ).toDrawable(option.context.resources)
                                        .asImage(),
                                false,
                            )
                        }
                    }.target { binding.icon.setImageBitmap(it.toBitmap()) }
                    .build(),
            )
        }
        val dismiss: BaseIEventInterval<View> =
            BaseIEventInterval {
                // 取两者最大值再写：本地已读可能比远端更高（远端回退过版本号），
                // 直接写 remoteVersion 会把它改小，导致同一条公告下次启动又弹。
                MangaXPreferencesConfig.saveNoticeVersion(maxOf(MangaXPreferencesConfig.mNoticeVersion, remoteVersion))
                noticeDialog?.dismiss()
                dismissCallback()
            }
        binding.close.setClickListener(iEven = dismiss)
        binding.readed.setClickListener(iEven = dismiss)
        binding.loading.isGone = true
        binding.icon.animateFadeIn()
        binding.readed.animateFadeIn()
        binding.close.isClickable = false
        binding.readed.isClickable = false
        binding.loading.isInvisible = true
        binding.author.text = response.author
        binding.time.text = response.time
        binding.content.text = response.content
        if (response.forceSeconds > 0) {
            lifecycleScope.launch {
                val forceTime = response.forceSeconds
                repeat(forceTime) {
                    if (isActive) {
                        binding.readed.text = "${forceTime - it}"
                        delay(1000)
                    }
                }
                binding.readed.text = response.buttonText
                binding.readed.isClickable = true
                binding.close.isClickable = true
            }
        } else {
            binding.readed.text = response.buttonText
            binding.close.isClickable = true
            binding.readed.isClickable = true
        }
        noticeDialog =
            newMaterialDialog { dialog ->
                dialog.setCancelable(false)
                dialog.setView(binding.root)
            }
    }
}

fun LifecycleCoroutineScope.initContent(
    binding: MainNoticeLayoutBinding,
    resp: Notice,
    skipForce: Boolean = false,
) {
    binding.loading
        .animateFadeOut(BaseEvent.BASE_FLAG_TIME_1000 shr 1)
        .withEndAction {
            binding.icon.animateFadeIn()
            binding.readed.animateFadeIn()
            binding.close.isClickable = false
            binding.readed.isClickable = false
            binding.loading.isInvisible = true
            binding.author.text = resp.author
            binding.time.text = resp.time
            binding.content.text = resp.content
            launch {
                app.imageLoader.execute(
                    ImageRequest
                        .Builder(app)
                        .data(com.crow.mangax.R.drawable.base_icon_app) // 加载的图片地址或占位符
                        .decoderFactory { result, option, _ ->
                            Decoder {
                                DecodeResult(
                                    image =
                                        BitmapFactory
                                            .decodeStream(
                                                result.source.source().inputStream(),
                                            ).toDrawable(option.context.resources)
                                            .asImage(),
                                    false,
                                )
                            }
                        }.target { binding.icon.setImageBitmap(it.toBitmap()) }
                        .build(),
                )
                app.imageLoader.enqueue(
                    ImageRequest
                        .Builder(app)
                        .data(resp.avatar) // 加载的图片地址或占位符
                        .decoderFactory { result, option, _ ->
                            Decoder {
                                DecodeResult(
                                    image =
                                        BitmapFactory
                                            .decodeStream(
                                                result.source.source().inputStream(),
                                            ).toDrawable(option.context.resources)
                                            .asImage(),
                                    false,
                                )
                            }
                        }.target { binding.icon.setImageBitmap(it.toBitmap()) }
                        .build(),
                )
            }
            if (resp.forceSeconds > 0 && !skipForce) {
                launch {
                    val forceTime = resp.forceSeconds
                    repeat(forceTime) {
                        if (isActive) {
                            binding.readed.text = "${forceTime - it}"
                            delay(1000)
                        }
                    }
                    binding.close.animateFadeIn()
                    binding.readed.text = resp.buttonText
                    binding.readed.isClickable = true
                    binding.close.isClickable = true
                }
            } else {
                binding.close.animateFadeIn()
                binding.readed.text = resp.buttonText
                binding.close.isClickable = true
                binding.readed.isClickable = true
            }
        }
}

fun MainNoticeLayoutBinding.initFailureView() {
    if (loading.isVisible || retry.isGone) {
        loading
            .animateFadeOut()
            .withEndAction {
                loading.isInvisible = true
                retry.animateFadeIn()
            }
    }
}

inline fun MainNoticeLayoutBinding.initRetryView(crossinline endAction: () -> Unit) {
    if (retry.isVisible) {
        retry
            .animateFadeOut()
            .withEndAction {
                retry.isGone = true
                if (loading.isInvisible) {
                    loading
                        .animateFadeIn()
                        .withEndAction { endAction() }
                } else {
                    endAction()
                }
            }
    }
}

class NoticeDialog(
    mContext: Context,
    mLayoutInflater: LayoutInflater,
    mLifecycleScope: LifecycleCoroutineScope,
    mResponse: Notice,
) {
    companion object {
        private var isShowing = false
    }

    init {
        if (!isShowing && (mResponse.version > MangaXPreferencesConfig.mNoticeVersion)) {
            isShowing = true
            mContext.showNoticeDialog(mLayoutInflater, mLifecycleScope, mResponse) {
                isShowing = false
            }
        }
    }
}
