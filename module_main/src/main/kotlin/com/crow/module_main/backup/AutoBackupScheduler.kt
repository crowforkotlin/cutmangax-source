package com.crow.module_main.backup

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

// 使用系统 JobScheduler 持久化周期任务；setPersisted 依赖 Manifest 中的 RECEIVE_BOOT_COMPLETED。
object AutoBackupScheduler {
    const val JOB_ID = 0x4155544F

    fun schedule(
        context: Context,
        intervalDays: Int,
    ): Boolean {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        if (scheduler == null) {
            return false
        }
        val intervalMillis = AutoBackupPolicy.intervalMillis(intervalDays)
        val component = ComponentName(appContext, AutoBackupJobService::class.java)
        return try {
            val existingJob = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
            // 周期、服务与持久化属性一致时直接复用，避免每次打开页面重新调度而顺延任务。
            if (isSamePeriodicJob(existingJob, component, intervalMillis)) {
                true
            } else {
                val jobInfo =
                    JobInfo
                        .Builder(JOB_ID, component)
                        .setPeriodic(intervalMillis)
                        .setPersisted(true)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
                        .build()
                scheduler.schedule(jobInfo) == JobScheduler.RESULT_SUCCESS
            }
        } catch (_: RuntimeException) {
            // 系统调度服务异常时按调度失败返回，避免中断页面打开流程。
            false
        }
    }

    private fun isSamePeriodicJob(
        existingJob: JobInfo?,
        component: ComponentName,
        intervalMillis: Long,
    ): Boolean {
        if (existingJob == null) {
            return false
        }
        if (existingJob.service != component) {
            return false
        }
        if (!existingJob.isPeriodic || !existingJob.isPersisted) {
            return false
        }
        return existingJob.intervalMillis == intervalMillis
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        if (scheduler == null) {
            return
        }
        scheduler.cancel(JOB_ID)
    }

    fun reconcile(
        context: Context,
        settings: AutoBackupSettings,
    ) {
        if (settings.enabled) {
            schedule(context, settings.intervalDays)
        } else {
            cancel(context)
        }
    }
}
