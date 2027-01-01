package com.crow.module_main.ui.view

import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_main.databinding.MainNoticeLayoutBinding
import com.crow.module_main.model.config.Notice
import kotlinx.coroutines.launch

fun Context.showNoticeDialog(
    layoutInflater: LayoutInflater,
    isForce: Boolean,
    dismissCallback: (() -> Unit)? = null,
    retry: () -> Unit,
): Pair<MainNoticeLayoutBinding, AlertDialog> {
    val binding = layoutInflater.getNoticeBinding()
    binding.requireNoticeController().apply {
        configure(
            onDismiss = { dismissCallback?.invoke() },
            onRetry = retry,
        )
        showLoading(closeAllowed = !isForce)
    }
    return binding to
        newMaterialDialog { dialog ->
            dialog.setCancelable(false)
            dialog.setView(binding.root)
        }
}

fun LayoutInflater.getNoticeBinding(): MainNoticeLayoutBinding {
    val binding = MainNoticeLayoutBinding.inflate(this)
    val controller = NoticeUiController()
    binding.root.tag = controller
    val composeView = binding.noticeCompose
    // 弹框不在 Activity 的 View 树内，显式使用现有 Activity 作为生命周期与状态宿主。
    context.findComponentActivity()?.let { host ->
        composeView.setViewTreeLifecycleOwner(host)
        composeView.setViewTreeSavedStateRegistryOwner(host)
    }
    composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
    composeView.setContent {
        NoticeComposeContent(controller)
    }
    return binding
}

fun Context.showNoticeDialog(
    layoutInflater: LayoutInflater,
    lifecycleScope: LifecycleCoroutineScope,
    response: Notice,
    dismissCallback: () -> Unit,
) {
    val host = findComponentActivity()
    val version: Long = MangaXPreferencesConfig.mNoticeVersion
    val remoteVersion: Long = response.version
    if (host == null || host.isFinishing || host.isDestroyed ||
        !shouldShowNotice(localVersion = version, remoteVersion = remoteVersion)
    ) {
        // 宿主不可用或版本已读时无需创建弹框，释放旧入口预先占用的显示标记。
        dismissCallback()
        return
    }
    val binding = layoutInflater.getNoticeBinding()
    val controller = binding.requireNoticeController()
    var noticeDialog: AlertDialog? = null
    controller.configure(
        onDismiss = {
            // 取两者最大值再写：本地已读可能比远端更高（远端回退过版本号），
            // 直接写 remoteVersion 会把它改小，导致同一条公告下次启动又弹。
            MangaXPreferencesConfig.saveNoticeVersion(
                monotonicNoticeVersion(
                    localVersion = MangaXPreferencesConfig.mNoticeVersion,
                    remoteVersion = remoteVersion,
                ),
            )
            noticeDialog?.dismiss()
        },
        onRetry = {},
    )
    lifecycleScope.initContent(binding = binding, resp = response)
    val dialog =
        try {
            newMaterialDialog { materialDialog ->
                materialDialog.setCancelable(false)
                materialDialog.setView(binding.root)
            }
        } catch (_: WindowManager.BadTokenException) {
            // 宿主窗口令牌失效时无法展示，释放占用标记后安全结束本次流程。
            dismissCallback()
            return
        }
    noticeDialog = dialog
    val observer =
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                // 宿主销毁时只关闭真实弹框，由窗口回调统一完成清理。
                dialog.dismiss()
            }
        }
    dialog.setOnDismissListener {
        host.lifecycle.removeObserver(observer)
        dismissCallback()
    }
    host.lifecycle.addObserver(observer)
}

fun LifecycleCoroutineScope.initContent(
    binding: MainNoticeLayoutBinding,
    resp: Notice,
    skipForce: Boolean = false,
    cached: Boolean = false,
) {
    // 倒计时由 Compose 组合内协程负责，这里只同步内容与缓存展示状态。
    binding.noticeControllerOrNull()?.showContent(
        notice = resp,
        skipForce = skipForce,
        cached = cached,
    )
}

fun MainNoticeLayoutBinding.initFailureView() {
    noticeControllerOrNull()?.showFailure()
}

fun MainNoticeLayoutBinding.initRetryView(endAction: () -> Unit) {
    noticeControllerOrNull()?.initRetry(endAction)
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
        mLifecycleScope.launch {
            if (!isShowing) {
                isShowing = true
                mContext.showNoticeDialog(mLayoutInflater, mLifecycleScope, mResponse) {
                    isShowing = false
                }
            }
        }
    }
}

private fun MainNoticeLayoutBinding.noticeControllerOrNull(): NoticeUiController? = root.tag as? NoticeUiController

private fun MainNoticeLayoutBinding.requireNoticeController(): NoticeUiController =
    requireNotNull(noticeControllerOrNull()) { "Notice binding 缺少控制器" }

private fun Context.findComponentActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return current as? ComponentActivity
}
