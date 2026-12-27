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
                        AutoBackupRepository.performBackup(appContext, cancellation)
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
