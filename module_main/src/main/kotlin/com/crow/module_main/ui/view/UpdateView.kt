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
import com.crow.module_main.model.config.nextUpdateAction
import com.crow.module_main.ui.adapter.MainAppUpdateRv
import com.crow.module_main.ui.view.UpdateForegroundService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class UpdateDialog : BaseDialogFragment<MainUpdateLayoutBinding>() {
    companion object {
        fun show(
            fragmentManager: FragmentManager,
            mResponse: UpdateInfo,
        ) {
            if (isLatestVersion(latest = mResponse.latest.versionCode.toLong())) {
                toast(app.getString(R.string.main_update_tips))
            } else {
                if (fragmentManager.findFragmentByTag("UpdateDialog") == null &&
                    fragmentManager.findFragmentByTag("UpdateGoDialog") == null
                ) {
                    UpdateDialog()
                        .also {
                            it.arguments = Bundle().apply { putString("Response", toJson(mResponse)) }
                        }.show(fragmentManager, "UpdateDialog")
                }
            }
        }
    }

    private var mResponse: UpdateInfo? = null

    override fun isApplyDefaultStyle(): Boolean = false

    override fun getViewBinding(layoutInflater: LayoutInflater) = MainUpdateLayoutBinding.inflate(layoutInflater)

    override fun onStart() {
        super.onStart()
        dialog?.setCancelable(false)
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
                val response = mResponse ?: return@initUpdateDialog
                dismiss()
                UpdateGoDialog()
                    .also {
                        it.arguments =
                            Bundle().apply {
                                putString("Response", toJson(response))
                                putInt("ScreenHeight", screenHeight)
                            }
                    }.show(parentFragmentManager, "UpdateGoDialog")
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
            mainUpdateGo.setClickListener { onGoUpdateClick(dialogHeight) }
        }
    }
}

class UpdateGoDialog : BaseDialogFragment<MainUpdateUrlLayoutBinding>() {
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
        dialog?.setCancelable(false)
    }

    override fun MaterialAlertDialogBuilder.initDialog() {
        initUpdateGoDialog(
            response = mResponse ?: return,
            dialogHeight = mScreenHeight ?: return,
            onDismiss = { if (!(mResponse ?: return@initUpdateGoDialog).force) dismiss() },
            onClick = { link ->
                if (pendingNode >= 0) return@initUpdateGoDialog
                pendingNode = mResponse?.latest?.urls?.indexOfFirst { it.online && it.url == link } ?: -1
                if (pendingNode < 0 || link.isBlank()) {
                    stopUpdate(R.string.main_update_cannot_start)
                } else {
                    continueUpdate()
                }
            },
        )
    }

    private fun initUpdateGoDialog(
        response: UpdateInfo,
        dialogHeight: Int,
        onClick: (String) -> Unit,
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

    @Suppress("DEPRECATION")
    private fun canInstall(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.packageManager.canRequestPackageInstalls()
        } else {
            Settings.Global.getInt(app.contentResolver, Settings.Global.INSTALL_NON_MARKET_APPS, 0) == 1
        }

    private fun continueUpdate(returnedFrom: UpdateAction? = null) {
        val latest = mResponse?.latest ?: return
        val node = latest.urls.getOrNull(pendingNode)?.takeIf { it.online } ?: return
        val link = node.url.takeIf { it.isNotBlank() } ?: return stopUpdate(R.string.main_update_cannot_start)
        try {
            val notifications = NotificationManagerCompat.from(app).areNotificationsEnabled()
            when (nextUpdateAction(notifications, canInstall(), returnedFrom)) {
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
