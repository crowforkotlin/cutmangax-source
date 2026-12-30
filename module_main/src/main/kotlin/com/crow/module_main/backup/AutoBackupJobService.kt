package com.crow.module_main.backup

import android.app.job.JobParameters
import android.app.job.JobService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

// JobService 只负责把备份放到后台线程执行，不依赖界面启动，也不在后台弹窗或发通知。
class AutoBackupJobService : JobService() {
    private val stateLock = Any()
    private val worker: ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "auto-backup-job")
        }
    private var activeJob: ActiveJob? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val appContext = applicationContext
        val cancellation = AutoBackupCancellation()
        val active = ActiveJob(cancellation)
        synchronized(stateLock) {
            activeJob = active
        }
        val future =
            worker.submit {
                try {
                    // 执行前再次校验开关，避免停用后残留的系统任务继续写入备份。
                    if (AutoBackupRepository.loadSettings(appContext).enabled) {
                        // Job 开始前固定云端授权指纹；执行期间换账号配置或新启用都不在本次上传。
                        val cloudBinding =
                            runCatching {
                                AutoBackupCloud.state(appContext).takeIf { it.enabled }?.binding
                            }.getOrNull()
                        AutoBackupRepository.performBackup(appContext, cancellation) { jsonContent ->
                            // 仅系统定时任务在本地完整成功后上传云端，手动立即备份不传回调。
                            if (!cancellation.isCancelled()) {
                                AutoBackupCloud.uploadAfterLocalSuccess(
                                    appContext,
                                    jsonContent,
                                    cancellation,
                                    cloudBinding,
                                )
                            }
                        }
                    }
                } finally {
                    val shouldFinish =
                        synchronized(stateLock) {
                            if (activeJob === active) {
                                activeJob = null
                            }
                            !active.stopped
                        }
                    if (shouldFinish) {
                        jobFinished(params, false)
                    }
                }
            }
        active.future = future
        synchronized(stateLock) {
            if (active.stopped) {
                future.cancel(true)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        cancelActiveJob()
        // 返回 true 交由系统按周期任务策略重试；本次执行被取消后不再调用 jobFinished。
        return true
    }

    override fun onDestroy() {
        cancelActiveJob()
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun cancelActiveJob() {
        val active =
            synchronized(stateLock) {
                activeJob?.also {
                    it.stopped = true
                    it.cancellation.cancel()
                    activeJob = null
                }
            }
        active?.future?.cancel(true)
    }

    private class ActiveJob(
        val cancellation: AutoBackupCancellation,
    ) {
        @Volatile
        var stopped: Boolean = false

        @Volatile
        var future: Future<*>? = null
    }
}
