import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import androidx.activity.result.contract.ActivityResultContracts
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import com.crow.base.application.app
import com.crow.base.tools.extensions.isLatestVersion
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.dialog.BaseDialogFragment
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_main.R
import com.crow.module_main.databinding.MainUpdateLayoutBinding
import com.crow.module_main.databinding.MainUpdateUrlLayoutBinding
import com.crow.module_main.model.config.UpdateAction
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.model.config.UpdateLaunch
import com.crow.module_main.model.config.nextUpdateAction
import com.crow.module_main.model.config.resolveUpdateLaunch
import com.crow.module_main.ui.adapter.MainAppUpdateRv
import com.crow.module_main.ui.view.UpdateForegroundService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// 异步 show 已提交但 Fragment 尚未 attach 时 findFragmentByTag 仍为空，
// 用弱键记录待显示标签防止重复提交，同时避免静态引用持有宿主导致泄露。
private object PendingDialogGuard {
    private val pending = java.util.WeakHashMap<FragmentManager, MutableSet<String>>()

    @Synchronized
    fun tryAcquireUpdate(fragmentManager: FragmentManager): Boolean {
        if (fragmentManager.isDestroyed) {
            pending.remove(fragmentManager)
            return false
        }
        if (fragmentManager.isStateSaved) return false
        val tags = pending[fragmentManager]
        if (!tags.isNullOrEmpty()) return false
        pending.getOrPut(fragmentManager) { mutableSetOf() }.add("UpdateDialog")
        return true
    }

    @Synchronized
    fun tryAcquireUpdateGo(fragmentManager: FragmentManager): Boolean {
        if (fragmentManager.isDestroyed) {
            pending.remove(fragmentManager)
            return false
        }
        if (fragmentManager.isStateSaved) return false
        val tags = pending[fragmentManager]
        if (!tags.isNullOrEmpty()) return false
        pending.getOrPut(fragmentManager) { mutableSetOf() }.add("UpdateGoDialog")
        return true
    }

    @Synchronized
    fun release(
        fragmentManager: FragmentManager,
        tag: String,
    ) {
        val tags = pending[fragmentManager] ?: return
        tags.remove(tag)
        if (tags.isEmpty()) pending.remove(fragmentManager)
    }
}

class UpdateDialog : BaseDialogFragment<MainUpdateLayoutBinding>() {
    companion object {
        fun show(
            fragmentManager: FragmentManager,
            mResponse: UpdateInfo,
        ) {
            if (isLatestVersion(latest = mResponse.latest.versionCode.toLong())) {
                toast(app.getString(R.string.main_update_tips))
            } else {
                // 宿主已销毁或状态已保存时不提交事务，也不占用待显示标记，便于后续恢复重试。
                if (fragmentManager.isDestroyed) {
                    PendingDialogGuard.release(fragmentManager, "UpdateDialog")
                    PendingDialogGuard.release(fragmentManager, "UpdateGoDialog")
                    return
                }
                if (fragmentManager.isStateSaved) return
                val updateShowing = fragmentManager.findFragmentByTag("UpdateDialog") != null
                val goShowing = fragmentManager.findFragmentByTag("UpdateGoDialog") != null
                if (updateShowing) PendingDialogGuard.release(fragmentManager, "UpdateDialog")
                if (goShowing) PendingDialogGuard.release(fragmentManager, "UpdateGoDialog")
                if (updateShowing || goShowing) return
                if (!PendingDialogGuard.tryAcquireUpdate(fragmentManager)) return
                try {
                    UpdateDialog()
                        .also {
                            it.arguments = Bundle().apply { putString("Response", toJson(mResponse)) }
                        }.show(fragmentManager, "UpdateDialog")
                } catch (_: IllegalStateException) {
                    // 提交失败时释放占位，避免后续更新检查被永久拦截。
                    PendingDialogGuard.release(fragmentManager, "UpdateDialog")
                } catch (error: RuntimeException) {
                    PendingDialogGuard.release(fragmentManager, "UpdateDialog")
                    throw error
                }
            }
        }
    }

    private var mResponse: UpdateInfo? = null
    private var goDialogRequested = false

    override fun isApplyDefaultStyle(): Boolean = false

    override fun getViewBinding(layoutInflater: LayoutInflater) = MainUpdateLayoutBinding.inflate(layoutInflater)

    override fun onStart() {
        super.onStart()
        PendingDialogGuard.release(parentFragmentManager, "UpdateDialog")
        dialog?.setCancelable(false)
    }

    override fun onDestroy() {
        PendingDialogGuard.release(parentFragmentManager, "UpdateDialog")
        super.onDestroy()
    }

    override fun MaterialAlertDialogBuilder.initDialog() {
        initUpdateDialog(
            mResponse ?: return,
            onDismissClick = {
                // 记下用户跳过的版本：后台轮询据此不再重复弹同一个版本，
                // 远端发更大的 versionCode 时比较失效，重新开始提示。
                mResponse?.let { response ->
                    if (!response.force) {
                        MangaXPreferencesConfig.saveSkipUpdateVersion(response.latest.versionCode)
                    }
                }
                dismiss()
            },
            onGoUpdateClick = { screenHeight ->
                val response = mResponse
                if (response == null) {
                    goDialogRequested = false
                    mBinding.mainUpdateGo.isEnabled = true
                    return@initUpdateDialog
                }
                if (UpdateGoDialog.show(parentFragmentManager, response, screenHeight)) {
                    dismiss()
                } else {
                    // 节点弹窗未提交成功时保留当前弹窗，强制更新可继续重试。
                    goDialogRequested = false
                    mBinding.mainUpdateGo.isEnabled = true
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            mResponse = toTypeEntity(it.getString("Response"))
        }
    }

    private fun initUpdateDialog(
        response: UpdateInfo,
        onDismissClick: () -> Unit,
        onGoUpdateClick: (height: Int) -> Unit,
    ) {
        mBinding.apply {
            val update = response.latest
            val dialogHeight = app.resources.displayMetrics.heightPixels / 3
            mainUpdateTime.isVisible = true
            mainUpdateGo.isVisible = true
            (mainUpdateScrollview.layoutParams as ConstraintLayout.LayoutParams).matchConstraintMaxHeight = dialogHeight
            mainUpdateTitle.text = update.title
            mainUpdateText.text = update.content
            mainUpdateTime.text = app.getString(R.string.main_update_time, update.time)
            if (!response.force) {
                mainUpdateCancel.isVisible = true
                mainUpdateCancel.setClickListener { onDismissClick() }
                close.isVisible = true
                close.setClickListener { onDismissClick() }
            } else {
                // 强制更新没有"暂不更新"：两个关闭入口一起藏掉，
                // 否则 close 可见但没人绑监听，点了没反应，看起来像界面坏了。
                mainUpdateCancel.isInvisible = true
                close.isInvisible = true
            }
            mainUpdateGo.setClickListener {
                if (!goDialogRequested) {
                    // 立即占位并禁用按钮，避免异步 dismiss/show 完成前重复进入节点选择。
                    goDialogRequested = true
                    mainUpdateGo.isEnabled = false
                    onGoUpdateClick(dialogHeight)
                }
            }
        }
    }
}

class UpdateGoDialog : BaseDialogFragment<MainUpdateUrlLayoutBinding>() {
    companion object {
        fun show(
            fragmentManager: FragmentManager,
            mResponse: UpdateInfo,
            screenHeight: Int,
        ): Boolean {
            if (fragmentManager.isDestroyed || fragmentManager.isStateSaved) return false
            if (fragmentManager.findFragmentByTag("UpdateGoDialog") != null) {
                PendingDialogGuard.release(fragmentManager, "UpdateGoDialog")
                return false
            }
            if (!PendingDialogGuard.tryAcquireUpdateGo(fragmentManager)) return false
            try {
                UpdateGoDialog()
                    .also {
                        it.arguments =
                            Bundle().apply {
                                putString("Response", toJson(mResponse))
                                putInt("ScreenHeight", screenHeight)
                            }
                    }.show(fragmentManager, "UpdateGoDialog")
                return true
            } catch (_: IllegalStateException) {
                // 提交失败时释放占位并返回 false，让上层保留原弹窗并允许重试。
                PendingDialogGuard.release(fragmentManager, "UpdateGoDialog")
                return false
            } catch (error: RuntimeException) {
                PendingDialogGuard.release(fragmentManager, "UpdateGoDialog")
                throw error
            }
        }
    }

    private var mResponse: UpdateInfo? = null
    private var mScreenHeight: Int? = null
    private var pendingNode = -1
    private var requestedNotification = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { continueUpdate(UpdateAction.NOTIFICATIONS) }
    private val notificationSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { continueUpdate(UpdateAction.NOTIFICATIONS) }
    private val installSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { continueUpdate(UpdateAction.INSTALL_PERMISSION) }

    override fun isApplyDefaultStyle(): Boolean = false

    override fun getViewBinding(layoutInflater: LayoutInflater) = MainUpdateUrlLayoutBinding.inflate(layoutInflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.apply {
            mResponse = toTypeEntity<UpdateInfo>(getString("Response"))
            mScreenHeight = getInt("ScreenHeight")
        }
        pendingNode = savedInstanceState?.getInt("pendingNode", -1) ?: -1
        requestedNotification = savedInstanceState?.getBoolean("requestedNotification") ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // 只保留原更新列表的下标，系统设置页无需接收下载地址。
        outState.putInt("pendingNode", pendingNode)
        outState.putBoolean("requestedNotification", requestedNotification)
    }

    override fun onStart() {
        super.onStart()
        PendingDialogGuard.release(parentFragmentManager, "UpdateGoDialog")
        dialog?.setCancelable(false)
    }

    override fun onDestroy() {
        PendingDialogGuard.release(parentFragmentManager, "UpdateGoDialog")
        super.onDestroy()
    }

    override fun MaterialAlertDialogBuilder.initDialog() {
        initUpdateGoDialog(
            response = mResponse ?: return,
            dialogHeight = mScreenHeight ?: return,
            onDismiss = { if (!(mResponse ?: return@initUpdateGoDialog).force) dismiss() },
            onClick = { position ->
                if (pendingNode >= 0) return@initUpdateGoDialog
                val node = mResponse?.latest?.urls?.getOrNull(position)
                if (node == null) {
                    stopUpdate(R.string.main_update_cannot_start)
                } else {
                    val link = node.url.orEmpty()
                    when (resolveUpdateLaunch(node.online, MangaXPreferencesConfig.mInAppUpdate == true, link)) {
                        UpdateLaunch.IN_APP -> {
                            // 只有应用内流程记录真实节点下标，权限回调据此继续。
                            pendingNode = position
                            continueUpdate()
                        }
                        UpdateLaunch.EXTERNAL -> openExternal(link)
                        UpdateLaunch.INVALID -> stopUpdate(R.string.main_update_cannot_start)
                    }
                }
            },
        )
    }

    private fun initUpdateGoDialog(
        response: UpdateInfo,
        dialogHeight: Int,
        onClick: (Int) -> Unit,
        onDismiss: () -> Unit,
    ) {
        mBinding.apply {
            close.isInvisible = response.force
            (updateList.layoutParams as ConstraintLayout.LayoutParams).height = dialogHeight
            updateList.post { updateList.adapter = MainAppUpdateRv(response.latest.urls.toMutableList(), onClick) }
            if (!response.force) {
                close.setClickListener { onDismiss() }
            }
        }
    }

    private fun stopUpdate(message: Int) {
        pendingNode = -1
        toast(getString(message))
    }

    private fun openExternal(link: String) {
        try {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse(link)
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            requireContext().startActivity(intent)
        } catch (_: RuntimeException) {
            // 没有可用浏览器或启动失败时保留列表并提示，用户可以重新选择。
            stopUpdate(R.string.main_update_cannot_start)
        }
    }

    @Suppress("DEPRECATION")
    private fun canInstall(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.packageManager.canRequestPackageInstalls()
        } else {
            Settings.Global.getInt(app.contentResolver, Settings.Global.INSTALL_NON_MARKET_APPS, 0) == 1
        }

    private fun continueUpdate(returnedFrom: UpdateAction? = null) {
        val latest = mResponse?.latest ?: return
        val inAppUpdate = MangaXPreferencesConfig.mInAppUpdate == true
        val node = latest.urls.getOrNull(pendingNode)
        // 权限回调期间开关关闭、节点下线或地址失效都必须中止并清理挂起状态，不能转外部。
        if (node == null || resolveUpdateLaunch(node.online, inAppUpdate, node.url) != UpdateLaunch.IN_APP) {
            return stopUpdate(R.string.main_update_cannot_start)
        }
        val link = node.url.orEmpty()
        try {
            val notifications = NotificationManagerCompat.from(app).areNotificationsEnabled()
            when (nextUpdateAction(notifications, canInstall(), returnedFrom, inAppUpdate)) {
                UpdateAction.NOTIFICATIONS -> requestNotifications()
                UpdateAction.INSTALL_PERMISSION -> {
                    val settings =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                        } else {
                            Intent(Settings.ACTION_SECURITY_SETTINGS)
                        }
                    installSettings.launch(settings)
                }
                UpdateAction.NOTIFICATIONS_DENIED -> stopUpdate(R.string.main_update_error_cancel_permission_update)
                UpdateAction.INSTALL_DENIED -> stopUpdate(R.string.main_update_error_cancel_permission_install)
                UpdateAction.IN_APP_DISABLED -> stopUpdate(R.string.main_update_cannot_start)
                UpdateAction.DOWNLOAD -> {
                    pendingNode = -1
                    val intent =
                        Intent(app, UpdateForegroundService::class.java)
                            .putExtra(UpdateForegroundService.LINK, link)
                            .putExtra(UpdateForegroundService.VERSION, latest.versionCode.toLong())
                    ContextCompat.startForegroundService(app, intent)
                }
            }
        } catch (_: RuntimeException) {
            // 某些系统没有对应的设置页，保留节点列表，让用户可以重新选择。
            stopUpdate(R.string.main_update_cannot_start)
        }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requestedNotification) {
            requestedNotification = true
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val settings =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
            }
        notificationSettings.launch(settings)
    }
}
