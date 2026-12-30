package com.crow.module_main.backup

import android.app.job.JobParameters
import android.app.job.JobService
import java.util.concurrent.Executors
import java.util.concurrent.Future

// 周期备份与云端重试分别取消，系统停止其中一个任务时不影响另一个。
class AutoBackupJobService : JobService() {
    private val worker = Executors.newFixedThreadPool(2)
    private val lock = Any()
    private val active = mutableMapOf<Int, ActiveJob>()

    override fun onStartJob(params: JobParameters): Boolean {
        val job = ActiveJob(AutoBackupCancellation(), params.extras.getString(AutoBackupScheduler.RETRY_TOKEN))
        synchronized(lock) {
            active.remove(params.jobId)?.stop()
            active[params.jobId] = job
            job.future =
                worker.submit {
                    var retry = false
                    try {
                        if (params.jobId == AutoBackupScheduler.RETRY_JOB_ID) {
                            val token = params.extras.getString(AutoBackupScheduler.RETRY_TOKEN)
                            if (token != null) {
                                retry =
                                    try {
                                        AutoBackupRetry.run(applicationContext, token, job.cancellation)
                                    } catch (_: Exception) {
                                        if (!job.cancellation.isCancelled()) AutoBackupRetry.fail(applicationContext, token)
                                        false
                                    }
                            }
                        } else if (params.jobId == AutoBackupScheduler.JOB_ID) {
                            val context = applicationContext
                            if (AutoBackupRepository.loadSettings(context).enabled) {
                                val binding = AutoBackupCloud.authorization(context)
                                AutoBackupRepository.performBackup(context, job.cancellation, cloudBinding = binding)
                            }
                        }
                    } finally {
                        synchronized(lock) {
                            if (active[params.jobId] === job) {
                                active.remove(params.jobId)
                                jobFinished(params, retry && !job.cancellation.isCancelled())
                            }
                        }
                    }
                }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        synchronized(lock) {
            val job = active[params.jobId]
            if (job != null && job.token == params.extras.getString(AutoBackupScheduler.RETRY_TOKEN)) {
                active.remove(params.jobId)?.stop()
            }
        }
        return if (params.jobId == AutoBackupScheduler.RETRY_JOB_ID) {
            AutoBackupRetry.isCurrent(applicationContext, params.extras.getString(AutoBackupScheduler.RETRY_TOKEN))
        } else {
            AutoBackupRepository.loadSettings(applicationContext).enabled
        }
    }

    override fun onDestroy() {
        synchronized(lock) {
            active.values.forEach { it.stop() }
            active.clear()
        }
        worker.shutdownNow()
        super.onDestroy()
    }

    private class ActiveJob(
        val cancellation: AutoBackupCancellation,
        val token: String?,
    ) {
        var future: Future<*>? = null

        fun stop() {
            cancellation.cancel()
            future?.cancel(true)
        }
    }
}
