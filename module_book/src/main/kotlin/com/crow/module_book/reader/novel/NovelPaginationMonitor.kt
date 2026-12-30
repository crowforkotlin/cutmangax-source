package com.crow.module_book.reader.novel

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.Channel

/** 所有入口均在主线程使用，避免诊断与分页工作线程争用。 */
internal class NovelPaginationMonitor {
    val stats = NovelPaginationDiagnostics()
    val wake = Channel<Unit>(Channel.CONFLATED)
    var lastActivity = 0L
        private set
    var interacting = false
        private set

    fun activity() {
        lastActivity = System.nanoTime()
        wake.trySend(Unit)
    }

    fun interaction(active: Boolean) {
        interacting = active
        if (active) activity()
    }

    fun windowLookup(hit: Boolean) {
        stats.windowLookup(hit)
        activity()
    }

    fun chapterChanged() {
        stats.chapterChanged()
        activity()
    }

    fun layoutChanged() {
        stats.layoutChanged()
        stats.resetFrameBaseline()
        activity()
    }

    fun buildFinished(
        elapsed: Long,
        outcome: BuildOutcome,
    ) {
        stats.buildFinished(elapsed, outcome)
        activity()
    }

    fun report(
        refreshHz: Float,
        memory: ActivityManager.MemoryInfo?,
    ) {
        val s = stats.takeSummary()
        val runtime = Runtime.getRuntime()
        val heapUsed = runtime.totalMemory() - runtime.freeMemory()
        // 发布版会移除常用日志方法，显式启用时使用保留的输出入口。
        Log.println(
            Log.INFO,
            TAG,
            "frames=${s.frames} intervalNs=${s.frameNanos} maxIntervalNs=${s.maxFrameNanos} " +
                "over1.5Budget=${s.overBudget} estimatedMissed=${s.estimatedMissed} hz=$refreshHz " +
                "windowHits=${s.hits} windowMisses=${s.misses} builds=${s.builds} " +
                "cancelled=${s.cancelled} failed=${s.failed} buildNs=${s.buildNanos} " +
                "maxBuildNs=${s.maxBuildNanos} chapterChanges=${s.chapters} reflows=${s.reflows} " +
                "heapUsedBytes=$heapUsed heapMaxBytes=${runtime.maxMemory()} " +
                "systemLowMemory=${memory?.lowMemory} availableBytes=${memory?.availMem} " +
                "pressureThresholdBytes=${memory?.threshold}",
        )
    }

    companion object {
        const val TAG = "CMXNovelPerf"

        fun enabled(): Boolean = Log.isLoggable(TAG, Log.DEBUG)
    }
}

/** 只在分页或翻页活动期间请求帧，离开前台时取消采样以排除后台间隔。 */
@Composable
internal fun NovelPaginationSampling(monitor: NovelPaginationMonitor) {
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    LaunchedEffect(monitor, owner, view) {
        val manager = view.context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memory = ActivityManager.MemoryInfo()

        fun report(hz: Float) {
            val info =
                try {
                    manager?.getMemoryInfo(memory)
                    memory.takeIf { manager != null }
                } catch (_: RuntimeException) {
                    null
                }
            monitor.report(hz, info)
        }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    monitor.wake.receive()
                    if (!monitor.interacting && System.nanoTime() - monitor.lastActivity >= SAMPLE_TAIL_NANOS) continue
                    var hz = view.display?.refreshRate ?: 60f
                    while (monitor.interacting || System.nanoTime() - monitor.lastActivity < SAMPLE_TAIL_NANOS) {
                        val report = withFrameNanos { monitor.stats.frame(it, hz) }
                        if (report) {
                            report(hz)
                            hz = view.display?.refreshRate ?: 60f
                        }
                    }
                    report(hz)
                    monitor.stats.resetFrameBaseline()
                }
            } finally {
                monitor.stats.resetFrameBaseline()
            }
        }
    }
}

private const val SAMPLE_TAIL_NANOS = 1_000_000_000L
