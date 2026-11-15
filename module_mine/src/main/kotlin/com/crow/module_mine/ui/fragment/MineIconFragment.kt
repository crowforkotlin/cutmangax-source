package com.crow.module_mine.ui.fragment

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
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
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.dialog.BaseLoadingFragment
import com.crow.base.ui.fragment.BaseFragmentImpl
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.compose.IconScreen
import com.crow.module_mine.ui.tools.CoilEngine
import com.crow.module_mine.ui.viewmodel.MineViewModel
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

/**
 * 头像查看页宿主。
 *
 * 只迁了页面宿主：渲染在 [IconScreen]，这里保留"修改头像"的全部业务链路
 * （PictureSelector 选图 → uCrop 裁剪 → 上传 → 更新资料），与迁移前逐行对应，
 * 不碰裁剪参数与上传意图。
 *
 * 继承 [BaseFragmentImpl] 而不是 `Fragment`：它同样只要求子类返回一个 View，
 * 但额外提供 [globalViewModel]（共享账号 ViewModel）与 `viewLifecycleScope`，
 * 换成裸 Fragment 就得自己重建这两样。
 */
class MineIconFragment : BaseFragmentImpl() {

    // WindowInsets属性 （状态栏属性设置等...）
    private var mWindowInsets: WindowInsetsControllerCompat? = null

    // 共享 用户VM
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    private val mVm: MineViewModel by viewModel()

    /** 当前头像路径，Compose 侧只读。 */
    private var mIconUrl by mutableStateOf<String?>(null)

    /** 未登录时不显示"修改头像"按钮。 */
    private var mCanEditIcon by mutableStateOf(false)

    /**
     * 加载中浮层的容器 id。
     *
     * 旧实现把浮层加在布局的根 FrameLayout 上（`mBinding.root.id`）；
     * ComposeView 自身不适合当 Fragment 容器，所以在它外面包一层 FrameLayout 并给它一个 id。
     */
    private var mHostId: Int = View.NO_ID

    override fun getView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        mHostId = View.generateViewId()
        val composeView = ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    IconScreen(
                        icon = mIconUrl,
                        canEdit = mCanEditIcon,
                        onEdit = ::showUploadIconDialog,
                    )
                }
            }
        }
        return FrameLayout(requireContext()).apply {
            id = mHostId
            // 沉浸式内边距加在根上，状态栏/导航栏那两条区域不再由 Compose 绘制，
            // 需要在这里补黑色，否则会露出宿主页面的浅色底。
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(composeView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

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
                mCanEditIcon = account != null
                mIconUrl = account?.mIcon
            }
        }

        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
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
                                    if (!url.isNullOrEmpty()) {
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
    }

    override fun initView(savedInstanceState: Bundle?) {
        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(view ?: return)

        // 初始化 设置状态栏暗色
        mWindowInsets = WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
        mWindowInsets?.isAppearanceLightStatusBars = false
    }

    /**
     * 修改头像。
     *
     * 先弹一个确认框说明用途，同意后再打开相册（单选，支持裁剪）。
     * 裁剪与上传的参数、回调顺序与迁移前完全一致，只是入口从 View 的点击监听
     * 换成了 Compose 的按钮回调。
     */
    private fun showUploadIconDialog() {
        requireContext().newMaterialDialog { dialog ->
            dialog.setView(TextView(dialog.context).also { textView ->
                textView.text = getString(R.string.mine_upload_icon_tips)
                textView.textSize = 18f
                textView.setPadding(resources.getDimensionPixelSize(com.crow.base.R.dimen.base_dp20))
                textView.typeface = MangaXFontProvider.viewTypeface(textView.context, bold = true)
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
                                BaseLoadingFragment.show(childFragmentManager, mHostId)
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
    }
}
