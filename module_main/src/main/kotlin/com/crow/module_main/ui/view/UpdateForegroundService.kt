package com.crow.module_main.ui.view

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.base.tools.extensions.getInstallIntent
import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.android.ext.android.get
import java.io.File
import java.io.IOException

class UpdateForegroundService : LifecycleService() {
    companion object {
        internal const val LINK = "link"
        internal const val VERSION = "targetVersion"
        private const val PROGRESS = 1
        private const val RESULT = 2

        // 服务销毁后旧请求仍可能在关闭文件，新请求必须等它释放写入权。
        private val writer = Mutex()
    }

    private val notifications by lazy { requireNotNull(getSystemService(NotificationManager::class.java)) }
    private var job: Job? = null

    @Volatile
    private var call: Call? = null

    private fun notification(title: String) =
        NotificationCompat
            .Builder(this, packageName)
            .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
            .setContentTitle(title)
            .setOnlyAlertOnce(true)

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(packageName, getString(R.string.main_update_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        job?.cancel()
        call?.cancel()
        notifications.cancel(RESULT)
        startForeground(PROGRESS, notification(getString(R.string.main_update_loading)).setProgress(0, 0, true).build())
        val link = intent?.getStringExtra(LINK).orEmpty()
        val version = intent?.getIntExtra(VERSION, 0) ?: 0
        job =
            lifecycleScope.launch {
                try {
                    val apk =
                        withContext(Dispatchers.IO) {
                            writer.withLock {
                                require(link.isNotBlank() && version > getCurrentVersionCode())
                                download(link, version)
                            }
                        }
                    val install = getInstallIntent(apk)
                    val action =
                        PendingIntent.getActivity(
                            this@UpdateForegroundService,
                            0,
                            install,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                    val done =
                        notification(getString(R.string.main_update_complete, apk.length() / 1048576.0))
                            .setContentText(getString(R.string.main_update_install))
                            .setAutoCancel(true)
                            .setContentIntent(action)
                    notifications.notify(RESULT, done.build())
                    // 系统不允许后台拉起安装器时，仍可点完成通知安装。
                    runCatching { startActivity(install) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    notifications.notify(RESULT, notification(getString(com.crow.base.R.string.base_msg_download_failed)).build())
                } finally {
                    if (stopSelfResult(startId)) stopForeground(true)
                }
            }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        call?.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun matches(
        file: File,
        version: Int,
    ): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        val info = packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES) ?: return false
        if (info.packageName != packageName || PackageInfoCompat.getLongVersionCode(info) != version.toLong()) return false
        val installed = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        return !installed.isNullOrEmpty() && installed.toSet() == info.signatures?.toSet()
    }

    private suspend fun download(
        link: String,
        version: Int,
    ): File {
        val dir = File(cacheDir, "apks")
        check(dir.isDirectory || dir.mkdirs())
        val target = File(dir, "cutmangax.apk")
        if (matches(target, version)) return target
        val transfer = ApkTransfer(dir, version, link)
        val context = currentCoroutineContext()
        var restarted = false
        // 限制单次更新请求数，避免异常站点每次只返回极少字节。
        repeat(64) {
            context.ensureActive()
            val offset = transfer.offset
            val request =
                Request
                    .Builder()
                    .url(link)
                    .header(MangaXStrings.PMXAPI, "3")
                    .header("Accept-Encoding", "identity")
                    .apply {
                        if (offset > 0) {
                            header("Range", "bytes=$offset-")
                            transfer.validator?.let { header("If-Range", it) }
                        }
                    }.build()
            val active = get<OkHttpClient>().newCall(request)
            call = active
            val candidate =
                try {
                    context.ensureActive()
                    active.execute().use { response ->
                        var last = -1
                        transfer.receive(
                            response.code,
                            response.body.contentLength(),
                            response.header("Content-Range"),
                            response.header("ETag"),
                            response.body.byteStream(),
                        ) { saved, total ->
                            context.ensureActive()
                            if (total > 0) {
                                val percent = (saved * 100.0 / total).toInt().coerceIn(0, 100)
                                if (last < 0 || percent >= last + 5) {
                                    last = percent
                                    val title = getString(R.string.main_update_progress, saved / 1048576.0, total / 1048576.0)
                                    notifications.notify(PROGRESS, notification(title).setProgress(100, percent, false).build())
                                }
                            }
                        }
                    }
                } catch (_: ApkTransfer.MoreRanges) {
                    return@repeat
                } catch (error: IOException) {
                    context.ensureActive()
                    // 仅失效的断点允许立即从头重试一次，普通断网保留进度。
                    if (!restarted && offset > 0 && transfer.offset == 0L) {
                        restarted = true
                        return@repeat
                    }
                    throw error
                } finally {
                    call = null
                }
            context.ensureActive()
            try {
                if (!matches(candidate, version)) {
                    if (!restarted && offset > 0) {
                        restarted = true
                        return@repeat
                    }
                    throw IOException()
                }
                check(candidate.renameTo(target))
                return target
            } finally {
                candidate.delete()
            }
        }
        throw IOException()
    }
}
