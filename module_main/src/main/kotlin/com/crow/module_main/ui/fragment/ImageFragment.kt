package com.crow.module_main.ui.fragment

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isInvisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_main.R
import com.crow.module_main.databinding.MainFragmentImageBinding
import com.crow.module_main.ui.viewmodel.ImageViewModel
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 图片Fragemnt
 *
 * 2024-01-08 22:43:03 周一 下午
 * @author crowforkotlin
 */
class ImageFragment : BaseMviFragment<MainFragmentImageBinding>() {

    /**
     * 图片URL
     *
     * 2024-01-08 22:43:24 周一 下午
     * @author crowforkotlin
     */
    private var mImageUrl: String? = null

    /**
     * 图片名称
     *
     * 2024-01-08 22:43:51 周一 下午
     * @author crowforkotlin
     */
    private var mImageName: String? = null

    /**
     * WindowInsets属性 （状态栏属性设置等...）
     *
     * 2024-01-08 22:44:44 周一 下午
     * @author crowforkotlin
     */
    private var mWindowInsets: WindowInsetsControllerCompat? = null

    /**
     * ImageVM
     *
     * 2023-07-02 21:49:02 周日 下午
     */
    private val mImageVM: ImageViewModel by viewModel()

    private var mBitmap: Bitmap? = null

    /**
     * Reuqest Permission
     *
     * 2024-01-08 22:44:50 周一 下午
     * @author crowforkotlin
     */
    private val mActivitResult = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        if (permissions.all { it.value }) {
            saveBitmapToDCIM()
        } else {
            toast(getString(R.string.main_permission_tips))
            if (!shouldShowRequestPermissionRationale(android.Manifest.permission.READ_EXTERNAL_STORAGE) || !shouldShowRequestPermissionRationale(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).also { it.data = Uri.parse("package:${app.packageName}") })
            }
        }
    }

    /**
     * 进度加载工厂
     *
     * 2024-01-08 22:45:36 周一 下午
     * @author crowforkotlin
     */
    private var mProgressFactory : MangaXProgressFactory? = null

    /**
     * 保存图片至DCIM
     *
     * 2024-01-08 22:46:05 周一 下午
     * @author crowforkotlin
     */
    private fun saveBitmapToDCIM() {
        viewLifecycleOwner.lifecycleScope.launch {
            mImageVM.saveBitmapToDCIM(mBitmap ?: return@launch, mImageName!!).collect { state ->
                state.second
                    .doOnLoading { mBinding.refresh.autoRefreshAnimationOnly()  }
                    .doOnSuccess {
                        mBinding.refresh.finishRefresh(500)
                        toast("图片已保存至：${state.first}", false)
                    }
                    .doOnError { _, _ -> toast(getString(R.string.main_save_failure)) }
            }
        }
    }

    override fun getViewBinding(inflater: LayoutInflater) = MainFragmentImageBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom )
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin= insets.right
            }
        }

        // 初始化 设置状态栏暗色
        mWindowInsets = WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
        mWindowInsets?.isAppearanceLightStatusBars = false

        arguments?.let {

            mImageName = it.getString(MangaXStrings.NAME)
            mImageUrl = if (MangaXPreferencesConfig.mCoverOriginal) MangaXCoilViewHolder.getOriginalCover(it.getString(
                MangaXStrings.IMAGE_URL) ?: return) else it.getString(MangaXStrings.IMAGE_URL)
        }

        /*app.imageLoader.enqueue(
            ImageRequest.Builder(mContext)
                .allowConversionToBitmap(true)
                .allowHardware(true)
                .data(mImageUrl)
                .target(mBinding.photoview)
                .build()
        )*/

        mBinding.photoview.addOnImageEventListener(object : OnImageEventListener {
            override fun onImageLoadError(e: Throwable) { }
            override fun onImageLoaded() { }
            override fun onPreviewLoadError(e: Throwable) { }
            override fun onPreviewReleased() { }
            override fun onTileLoadError(e: Throwable) { }
            override fun onReady() {
                mBinding.photoview.apply {
                    minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_CUSTOM
                    val scale = 2f * maxOf(
                        width / sWidth.toFloat(),
                        height / sHeight.toFloat(),
                    )
                    maxScale = scale
                    doubleTapZoomScale = scale
                    resetScaleAndCenter()
                }
            }
        })

        mImageUrl?.let {
            val url = getImageUrlByProxy(it)
            mProgressFactory = MangaXProgressFactory.createProgressListener(url) { _, _, percentage, _, _ -> mBinding.loadingText.text = MangaXProgressFactory.formateProgress(percentage) }
            app.imageLoader.enqueue(
                ImageRequest.Builder(mContext)
                    .listener(
                        onSuccess = { _, _ ->
                            mBinding.loading.isInvisible = true
                            mBinding.loadingText.isInvisible = true
                        },
                        onError = { _, _ -> mBinding.loadingText.text = "-1%" },
                    )
                    .data(url)
                    .decoderFactory { result, option, _->
                        Decoder { DecodeResult( image = BitmapFactory.decodeStream(result.source.source().inputStream()).toDrawable(option.context.resources).asImage(), false) }
                    }
                    .target { mBinding.photoview.setImage(ImageSource.Bitmap(it.toBitmap().also { mBitmap = it }, false)) }
                    .build()
            )
        }
    }

    override fun initListener() {
        mBinding.mainImageDownload.setClickListener {
            if (mImageUrl == null || mImageName == null) return@setClickListener
            mActivitResult.launch(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE))
        }
    }

    override fun onDestroyView() {
        mBinding.photoview.recycle()
        mBitmap = null
        super.onDestroyView()
        mProgressFactory?.apply {
            remove()
            removeProgressListener()
        }
        mProgressFactory = null

        // 恢复状态栏亮色 同时 置空（防止泄漏...?）
        mWindowInsets?.isAppearanceLightStatusBars = !MangaXThemeExt.isDarkMode()
        mWindowInsets = null
    }
}