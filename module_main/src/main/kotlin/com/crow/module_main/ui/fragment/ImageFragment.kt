package com.crow.module_main.ui.fragment

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.app
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.R
import com.crow.module_main.ui.compose.image.ImageScreen
import com.crow.module_main.ui.viewmodel.ImageViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 图片预览页宿主。
 *
 * 只负责三件事：从导航参数算出最终图片地址、处理保存到本地的权限与写文件、
 * 维护状态栏明暗；渲染全在 [ImageScreen]。
 *
 * 这里没有继承 BaseMviFragment：基类要求子类提供 ViewBinding，而本页根视图是
 * ComposeView。保存图片用到的 [ImageViewModel] 与权限回调与旧实现保持一致。
 */
class ImageFragment : Fragment() {

    private val mImageVM: ImageViewModel by viewModel()

    /** 保存到本地要用的原始位图，由 Compose 侧解码成功后回传。 */
    private var mBitmap: Bitmap? = null

    /** 写文件期间禁用按钮，避免连点产生多个文件。 */
    private var mSaving by mutableStateOf(false)

    private var mWindowInsets: WindowInsetsControllerCompat? = null

    /**
     * 最终图片地址。
     *
     * 用 lazy 是因为参数在 onCreateView 之后才稳定被读取；
     * "原图"开关在这里生效，与旧实现一致。
     */
    private val mImageUrl: String? by lazy {
        val raw = arguments?.getString(MangaXStrings.IMAGE_URL) ?: return@lazy null
        val url = if (MangaXPreferencesConfig.mCoverOriginal) {
            MangaXCoilViewHolder.getOriginalCover(raw)
        } else {
            raw
        }
        getImageUrlByProxy(url)
    }

    private val mImageName: String? by lazy { arguments?.getString(MangaXStrings.NAME) }

    private val mActivityResult = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            saveBitmapToDCIM()
        } else {
            toast(getString(R.string.main_permission_tips))
            // 勾了"不再询问"之后系统不会再弹框，只能引导去应用详情页手动开
            if (!shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE) ||
                !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            ) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).also {
                        it.data = Uri.parse("package:${app.packageName}")
                    }
                )
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            // 沉浸式内边距让内容避开系统栏，而系统栏那两条区域由这里的底色补黑；
            // 不补的话图片页上下会露出宿主页面的浅色底。
            setBackgroundColor(android.graphics.Color.BLACK)
            setContent {
                MangaXTheme {
                    ImageScreen(
                        url = mImageUrl.orEmpty(),
                        isSaving = mSaving,
                        onBack = ::navigateBackSafely,
                        onSave = ::requestSave,
                        onImageLoaded = { bitmap -> mBitmap = bitmap },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 与旧布局一致：图片顶到状态栏下面，但按钮要让开底部导航栏
        immersionPadding(view)

        // 本页底色是黑的，状态栏图标必须用浅色，否则深色主题下会看不清
        mWindowInsets = WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
        mWindowInsets?.isAppearanceLightStatusBars = false
    }

    override fun onDestroyView() {
        mBitmap = null
        super.onDestroyView()

        // 恢复状态栏亮色并置空，避免本页设置泄漏到别的页面
        mWindowInsets?.isAppearanceLightStatusBars = !MangaXThemeExt.isDarkMode()
        mWindowInsets = null
    }

    private fun navigateBackSafely() {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    private fun requestSave() {
        if (mImageUrl.isNullOrEmpty() || mImageName.isNullOrEmpty()) return
        mActivityResult.launch(
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
        )
    }

    private fun saveBitmapToDCIM() {
        val bitmap = mBitmap ?: return
        val name = mImageName ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            mImageVM.saveBitmapToDCIM(bitmap, name).collect { state ->
                state.second
                    .doOnLoading { mSaving = true }
                    .doOnSuccess {
                        mSaving = false
                        toast("图片已保存至：${state.first}", false)
                    }
                    .doOnError { _, _ ->
                        mSaving = false
                        toast(getString(R.string.main_save_failure))
                    }
            }
        }
    }
}
