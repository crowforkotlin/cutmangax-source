package com.crow.base.tools.coroutine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 页面内同一操作只保留最新请求，完成后允许显式重试。 */
class LatestRequest<K : Any>(
    private val scope: CoroutineScope,
) {
    private val lock = Any()
    private var key: K? = null
    private var job: Job? = null

    val isRunning: Boolean
        get() = synchronized(lock) { job?.isActive == true }

    fun launch(
        requestKey: K,
        block: suspend CoroutineScope.() -> Unit,
    ) {
        val previous: Job?
        val next: Job
        synchronized(lock) {
            if (key == requestKey && job?.let { !it.isCompleted && !it.isCancelled } == true) return
            previous = job
            next = scope.launch(start = CoroutineStart.LAZY, block = block)
            key = requestKey
            job = next
            next.invokeOnCompletion {
                synchronized(lock) {
                    if (job === next) {
                        job = null
                        key = null
                    }
                }
            }
        }
        previous?.cancel()
        next.start()
    }

    fun cancel() {
        val previous =
            synchronized(lock) {
                val old = job
                job = null
                key = null
                old
            }
        previous?.cancel()
    }
}
