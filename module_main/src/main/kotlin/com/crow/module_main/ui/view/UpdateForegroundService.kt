package com.crow.module_main.ui.view

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import com.crow.module_main.model.config.isValidUpdateUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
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

class UpdateForegroundService : LifecycleService() {
    companion object {
        internal const val LINK = "link"
        internal const val VERSION = "targetVersion"
        private const val PROGRESS = 1
        private const val RESULT = 205

        // 旧请求取消后仍可能正在关闭文件，下一次更新必须等它释放写入权。
        private val writer = Mutex()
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
        bytes: Long,
        total: Long,
        sampler: UpdateTransferSampler,
    ) {
        // 总长未知时使用不定进度，避免显示虚假百分比。
        val knownTotal = total > 0L
        val percent = if (knownTotal) (100.0 * bytes / total).toInt().coerceIn(0, 100) else 0
        val title =
            if (knownTotal) {
                getString(R.string.main_update_progress, bytes / BYTES_PER_MB, total / BYTES_PER_MB)
            } else {
                getString(R.string.main_update_loading)
            }
        val content = transferText(sampler)
        val builder =
            notification(title)
                .setOngoing(true)
                .setProgress(if (knownTotal) 100 else 0, percent, !knownTotal)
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
        if (MangaXPreferencesConfig.mInAppUpdate != true) {
            // 开关关闭时拒绝新的下载和通知重试，且不改动已在运行的传输。
            if (transfer == null && job == null) {
                startForeground(PROGRESS, notification(getString(R.string.main_update_loading)).setOngoing(true).build())
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }
        transfer?.cancel()
        job?.cancel()
        transfer = null
        notifications.cancel(RESULT)
        startForeground(PROGRESS, notification(getString(R.string.main_update_loading)).setOngoing(true).build())
        val link = intent?.getStringExtra(LINK)
        val version = intent?.getLongExtra(VERSION, 0L) ?: 0L
        if (link.isNullOrBlank() || !isValidUpdateUrl(link) || version <= getCurrentVersionCode()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val task = UpdateDownload(File(cacheDir, "apks"), get<OkHttpClient>(), ::matchesUpdate)
        transfer = task
        job =
            lifecycleScope.launch {
                try {
                    val apk =
                        withContext(Dispatchers.IO) {
                            writer.withLock {
                                val sampler = UpdateTransferSampler()
                                task.download(link, version) { bytes, total ->
                                    // 每个分片只做基础运算，仅在节流允许时创建通知文本。
                                    if (sampler.sample(bytes, total, SystemClock.elapsedRealtime())) {
                                        notifyProgress(bytes, total, sampler)
                                    }
                                }
                            }
                        }
                    val install = getInstallIntent(apk)
                    val pending =
                        PendingIntent.getActivity(
                            this@UpdateForegroundService,
                            0,
                            install,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                    notifications.notify(
                        RESULT,
                        notification(getString(R.string.main_update_complete, apk.length() / 1048576.0))
                            .setContentText(getString(R.string.main_update_install))
                            .setContentIntent(pending)
                            .setAutoCancel(true)
                            .build(),
                    )
                    runCatching { startActivity(install) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (transfer === task && MangaXPreferencesConfig.mInAppUpdate == true) {
                        val retryFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        val retryIntent = requireNotNull(intent)
                        val retry =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                PendingIntent.getForegroundService(this@UpdateForegroundService, 0, retryIntent, retryFlags)
                            } else {
                                PendingIntent.getService(this@UpdateForegroundService, 0, retryIntent, retryFlags)
                            }
                        notifications.notify(
                            RESULT,
                            notification(getString(R.string.main_update_retry)).setAutoCancel(true).setContentIntent(retry).build(),
                        )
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

    @Suppress("DEPRECATION")
    private fun matchesUpdate(
        file: File,
        version: Long,
    ): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        val info = packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES) ?: return false
        if (info.packageName != packageName || PackageInfoCompat.getLongVersionCode(info) != version) return false
        val installed = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        return !installed.isNullOrEmpty() && installed.toSet() == info.signatures?.toSet()
    }

    override fun onDestroy() {
        transfer?.cancel()
        job?.cancel()
        super.onDestroy()
    }
}
