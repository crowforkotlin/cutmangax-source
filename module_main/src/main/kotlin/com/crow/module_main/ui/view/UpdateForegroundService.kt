package com.crow.module_main.ui.view

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.base.tools.extensions.getInstallIntent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_main.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import org.koin.android.ext.android.get
import java.io.File

private const val BYTES_PER_KB = 1024.0
private const val BYTES_PER_MB = 1048576.0
private const val MIN_DISPLAY_SPEED_BPS = 0.1

// 低速改用 B/s 并限制最小可显示值，避免一位小数显示 0.0 KB/s。
internal fun speedDisplay(speedBytesPerSecond: Double): Pair<Int, Double> {
    val speed = speedBytesPerSecond.coerceAtLeast(MIN_DISPLAY_SPEED_BPS)
    return when {
        speed >= BYTES_PER_MB -> R.string.main_update_speed_mb to speed / BYTES_PER_MB
        speed >= BYTES_PER_KB -> R.string.main_update_speed_kb to speed / BYTES_PER_KB
        else -> R.string.main_update_speed_b to speed
    }
}

// 下载与启动清理共用同一套包名、版本和签名校验，避免两处判定不一致。
@Suppress("DEPRECATION")
internal fun Context.matchesUpdate(
    file: File,
    version: Long,
): Boolean {
    if (!file.isFile || file.length() == 0L) return false
    val info = packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES) ?: return false
    if (info.packageName != packageName || PackageInfoCompat.getLongVersionCode(info) != version) return false
    val installed = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
    return !installed.isNullOrEmpty() && installed.toSet() == info.signatures?.toSet()
}

// 启动时在 IO 初始化步骤里尝试清理已安装版本的缓存包；写入方占用时直接跳过。
fun Context.cleanupInstalledUpdateCache() {
    try {
        val cache = cacheDir ?: return
        val directory = File(cache, UPDATE_CACHE_DIRECTORY)
        // 没有待清理目标时先快速返回，避免查询版本号和加载服务类。
        if (!UpdateCacheCleanup.hasTargets(directory)) return
        UpdateCacheCleanup.cleanup(
            directory = directory,
            installedVersion = getCurrentVersionCode(),
            verify = { file, version -> matchesUpdate(file, version) },
            writer = UpdateForegroundService.writer,
        )
    } catch (_: Exception) {
        // 读取版本或目录失败时保持静默，不干扰启动其他步骤。
    }
}

class UpdateForegroundService : LifecycleService() {
    companion object {
        internal const val LINK = "link"
        internal const val VERSION = "targetVersion"
        internal const val SHA256 = "targetSha256"

        private val current = MutableStateFlow<UpdateStatus?>(null)
        internal val status = current.asStateFlow()

        private const val PROGRESS = 1
        private const val RESULT = 205

        // 旧请求取消后仍可能正在关闭文件，下一次更新必须等它释放写入权。
        internal val writer = Mutex()
    }

    private val notifications by lazy { getSystemService(NotificationManager::class.java)!! }
    private var transfer: UpdateDownload? = null
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(packageName, getString(R.string.main_update_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun notification(title: String) =
        NotificationCompat
            .Builder(this, packageName)
            .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
            .setOnlyAlertOnce(true)
            .setContentTitle(title)

    private fun notifyProgress(
        state: UpdateStatus,
        content: String?,
    ) {
        val knownTotal = state.total > 0L
        val title =
            if (knownTotal) {
                getString(R.string.main_update_progress, state.bytes / BYTES_PER_MB, state.total / BYTES_PER_MB)
            } else {
                getString(R.string.main_update_bytes, state.bytes / BYTES_PER_MB)
            }
        val builder =
            notification(title)
                .setOngoing(true)
                .setProgress(if (knownTotal) 100 else 0, state.percent ?: 0, !knownTotal)
        if (content != null) {
            builder.setContentText(content)
        }
        notifications.notify(PROGRESS, builder.build())
    }

    private fun transferText(sampler: UpdateTransferSampler): String? {
        if (!sampler.hasSpeed) return null
        val (speedRes, speedValue) = speedDisplay(sampler.speedBytesPerSecond)
        val speed = getString(speedRes, speedValue)
        val remaining = sampler.remainingSeconds
        if (remaining < 0L) return speed
        val eta =
            when {
                remaining < 60L -> getString(R.string.main_update_eta_seconds, remaining)
                remaining < 3600L ->
                    getString(R.string.main_update_eta_minutes, remaining / 60L, remaining % 60L)
                else ->
                    getString(
                        R.string.main_update_eta_hours,
                        remaining / 3600L,
                        (remaining % 3600L) / 60L,
                    )
            }
        return getString(R.string.main_update_transfer, speed, eta)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        val target =
            UpdateTarget(
                url = intent?.getStringExtra(LINK).orEmpty(),
                version = intent?.getLongExtra(VERSION, 0L) ?: 0L,
                sha256 = intent?.getStringExtra(SHA256),
            )
        // 旧通知和重复点击不能打断正在进行的传输。
        val valid = target.canStart(getCurrentVersionCode(), MangaXPreferencesConfig.mInAppUpdate)
        if (transfer != null && (!valid || current.value?.target == target)) return START_NOT_STICKY
        try {
            startForeground(PROGRESS, notification(getString(R.string.main_update_loading)).setOngoing(true).build())
        } catch (_: RuntimeException) {
            if (transfer == null) {
                if (valid) current.value = UpdateStatus(target, UpdateStage.FAILED)
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }
        if (!valid || intent == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val task =
            UpdateDownload(File(cacheDir, UPDATE_CACHE_DIRECTORY), get<Call.Factory>()) { file, version ->
                matchesUpdate(file, version)
            }
        val previous = transfer
        transfer = task
        previous?.cancel()
        job?.cancel()
        notifications.cancel(RESULT)
        current.value = UpdateStatus(target, UpdateStage.DOWNLOADING)
        job =
            lifecycleScope.launch {
                try {
                    val apk =
                        withContext(Dispatchers.IO) {
                            writer.withLock {
                                val sampler = UpdateTransferSampler()
                                task.download(target.url, target.version, target.sha256) { bytes, total ->
                                    if (sampler.sample(bytes, total, SystemClock.elapsedRealtime())) {
                                        val state = UpdateStatus(target, UpdateStage.DOWNLOADING, bytes, total)
                                        val speed = transferText(sampler)
                                        // 切换来源后，旧任务最后一次进度不能覆盖新任务。
                                        lifecycleScope.launch {
                                            if (transfer === task) {
                                                current.value = state
                                                runCatching { notifyProgress(state, speed) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    if (transfer !== task) return@launch
                    current.value = UpdateStatus(target, UpdateStage.READY)
                    if (MangaXPreferencesConfig.mInAppUpdate) offerInstall(apk)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (transfer === task) {
                        val stage = if (failure is InvalidUpdatePackage) UpdateStage.INVALID_PACKAGE else UpdateStage.FAILED
                        current.value = UpdateStatus(target, stage)
                        if (MangaXPreferencesConfig.mInAppUpdate) runCatching { offerRetry(intent, stage) }
                    }
                } finally {
                    if (transfer === task) {
                        transfer = null
                        ServiceCompat.stopForeground(this@UpdateForegroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        return START_NOT_STICKY
    }

    private fun offerInstall(apk: File) {
        val install = getInstallIntent(apk)
        val pending = PendingIntent.getActivity(this, 0, install, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // 用户可在下载期间关闭通知，仍应允许从前台确认安装。
        runCatching {
            notifications.notify(
                RESULT,
                notification(getString(R.string.main_update_complete, apk.length() / BYTES_PER_MB))
                    .setContentText(getString(R.string.main_update_install))
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build(),
            )
        }
        runCatching { startActivity(install) }
    }

    private fun offerRetry(
        intent: Intent,
        stage: UpdateStage,
    ) {
        val retryFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val retry =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(this, 0, intent, retryFlags)
            } else {
                PendingIntent.getService(this, 0, intent, retryFlags)
            }
        val title = if (stage == UpdateStage.INVALID_PACKAGE) R.string.main_update_invalid_apk else R.string.main_update_retry
        notifications.notify(
            RESULT,
            notification(getString(title)).setAutoCancel(true).setContentIntent(retry).build(),
        )
    }

    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        cancelTransfer()
        stopSelf()
    }

    private fun cancelTransfer() {
        val active = transfer ?: return
        transfer = null
        active.cancel()
        job?.cancel()
        // 保留已写入的分片，再次点击同一来源即可续传。
        current.value = current.value?.copy(stage = UpdateStage.FAILED)
    }

    override fun onDestroy() {
        cancelTransfer()
        super.onDestroy()
    }
}
