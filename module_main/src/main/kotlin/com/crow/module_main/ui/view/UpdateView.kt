package com.crow.module_main.ui.view

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkInfo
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
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.ui.adapter.MainAppUpdateRv
import com.crow.module_main.update.UpdateDownloader
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class UpdateDialog() : BaseDialogFragment<MainUpdateLayoutBinding>() {

    companion object {
        fun show(fragmentManager: FragmentManager, mResponse: UpdateInfo) {
            if (isLatestVersion(latest = mResponse.latest.versionCode.toLong())) {
                toast(app.getString(R.string.main_update_tips))
            } else {
                if (fragmentManager.findFragmentByTag("UpdateDialog") == null && fragmentManager.findFragmentByTag("UpdateGoDialog") == null)
                    UpdateDialog().also{ it.arguments = bundleOf("Response" to toJson(mResponse)) }.show(fragmentManager, "UpdateDialog")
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
        initUpdateDialog(mResponse ?: return,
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
            onGoUpdateClick = {
                dismiss()
                UpdateGoDialog().also { it.arguments = bundleOf("Response" to toJson(mResponse ?: return@initUpdateDialog)) }.show(parentFragmentManager, "UpdateGoDialog")
            }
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
        onGoUpdateClick: () -> Unit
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
            mainUpdateGo.setClickListener { onGoUpdateClick() }
        }
    }
}

/**
 * 选择下载渠道，并在弹窗里显示真实下载进度。
 *
 * 原来这里串了三道权限闸门：通知权限、`canRequestPackageInstalls()`、
 * 以及 Android 8 之前的 `INSTALL_NON_MARKET_APPS`，任何一道不通过就 toast
 * 一句"需要权限"然后什么都不做。三道闸门都不必要：
 *
 * - 能否安装由系统安装器判定，本应用只需要在清单里声明 `REQUEST_INSTALL_PACKAGES`
 *   让安装器知道"这个 UID 会请求安装"，不需要自己预检，也无法替用户预检；
 * - 通知权限只决定进度通知是否可见，与下载无关，被拒时下载照样完成。
 *
 * 所以现在点渠道就直接下载，下完直接拉起安装器；被系统拦下时由安装器自己
 * 给出原因与设置入口，比应用内 toast 更准确。
 */
class UpdateGoDialog : BaseDialogFragment<MainUpdateUrlLayoutBinding>() {

    private var mResponse: UpdateInfo? = null
    private var mVersionCode: Int = 0

    /** 已经拉起过安装器，避免进度重放时叠出多个安装界面。 */
    private var mInstallLaunched = false

    /** 用户这次是否真的点过渠道。没点过就不要在看到历史任务时替用户拉起安装器。 */
    private var mUpdateStarted = false

    private var mLauncherNotification: ActivityResultLauncher<String>? = null

    override fun isApplyDefaultStyle(): Boolean = false
    override fun getViewBinding(layoutInflater: LayoutInflater) = MainUpdateUrlLayoutBinding.inflate(layoutInflater)
    override fun onStart() {
        super.onStart()
        dialog?.setCancelable(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.apply {
            mResponse = toTypeEntity<UpdateInfo>(getString("Response"))
            mVersionCode = mResponse?.latest?.versionCode ?: 0
        }
        // 只在 Android 13+ 询问一次通知权限，回调刻意为空：结果只决定进度通知能不能显示，
        // 不参与下载与安装的任何判断。旧实现把拒绝当成"不能更新"并直接终止下载，
        // 那正是用户被迫去找权限开关的原因。
        mLauncherNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mLauncherNotification?.unregister()
        mLauncherNotification = null
    }

    override fun MaterialAlertDialogBuilder.initDialog() {
        initUpdateGoDialog(
            response = mResponse ?: return,
            onDismiss = { if (!(mResponse ?: return@initUpdateGoDialog).force) dismiss() },
            onClick = { link -> startUpdate(link) }
        )
        observeWork()
    }

    private fun initUpdateGoDialog(
        response: UpdateInfo,
        onClick: (String) -> Unit,
        onDismiss: () -> Unit
    ) {
        mBinding.apply {
            close.isInvisible = response.force
            (updateList.layoutParams as ConstraintLayout.LayoutParams).height = app.resources.displayMetrics.heightPixels / 3
            updateList.post { updateList.adapter = MainAppUpdateRv(response.latest.urls.toMutableList(), onClick) }
            if (!response.force) {
                close.setClickListener { onDismiss() }
            }
        }
    }

    /**
     * 订阅唯一任务的进度。
     *
     * 这个弹窗只用 `onCreateDialog` 提供视图，`DialogFragment` 不会走 `onCreateView`，
     * 因此 `viewLifecycleOwner` 始终是未初始化状态，这里只能用 Fragment 自身的
     * lifecycleScope；视图是否存在由 [mBindingOrNull] 兜住。
     *
     * `getWorkInfosForUniqueWorkFlow` 先补发当前状态，所以弹窗重建、进程被杀后重开
     * 依旧能接上正在跑的任务。REPLACE 策略会留下旧的 CANCELLED 记录，按 generation
     * 取最新一条，避免把已被替换的任务当成当前进度。
     */
    private fun observeWork() {
        if (mVersionCode <= 0) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                UpdateDownloader.workInfos(mContext).collectLatest { infos ->
                    val info = infos.maxByOrNull { it.generation } ?: return@collectLatest
                    render(info)
                }
            }
        }
    }

    private fun render(info: WorkInfo) {
        // 进度回调可能晚于 onDestroyView 到达（例如用户已关弹窗），此时没有视图可画。
        val binding = mBindingOrNull ?: return
        binding.apply {
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                    updateProgress.isVisible = false
                    updateStatus.isVisible = true
                    updateStatus.text = getString(R.string.main_update_waiting)
                }

                WorkInfo.State.RUNNING -> {
                    val total = info.progress.getLong(UpdateDownloader.KEY_TOTAL, -1L)
                    val bytes = info.progress.getLong(UpdateDownloader.KEY_BYTES, 0L)
                    val progress = info.progress.getInt(UpdateDownloader.KEY_PROGRESS, 0)
                    updateProgress.isVisible = true
                    updateStatus.isVisible = true
                    if (total > 0L) {
                        updateProgress.setIndeterminate(false)
                        updateProgress.setProgressCompat(progress, true)
                        updateStatus.text = getString(R.string.main_update_progress, progress, bytes.toMb(), total.toMb())
                    } else {
                        // 服务器没给 Content-Length（分块传输）时只能显示不确定进度。
                        updateProgress.setIndeterminate(true)
                        updateStatus.text = getString(R.string.main_update_progress_unknown, bytes.toMb())
                    }
                }

                WorkInfo.State.SUCCEEDED -> {
                    updateProgress.isVisible = false
                    updateStatus.isVisible = true
                    updateStatus.text = getString(R.string.main_update_downloaded)
                    // 只有本次点过渠道才自动进安装器；否则只提示已下好，
                    // 再点任一渠道即可安装（startUpdate 会先查本地包）。
                    if (mUpdateStarted) installOnce()
                }

                WorkInfo.State.FAILED -> {
                    updateProgress.isVisible = false
                    updateStatus.isVisible = true
                    updateStatus.text = getString(
                        R.string.main_update_failed_reason,
                        info.outputData.getString(UpdateDownloader.KEY_ERROR) ?: getString(R.string.main_update_unknown_error)
                    )
                }

                WorkInfo.State.CANCELLED -> {
                    updateProgress.isVisible = false
                    updateStatus.isVisible = true
                    updateStatus.text = null
                    mInstallLaunched = false
                    mUpdateStarted = false
                }
            }
        }
    }

    private fun startUpdate(link: String) {
        if (link.isBlank()) return
        val context = mContext
        // 上次已经下完（成功过、或被系统杀掉进程前完成）就直接进安装器，不再白跑一次网络。
        // 拉起失败继续走下载：本地包可能已损坏，重新下一遍比停在提示上更有用。
        mUpdateStarted = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) {
            mLauncherNotification?.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (UpdateDownloader.installReady(context, mVersionCode)) {
            mInstallLaunched = true
            return
        }
        mInstallLaunched = false
        UpdateDownloader.enqueue(context, link, mVersionCode)
    }

    /**
     * 下载完成即拉起安装器；界面已关闭时由通知负责点击安装。
     *
     * 拉起失败不再重置标志：状态流在 SUCCEEDED 上会反复补发，重置就等于反复弹 toast。
     */
    private fun installOnce() {
        if (mInstallLaunched) return
        mInstallLaunched = true
        if (UpdateDownloader.installReady(mContext, mVersionCode)) return
        toast(getString(R.string.main_update_install_failed))
    }

    private fun Long.toMb(): String = "%.1fMB".format(this / 1048576.0)
}
