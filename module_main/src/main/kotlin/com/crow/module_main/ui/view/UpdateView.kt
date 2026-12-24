import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import com.crow.base.application.app
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.base.tools.extensions.getInstallIntent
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
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.ui.adapter.MainAppUpdateRv
import com.crow.module_main.ui.view.UpdateForegroundService
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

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
                            it.arguments =
                                bundleOf(
                                    "Response" to toJson(mResponse),
                                )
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
                dismiss()
                UpdateGoDialog()
                    .also {
                        it.arguments =
                            bundleOf("Response" to toJson(mResponse ?: return@initUpdateDialog), "ScreenHeight" to screenHeight)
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
    private var mLauncherPermission: ActivityResultLauncher<Array<String>>? = null
    private var mLauncherActivity: ActivityResultLauncher<Intent>? = null
    private var mLink: String? = null
    private var mResponse: UpdateInfo? = null
    private var mScreenHeight: Int? = null
    private val mPowerManager = app.getSystemService(Context.POWER_SERVICE) as PowerManager

    override fun isApplyDefaultStyle(): Boolean = false

    override fun getViewBinding(layoutInflater: LayoutInflater) = MainUpdateUrlLayoutBinding.inflate(layoutInflater)

    override fun onDestroyView() {
        super.onDestroyView()
        mLauncherPermission?.unregister()
        mLauncherPermission = null
        mLauncherActivity?.unregister()
        mLauncherActivity = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.apply {
            mResponse = toTypeEntity<UpdateInfo>(getString("Response"))
            mScreenHeight = getInt("ScreenHeight")
        }
        mLauncherPermission =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
                val isAllowNotification = NotificationManagerCompat.from(mContext).areNotificationsEnabled()
                if (!isAllowNotification) {
                    toast(getString(R.string.main_update_error_cancel_permission_update))
                    return@registerForActivityResult
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (!app.packageManager.canRequestPackageInstalls()) {
                        startInstallApkActivity()
                        return@registerForActivityResult
                    }
                } else {
                    val isAllowInstallApp =
                        Settings.Secure.getInt(mContext.contentResolver, Settings.Global.INSTALL_NON_MARKET_APPS) ==
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    if (!isAllowInstallApp) {
                        startInstallApkActivity()
                        return@registerForActivityResult
                    }
                }
                downloadApk()
            }
        mLauncherActivity =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (it.resultCode == Activity.RESULT_CANCELED) {
                    if (!NotificationManagerCompat.from(mContext).areNotificationsEnabled()) {
                        toast(getString(R.string.main_update_error_cancel_permission_update))
                        return@registerForActivityResult
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        if (!app.packageManager.canRequestPackageInstalls()) {
                            toast(getString(R.string.main_update_error_cancel_permission_install))
                        }
                    } else {
                        val isAllowInstallApp =
                            Settings.Secure.getInt(mContext.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS) ==
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        if (!isAllowInstallApp) {
                            toast(getString(R.string.main_update_error_cancel_permission_install))
                        }
                    }
                }
            }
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
                mLink = link
                val isAllowNotification = NotificationManagerCompat.from(mContext).areNotificationsEnabled()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val isAllowInstallApp = mContext.packageManager.canRequestPackageInstalls()
                    if (!isAllowNotification || !isAllowInstallApp) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (!isAllowNotification) {
                                if (!ActivityCompat.shouldShowRequestPermissionRationale(
                                        requireActivity(),
                                        android.Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                ) {
                                    startNotificationActivity(link)
                                    return@initUpdateGoDialog
                                }
                            }
                            mLauncherPermission?.launch(
                                arrayOf(
                                    android.Manifest.permission.REQUEST_INSTALL_PACKAGES,
                                    android.Manifest.permission.POST_NOTIFICATIONS,
                                ),
                            )
                        } else {
                            mLauncherPermission?.launch(arrayOf(android.Manifest.permission.REQUEST_INSTALL_PACKAGES))
                        }
                    } else {
                        downloadApk()
                    }
                } else {
                    var isExit = false
                    if (!isAllowNotification) {
                        isExit = true
                        startNotificationActivity(link)
                    }
                    val isAllowInstallApp =
                        mContext.packageManager.getComponentEnabledSetting(
                            ComponentName("com.android.settings", "com.android.settings.security.SecuritySettings"),
                        ) ==
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    if (!isAllowInstallApp) {
                        isExit = true
                        startInstallApkActivity()
                    }
                    if (isExit) return@initUpdateGoDialog
                    downloadApk()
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

    private fun startNotificationActivity(link: String) {
        val intent = Intent()
        val currentSdkInt = Build.VERSION.SDK_INT
        if (currentSdkInt >= 26) {
            intent.setAction("android.settings.APP_NOTIFICATION_SETTINGS")
            intent.putExtra("android.provider.extra.APP_PACKAGE", app.packageName)
        } else if (currentSdkInt >= 21) {
            intent.setAction("android.settings.APP_NOTIFICATION_SETTINGS")
            intent.putExtra("app_package", app.packageName)
            intent.putExtra("app_uid", app.applicationInfo.uid)
        } else {
            intent.setAction("android.settings.APPLICATION_DETAILS_SETTINGS")
            intent.setData(Uri.fromParts("package", app.packageName, null))
        }
        intent.putExtra("link", link)
        mLauncherActivity?.launch(intent)
    }

    private fun startInstallApkActivity() {
        val intent = Intent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { // Android 8.0及以上
            intent.data = Uri.parse("package:${app.packageName}")
            intent.setAction(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        } else if (Build.VERSION.SDK_INT >= 21) { // Android 5.0至Android 7.1
            intent.setAction(Settings.ACTION_SECURITY_SETTINGS)
        } else { // 其他版本
            intent.setAction(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            intent.setData(Uri.fromParts("package", app.packageName, null))
        }
        val downloadLink: String? = null
        intent.putExtra("link", downloadLink)
        mLauncherActivity?.launch(intent)
    }

    private fun downloadApk() {
        if (mLink.isNullOrEmpty()) return
        val apkDir = "${app.externalCacheDir}/apks"
        val apkFile = File(apkDir, UpdateForegroundService.UPDATE_APK_NAME)
        val apkFileInfo = File(apkDir, "info.txt")
        var apkFileLength = 0L
        var apkFileTotalLength = 0L
        val currentVersionCode = getCurrentVersionCode()
        var apkFileVersionCode = 0L
        if (apkFile.exists()) {
            apkFileLength = apkFile.length()
        }
        if (apkFileInfo.exists()) {
            apkFileInfo.bufferedReader().use {
                val line = it.readLine().split("_")
                apkFileTotalLength = line.first().toLong()
                if (line.size == 2) {
                    apkFileVersionCode = line.last().toLong()
                }
            }
        }
        if (apkFileVersionCode in 1..<currentVersionCode || apkFileTotalLength <= 0) {
            apkFile.delete()
        } else if (apkFileTotalLength != 0L) {
            if (apkFileLength == apkFileTotalLength) {
                app.startActivity(app.getInstallIntent(apkFile))
                return
            } else if (apkFileLength > apkFileTotalLength) {
                apkFile.delete()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.startForegroundService(Intent(app, UpdateForegroundService::class.java).also { it.putExtra("link", mLink) })
        } else {
            app.startService(Intent(app, UpdateForegroundService::class.java).also { it.putExtra("link", mLink) })
        }
    }
}
