package com.crow.module_mine.ui.fragment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.setPadding
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.dialog.BaseLoadingFragment
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.databinding.MineFragmentIconBinding
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.tools.CoilEngine
import com.crow.module_mine.ui.viewmodel.MineViewModel
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.OnImageEventListener
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.luck.picture.lib.basic.PictureSelector
import com.luck.picture.lib.config.SelectMimeType
import com.luck.picture.lib.config.SelectModeConfig
import com.luck.picture.lib.entity.LocalMedia
import com.luck.picture.lib.interfaces.OnResultCallbackListener
import com.yalantis.ucrop.UCrop
import com.yalantis.ucrop.UCropImageEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.viewmodel.ext.android.viewModel
import java.io.File

class MineIconFragment : BaseMviFragment<MineFragmentIconBinding>() {

    // WindowInsets属性 （状态栏属性设置等...）
    private var mWindowInsets: WindowInsetsControllerCompat? = null

    // 共享 用户VM
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    private val mVm: MineViewModel by viewModel()

    override fun getViewBinding(inflater: LayoutInflater) = MineFragmentIconBinding.inflate(inflater)

    override fun onDestroyView() {
        // 恢复状态栏亮色 同时 置空（防止泄漏...?）
        mWindowInsets?.isAppearanceLightStatusBars = !MangaXThemeExt.isDarkMode()
        mWindowInsets = null
        super.onDestroyView()

    }

    override fun initObserver(saveInstanceState: Bundle?) {
        // 用户信息 收集 因为是粘性直接收集即可初始化
        viewLifecycleScope {
            mMangaXVm.mAccount.collectLatest { account ->
                fragmentScope {
                    if (account == null) { mBinding.userIconEdit.visibility = View.GONE }
                    loadIcon(account?.mIcon, resources.getDimension(com.crow.base.R.dimen.base_dp24)) {
                        mBinding.image.setImage(ImageSource.Bitmap((it as BitmapDrawable).bitmap))
                    }
                }
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is MineIntent.UploadIcon -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            intent.withState {
                                BaseLoadingFragment.dismiss(childFragmentManager)
                                toast(getString(R.string.mine_upload_icon_failure))
                            }
                        }
                        .doOnSuccess {
                            intent.withState {
                                val url = intent.url
                                if(!url.isNullOrEmpty()) {
                                    mVm.input(MineIntent.UpdateInfo(avatar = url))
                                } else {
                                    BaseLoadingFragment.dismiss(childFragmentManager)
                                    toast(getString(R.string.mine_upload_icon_failure))
                                }
                            }
                        }
                }
                is MineIntent.UpdateInfo -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            intent.withState {
                                BaseLoadingFragment.dismiss(childFragmentManager)
                                toast(getString(R.string.mine_update_icon_failure))
                            }
                        }
                        .doOnSuccess {
                            intent.withState {
                                BaseLoadingFragment.dismiss(childFragmentManager)
                                toast(intent.message ?: return@withState)
                            }
                        }
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.contentFrame)

        // 初始化 设置状态栏暗色
        mWindowInsets = WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
        mWindowInsets?.isAppearanceLightStatusBars = false
    }

    override fun initListener() {

        mBinding.image.addOnImageEventListener(object : OnImageEventListener {
            override fun onImageLoadError(e: Throwable) { }
            override fun onImageLoaded() { }
            override fun onPreviewLoadError(e: Throwable) { }
            override fun onPreviewReleased() { }
            override fun onTileLoadError(e: Throwable) { }
            override fun onReady() {
                mBinding.image.apply {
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

        // 修改头像 点击事件监听
        mBinding.userIconEdit.setClickListener {

            //  创建一个MaterialDialog用于提示，同意后打开相册（支持裁剪）
            mContext.newMaterialDialog { dialog ->
                dialog.setView(TextView(dialog.context).also { textView ->
                    textView.text = getString(R.string.mine_upload_icon_tips)
                    textView.textSize = 18f
                    textView.setPadding(resources.getDimensionPixelSize(com.crow.base.R.dimen.base_dp20))
                    textView.typeface = Typeface.defaultFromStyle(Typeface.BOLD)
                    textView.gravity = Gravity.CENTER or Gravity.CENTER_VERTICAL
                })
                dialog.setTitle(getString(R.string.mine_upload_icon_tips_title))
                dialog.setPositiveButton(R.string.mine_upload_icon_tips_agreen) { dialogs, _ ->
                    dialogs.dismiss()
                    PictureSelector.create(this)
                        .openGallery(SelectMimeType.ofImage())
                        .setSelectionMode(SelectModeConfig.SINGLE)
                        .setImageEngine(CoilEngine.INSTANCE)
                        .setCropEngine { fragment, srcUri, destinationUri, dataSource, requestCode ->
                            val uCrop = UCrop.of(srcUri, destinationUri, dataSource)
                            uCrop.setImageEngine(object : UCropImageEngine {
                                override fun loadImage(context: Context?, url: Uri?, maxWidth: Int, maxHeight: Int, call: UCropImageEngine.OnCallbackListener<Bitmap>?) {}
                                override fun loadImage(context: Context, url: String, imageView: ImageView) {
                                    app.imageLoader.enqueue(
                                        ImageRequest.Builder(context)
                                            .data(getImageUrlByProxy(url))
                                            .target(imageView)
                                            .build()
                                    )
                                }
                            })
                            uCrop.withOptions(UCrop.Options().also { it.isDarkStatusBarBlack(true) })
                            uCrop.start(fragment.requireActivity(), fragment, requestCode)
                        }
                        .forResult(object : OnResultCallbackListener<LocalMedia?> {
                            override fun onResult(result: ArrayList<LocalMedia?>?) {
                                val cutImgFile = File(result?.get(0)?.cutPath ?: return)
                                launchDelay(200L) {
                                    BaseLoadingFragment.show(childFragmentManager, mBinding.root.id)
                                    delay(200L)
                                    mVm.input(MineIntent.UploadIcon(cutImgFile))
                                }
                            }
                            override fun onCancel() {
                                launchDelay(200L) {
                                    val window = requireActivity().window
                                    WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
                                }
                            }
                        })
                }
            }

//            requireActivity().supportFragmentManager.setFragmentResult("CHANGE-ICON", bundleOf())
        }
    }
}