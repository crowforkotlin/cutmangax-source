package com.crow.module_main.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.crow.base.tools.extensions.getInstallIntent
import com.crow.module_main.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 应用内更新的唯一入口。
 *
 * 下载交给 WorkManager 而不是自建前台服务：Service 被系统杀掉后不会自己回来，
 * WorkManager 会把任务落进数据库，进程死亡、断网、重启后由系统重新拉起，
 * 这才叫后台更新。下载中的可见进度仍由 `setForeground` 提供，且任务带有
 * 网络约束与重试策略，失败不再是「点一下没反应」。
 */
object UpdateDownloader {

    /** 唯一任务名：同一时刻只允许一个更新任务，重下会替换旧任务。 */
    const val UNIQUE_WORK_NAME = "cutmangax_update"

    const val KEY_LINK = "link"
    const val KEY_VERSION_CODE = "version_code"

    /** 进度：0..100；总长度未知时为 0，界面按不确定进度渲染。 */
    const val KEY_PROGRESS = "progress"
    const val KEY_BYTES = "bytes"
    const val KEY_TOTAL = "total"

    /** 失败原因，直接来自异常信息，供弹窗展示。 */
    const val KEY_ERROR = "error"

    /** 用户点通知上的「取消」时发出的动作。 */
    const val ACTION_CANCEL = "com.crow.module_main.action.CANCEL_UPDATE"

    internal const val CHANNEL_ID = "app_update"
    internal const val PROGRESS_NOTIFICATION_ID = 1301
    internal const val RESULT_NOTIFICATION_ID = 1302

    fun workInfos(context: Context): Flow<List<WorkInfo>> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME)

    /**
     * 投递下载任务。
     *
     * @param versionCode 期望装出来的版本，用于在下载结束时校验 APK 清单。
     */
    fun enqueue(context: Context, link: String, versionCode: Int) {
        val request = OneTimeWorkRequestBuilder<UpdateWorker>()
            .setInputData(workDataOf(KEY_LINK to link, KEY_VERSION_CODE to versionCode))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            // 用户点下「前往更新」就是现在要，加急让系统立刻跑；配额用尽时退回普通任务
            // 而不是丢弃，否则点了更新却什么都不发生，比原来的前台服务更难排查。
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * 停止下载，保留半成品。
     *
     * 不在这里删 `.part`：取消是异步的，worker 可能仍在写，删掉后继续写会留下
     * 一个断点对不上的空洞；保留它，用户下次点更新时从断点续传。
     */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    /**
     * 拉起系统安装器。
     *
     * 用 `ACTION_VIEW` + FileProvider，安装与否由系统安装器判定：本应用只需要在清单里
     * 声明 `REQUEST_INSTALL_PACKAGES`，让系统知道「这个 UID 可能会请求安装」，
     * 不需要 `canRequestPackageInstalls()` 自检，也不需要把用户绕去设置页。
     * targetSdk >= 26 时 AOSP 的 InstallStart 会直接丢弃未声明该权限的安装请求，
     * 所以权限本身不能删，删了安装器会以「解析失败」结束。
     *
     * @return 是否成功拉起安装器。
     */
    fun install(context: Context, file: File): Boolean =
        runCatching { context.startActivity(context.getInstallIntent(file)) }.isSuccess

    /** 有可用安装包就直接装，返回是否真的拉起了安装器。 */
    fun installReady(context: Context, versionCode: Int): Boolean {
        val file = UpdateStore(context).readyApk(versionCode) ?: return false
        return install(context, file)
    }

    internal fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.main_update_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    /** 下载中的前台通知；长按通知或展开后才可见的取消入口见 [UpdateCancelReceiver]。 */
    internal fun progressNotification(context: Context, progress: Int, bytes: Long, total: Long): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
            .setContentTitle(context.getString(R.string.main_update_downloading))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(launchIntent(context))
            .addAction(0, context.getString(R.string.main_update_cancel_download), cancelIntent(context))
        if (total > 0L && progress in 0..100) {
            builder.setContentText(context.getString(R.string.main_update_progress, progress, bytes.toMb(), total.toMb()))
                .setProgress(100, progress, false)
        } else {
            builder.setContentText(context.getString(R.string.main_update_progress_unknown, bytes.toMb()))
                .setProgress(0, 0, true)
        }
        return builder.build()
    }

    /** 下载结束后的通知：成功可点击安装，失败可点击回到应用。 */
    internal fun resultNotification(context: Context, versionCode: Int, error: String?): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        return if (error == null) {
            builder.setContentTitle(context.getString(R.string.main_update_downloaded))
                .setContentText(context.getString(R.string.main_update_downloaded_tips))
                .setContentIntent(PendingIntent.getActivity(
                    context, 0, context.getInstallIntent(UpdateStore(context).apkFile(versionCode)),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                ))
                .build()
        } else {
            builder.setContentTitle(context.getString(R.string.main_update_failed))
                .setContentText(error)
                .setContentIntent(launchIntent(context))
                .build()
        }
    }

    /** 属于本模块，不知道宿主 Activity 的名字，交给 PackageManager 解析启动入口。 */
    private fun launchIntent(context: Context): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

    private fun cancelIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, UpdateCancelReceiver::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun Long.toMb(): String = "%.1fMB".format(this / 1048576.0)
}

/**
 * 下载并校验更新包。
 *
 * 断点续传：`.part` 留在原地，重试从它的长度继续。服务器不支持 `Range`
 * （回 200 而不是 206）时丢掉已下载部分重新写，避免把两段响应拼成一个坏包。
 */
class UpdateWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    companion object {
        private const val MAX_ATTEMPTS = 3
        private const val BUFFER_SIZE = 64 * 1024

        /** 进度上报节流：`setProgress` 每次都要写数据库，按字节触发会把库写满。 */
        private const val PROGRESS_STEP = 2
        private const val PROGRESS_INTERVAL_MS = 500L
    }

    private val mClient: OkHttpClient by lazy { OkHttpClient() }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(0, 0L, -1L)

    override suspend fun doWork(): Result {
        val link = inputData.getString(UpdateDownloader.KEY_LINK)?.takeIf { it.isNotBlank() }
            ?: return Result.failure(workDataOf(UpdateDownloader.KEY_ERROR to "缺少下载地址"))
        val versionCode = inputData.getInt(UpdateDownloader.KEY_VERSION_CODE, 0)
        val store = UpdateStore(applicationContext)
        UpdateDownloader.ensureChannel(applicationContext)
        setForeground(foregroundInfo(0, 0L, -1L))

        return try {
            // 已经下好的包在重试时直接复用，不再白跑一遍网络；此时也没有 .part 可转正。
            if (store.readyApk(versionCode) == null) {
                download(store, link, versionCode)
                store.promote(versionCode) ?: throw IOException("安装包校验失败")
            }
            notifyResult(null)
            Result.success(workDataOf(UpdateDownloader.KEY_PROGRESS to 100))
        } catch (cancel: CancellationException) {
            // 取消不是失败：`.part` 留给下一次续传，通知由 WorkManager 收回。
            throw cancel
        } catch (error: Exception) {
            if (runAttemptCount + 1 >= MAX_ATTEMPTS) {
                val reason = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
                notifyResult(reason)
                Result.failure(workDataOf(UpdateDownloader.KEY_ERROR to reason))
            } else {
                Result.retry()
            }
        }
    }

    private suspend fun download(store: UpdateStore, link: String, versionCode: Int) {
        val partFile = store.partFile(versionCode)
        val offset = if (partFile.isFile) partFile.length() else 0L
        // 直连下载地址，不经 app 的 OkHttp 单例：那个实例里的拦截器会改写 url 与请求头，
        // 而更新包来自第三方 CDN，带 `PmxApi` 反而会被当成 API 请求处理。
        // 原来的实现虽然加了该头，也被拦截器的 "3" 分支原地删掉了，净效果同样是裸 GET。
        val request = Request.Builder()
            .url(link)
            .apply { if (offset > 0L) header("Range", "bytes=$offset-") }
            .build()

        val call = mClient.newCall(request)
        // 取消时 OkHttp 的阻塞读不会自己返回，必须 cancel 才能让 read 抛出来，
        // 否则任务已取消而线程仍挂在 socket 上。
        val detach = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (response.code == 416) {
                    // 本地残留比远端文件还长：整段重来。
                    partFile.delete()
                    throw IOException("续传区间无效")
                }
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body
                val resumed = offset > 0L && response.code == 206
                if (offset > 0L && !resumed) partFile.delete()
                val start = if (resumed) offset else 0L
                val length = body.contentLength()
                val total = if (length > 0L) length + start else -1L
                var written = start

                body.byteStream().use { input ->
                    withContext(Dispatchers.IO) {
                        FileOutputStream(partFile, resumed).use { fileOut ->
                            val out = fileOut.buffered(BUFFER_SIZE)
                            val buffer = ByteArray(BUFFER_SIZE)
                            var lastProgress = -1
                            var lastReportAt = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                written += read
                                if (total <= 0L) continue
                                val progress = ((written * 100) / total).toInt()
                                val now = System.currentTimeMillis()
                                if (progress >= lastProgress + PROGRESS_STEP || now - lastReportAt >= PROGRESS_INTERVAL_MS) {
                                    lastProgress = progress
                                    lastReportAt = now
                                    report(progress, written, total)
                                }
                            }
                            out.flush()
                        }
                    }
                }
                if (total > 0L && written != total) throw IOException("下载不完整：$written/$total")
                report(100, written, total.coerceAtLeast(written))
            }
        } finally {
            detach?.dispose()
        }
    }

    private suspend fun report(progress: Int, bytes: Long, total: Long) {
        setProgress(workDataOf(
            UpdateDownloader.KEY_PROGRESS to progress,
            UpdateDownloader.KEY_BYTES to bytes,
            UpdateDownloader.KEY_TOTAL to total
        ))
        setForeground(foregroundInfo(progress, bytes, total))
    }

    private fun foregroundInfo(progress: Int, bytes: Long, total: Long) = ForegroundInfo(
        UpdateDownloader.PROGRESS_NOTIFICATION_ID,
        UpdateDownloader.progressNotification(applicationContext, progress, bytes, total)
    )

    private fun notifyResult(error: String?) {
        val context = applicationContext
        // 通知权限被拒时系统会静默丢掉这条通知，这里先判一次，免得白构造一遍。
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        runCatching {
            NotificationManagerCompat.from(context).notify(
                UpdateDownloader.RESULT_NOTIFICATION_ID,
                UpdateDownloader.resultNotification(
                    context,
                    inputData.getInt(UpdateDownloader.KEY_VERSION_CODE, 0),
                    error
                )
            )
        }
    }
}

/**
 * 通知上的「取消」：停掉下载任务。
 *
 * 只负责取消，不在这里 `cancel(id)` 进度通知：那条通知归 WorkManager 的
 * `SystemForegroundService` 所有，任务结束时会由它自己收回；抢先按 id 取消可能
 * 在 worker 尚未停止时就把前台通知拿掉，留下一个「前台服务却没有通知」的短暂状态。
 */
class UpdateCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateDownloader.ACTION_CANCEL) return
        UpdateDownloader.cancel(context)
    }
}
