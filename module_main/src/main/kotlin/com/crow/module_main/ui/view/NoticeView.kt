package com.crow.module_main.ui.view

import android.content.Context
import android.content.ContextWrapper
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.LifecycleCoroutineScope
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
    lifecycleScope.launch {
        var noticeDialog: AlertDialog? = null
        val version: Long = MangaXPreferencesConfig.mNoticeVersion
        val remoteVersion: Long = response.version
        if (!shouldShowNotice(localVersion = version, remoteVersion = remoteVersion)) {
            // 二次校验命中已读版本时不会创建弹框，需释放旧入口预先占用的显示标记。
            dismissCallback()
            return@launch
        }
        val binding = layoutInflater.getNoticeBinding()
        val controller = binding.requireNoticeController()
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
                dismissCallback()
            },
            onRetry = {},
        )
        lifecycleScope.initContent(binding = binding, resp = response)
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
        val canShow = !isShowing && shouldShowNotice(MangaXPreferencesConfig.mNoticeVersion, mResponse.version)
        if (canShow) {
            isShowing = true
            mContext.showNoticeDialog(mLayoutInflater, mLifecycleScope, mResponse) {
                isShowing = false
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
