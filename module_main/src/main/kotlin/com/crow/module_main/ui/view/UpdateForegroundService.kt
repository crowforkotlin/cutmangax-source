package com.crow.module_main.ui.view

import android.app.Notification
import android.app.Notification.VISIBILITY_PUBLIC
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import co.touchlab.stately.concurrency.AtomicBoolean
import co.touchlab.stately.concurrency.AtomicInt
import com.crow.base.application.app
import com.crow.base.tools.extensions.ensureDir
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.base.tools.extensions.getInstallIntent
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.startActivity
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.android.ext.android.get
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

class UpdateForegroundService : LifecycleService() {
    class NotificationReceiver : BroadcastReceiver() {
        override fun onReceive(
            context: Context,
            intent: Intent,
        ) {
            if (intent.action == "STOP_SERVICE") {
                context.stopService(Intent(context, UpdateForegroundService::class.java))
            }
        }
    }

    companion object {
        private const val START_ID = 1
        private const val CHANNEL_NAME = "CutMangaX Update"
    }

    private val mForegroundNF: ForegroundNF by lazy { ForegroundNF() }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        startForeground(
            START_ID,
            NotificationCompat
                .Builder(app, app.packageName)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
                .setContentTitle("CutMangaX 更新服务 - Loading...")
                .build(),
        )

        if (null == intent) {
            mForegroundNF.stopForegroundNotification()
            return START_NOT_STICKY
        }
        mForegroundNF.startForegroundNotification(intent.getStringExtra("link"))
        return super.onStartCommand(
            intent,
            flags,
            startId,
        )
    }

    override fun onDestroy() {
        mForegroundNF.stopForegroundNotification()
        super.onDestroy()
    }

    // 初始化前台通知，停止前台通知
    inner class ForegroundNF : ContextWrapper(this) {
        private var mNotificationManager: NotificationManager? = null
        private var mCall: Call? = null
        private var mJob: Job? = null

        init {
            createNotificationChannel()
        }

        private fun show(link: String) {
            mCall?.cancel()
            mJob?.cancel()
            mJob =
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching {
                        val apkDir = File("${app.externalCacheDir}/apks").ensureDir()
                        val apkFile = File(apkDir, "pastemanga.apk")
                        val apkFileSize = File(apkDir, "info.txt")
                        val apkFileLength = apkFile.length()
                        val request =
                            Request
                                .Builder()
                                .get()
                                .url(link)
                                .addHeader("RANGE", "bytes=${if (apkFile.exists()) apkFileLength else 0L}-")
                                .addHeader(MangaXStrings.PMXAPI, "3")
                                .build()
                        val currentProgress = AtomicInt(0)
                        val isComplete = AtomicBoolean(false)
                        val call = app.get<OkHttpClient>().newCall(request).also { mCall = it }
                        MangaXProgressFactory.createProgressListener(link) { _, _, percentage, bytesRead, totalBytes ->
                            if (currentProgress.get() < percentage) {
                                currentProgress.set(percentage + 5)
                                if (!isComplete.value) {
                                    mNotificationManager?.notify(
                                        1,
                                        NotificationCompat
                                            .Builder(app, app.packageName)
                                            .setContentTitle(
                                                "正在更新 - ${"%.2f".format(
                                                    bytesRead / 1048576.0,
                                                )}MB / ${"%.2f".format(totalBytes / 1048576.0)}MB",
                                            ).setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
                                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                                            .setProgress(100, percentage, false)
                                            .build(),
                                    )
                                }
                            }
                        }
                        val response = call.execute()
                        val body = response.body
                        val remoteFileLength = body.contentLength()
                        var localFileLength = apkFile.length()
                        apkFileSize.apply {
                            bufferedWriter(bufferSize = 256).use {
                                it.write("${remoteFileLength}_${getCurrentVersionCode()}")
                                it.flush()
                            }
                        }
                        val outputStream =
                            BufferedOutputStream(
                                FileOutputStream(
                                    apkFile,
                                    apkFile.exists() && (localFileLength < remoteFileLength),
                                ),
                            )
                        response.body.byteStream().apply { outputStream.use { output -> this.copyTo(output) } }
                        localFileLength = apkFile.length()
                        isComplete.value = true
                        mCall = null
                        withContext(Dispatchers.Main) {
                            delay(1250)
                            mNotificationManager?.notify(
                                1,
                                NotificationCompat
                                    .Builder(app, app.packageName)
                                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                                    .setSmallIcon(com.crow.mangax.R.mipmap.app_ic_launcher_new)
                                    .setContentTitle("已完成 - ${"%.2f".format(localFileLength / 1048576.0)}Mb")
                                    .setContentText("点击立即安装！")
                                    .setAutoCancel(true)
                                    .setContentIntent(
                                        PendingIntent.getActivity(
                                            app,
                                            0,
                                            app.getInstallIntent(apkFile),
                                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                                        ),
                                    ).setProgress(0, 0, false)
                                    .build(),
                            )
                            app.startActivity(app.getInstallIntent(apkFile))
                        }
                    }.onFailure {
                        lifecycleScope.launch {
                            MangaXProgressFactory.getProgressFactory(link)?.remove()?.removeProgressListener()
                        }
                    }
                }
        }

        // 创建通知渠道
        private fun createNotificationChannel() {
            mNotificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(app.packageName, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
                channel.lockscreenVisibility = VISIBILITY_PUBLIC
                channel.setShowBadge(false)
                mNotificationManager?.createNotificationChannel(channel)
            }
        }

        fun startForegroundNotification(link: String?) {
            if (link == null) {
                stopForegroundNotification()
                return
            }
            show(link)
        }

        // 停止前台服务并清除通知
        fun stopForegroundNotification() {
            mCall?.cancel()
            mJob?.cancel()
            mCall = null
            mJob = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                this@UpdateForegroundService.stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                this@UpdateForegroundService.stopForeground(true)
            }
            this@UpdateForegroundService.stopSelf()
        }

        private fun failure() {
        }
    }
}
