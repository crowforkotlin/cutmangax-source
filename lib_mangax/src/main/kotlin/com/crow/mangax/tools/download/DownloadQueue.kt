package com.crow.mangax.tools.download

import kotlinx.coroutines.joinAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** 下载任务归属类型（漫画按话，轻小说按卷）。 */
enum class DownloadKind { COMIC, NOVEL }

/** 下载任务生命周期状态，用于队列 UI、按钮控制和断点重试。 */
enum class DownloadStatus { QUEUED, RUNNING, PAUSED, FAILED, COMPLETED }

/**
 * 进程级下载队列里的单个任务快照。
 *
 * 状态变更经 [DownloadQueue.items] 发出，让选章页与「我的下载 -> 队列」共用同一份真相。
 */
data class DownloadQueueItem(
    val key: String,
    val kind: DownloadKind,
    val bookKey: String,
    val bookName: String,
    val itemId: String,
    val itemName: String,
    val status: DownloadStatus,
    val saved: Int = 0,
    val total: Int = 0,
    val fraction: Float? = null,
    val error: String? = null,
    val enqueuedAt: Long = System.currentTimeMillis(),
)

/** 将本地缓存字节数格式化为易读单位，使用固定小数点避免地区分隔符差异。 */
fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

/**
 * 进程级下载状态机与并发限制调度器。
 *
 * 所有真实抓包与落盘都通过 [DownloadTasks.scope] 执行并通过全局信号量限流，
 * 避免一次勾选上百话时把 CDN 打穿或触发限流；暂停、重试与失败原因都在内存中持久化，
 * 用户离开下载页后再进入下载管理页也能继续操控同一个任务。
 */
object DownloadQueue {

    /** 限制同时运行的下载任务数，兼顾吞吐与站点风控。 */
    const val MAX_CONCURRENCY = 2

    private val semaphore = Semaphore(MAX_CONCURRENCY)
    private val lock = Any()

    private val _items = MutableStateFlow<Map<String, DownloadQueueItem>>(emptyMap())
    val items: StateFlow<Map<String, DownloadQueueItem>> = _items.asStateFlow()

    private val _isPausedAll = MutableStateFlow(false)
    val isPausedAll: StateFlow<Boolean> = _isPausedAll.asStateFlow()

    // pause/cancel 会先移除 jobs 中的引用。文件删除仍须等这些写盘协程实际退出。
    private val writers = mutableMapOf<Job, Pair<DownloadKind, String>>()
    private val deleting = mutableSetOf<Pair<DownloadKind, String>>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val executors = ConcurrentHashMap<String, suspend ((Int, Int, Float?) -> Unit) -> String?>()

    fun comicKey(bookUuid: String, chapterUuid: String): String = "comic:$bookUuid:$chapterUuid"

    fun novelKey(pathword: String, volumeId: String): String = "novel:$pathword:$volumeId"

    /**
     * 将一个任务加入队列。
     *
     * 若相同 key 已在等待或下载中则跳过，避免重复点击叠加同一章并发；
     * 若处于「全部暂停」状态则先以 PAUSED 入列等待用户恢复。
     */
    fun enqueue(
        item: DownloadQueueItem,
        executor: suspend (report: (saved: Int, total: Int, fraction: Float?) -> Unit) -> String?,
    ) {
        synchronized(lock) {
            if ((item.kind to item.bookKey) in deleting) return
            val existing = _items.value[item.key]
            if (existing != null && (existing.status == DownloadStatus.QUEUED || existing.status == DownloadStatus.RUNNING)) {
                return
            }
            executors[item.key] = executor
            val initialStatus = if (_isPausedAll.value) DownloadStatus.PAUSED else DownloadStatus.QUEUED
            _items.value = _items.value + (
                item.key to item.copy(status = initialStatus, error = null)
            )
            if (initialStatus == DownloadStatus.QUEUED) {
                launchWorkerLocked(item.key)
            }
        }
    }

    /** 暂停指定任务：先落成 PAUSED 状态再取消协程，确保取消异常不会被误判为失败。 */
    fun pause(key: String) {
        val jobToCancel: Job?
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.RUNNING) return
            _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED))
            jobToCancel = jobs.remove(key)
        }
        jobToCancel?.cancel()
    }

    /** 恢复已暂停任务，依赖底层已落盘分片自动断点续传。 */
    fun resume(key: String) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.PAUSED || !executors.containsKey(key)) return
            _isPausedAll.value = false
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null)
            )
            launchWorkerLocked(key)
        }
    }

    /** 重试已失败任务，保留原任务上下文直接重新入列执行。 */
    fun retry(key: String) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.FAILED || !executors.containsKey(key)) return
            _isPausedAll.value = false
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null)
            )
            launchWorkerLocked(key)
        }
    }

    /** 暂停所有等待中或执行中的任务。 */
    fun pauseAll() {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            _isPausedAll.value = true
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.RUNNING) {
                    updated[key] = item.copy(status = DownloadStatus.PAUSED)
                    jobs.remove(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
        }
        toCancel.forEach { it.cancel() }
    }

    /** 恢复队列中所有处于暂停态且具备执行器的任务。 */
    fun resumeAll() {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.PAUSED && executors.containsKey(key)) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    /** 一键重试队列内全部失败任务。 */
    fun retryAllFailed() {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.FAILED && executors.containsKey(key)) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    /** 暂停并恢复单个作品下全部活动任务，给详情页/下载页的控制条复用。 */
    fun pauseByBook(kind: DownloadKind, bookKey: String) {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.RUNNING)
                ) {
                    updated[key] = item.copy(status = DownloadStatus.PAUSED)
                    jobs.remove(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
        }
        toCancel.forEach { it.cancel() }
    }

    fun resumeByBook(kind: DownloadKind, bookKey: String) {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.PAUSED && executors.containsKey(key)
                ) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    fun retryFailedByBook(kind: DownloadKind, bookKey: String) {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.FAILED && executors.containsKey(key)
                ) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    /** 取消并移出单个任务。 */
    fun cancel(key: String) {
        val jobToCancel: Job?
        synchronized(lock) {
            _items.value = _items.value - key
            executors.remove(key)
            jobToCancel = jobs.remove(key)
        }
        jobToCancel?.cancel()
    }

    /** 清空已完成任务记录。 */
    fun clearCompleted() {
        synchronized(lock) {
            val completedKeys = _items.value.values
                .filter { it.status == DownloadStatus.COMPLETED }
                .map { it.key }
            if (completedKeys.isEmpty()) return
            _items.value = _items.value - completedKeys.toSet()
            completedKeys.forEach { executors.remove(it) }
        }
    }

    /** 删除整本缓存时同步清理对应作品的所有队列任务，避免队列里残留失效条目。 */
    fun clearByBook(kind: DownloadKind, bookKey: String) {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            val targetKeys = _items.value.values
                .filter { it.kind == kind && it.bookKey == bookKey }
                .map { it.key }
            if (targetKeys.isEmpty()) return
            _items.value = _items.value - targetKeys.toSet()
            targetKeys.forEach { key ->
                executors.remove(key)
                jobs.remove(key)?.let { toCancel.add(it) }
            }
        }
        toCancel.forEach { it.cancel() }
    }

    // 元数据下载也会创建作品目录，和章节写入一起纳入删除等待。
    fun writeMetadata(kind: DownloadKind, bookKey: String, block: suspend () -> Unit) {
        val book = kind to bookKey
        synchronized(lock) {
            if (book in deleting) return
            val job = DownloadTasks.scope.launch(start = CoroutineStart.LAZY) { block() }
            trackWriter(job, book)
            job.start()
        }
    }

    private fun trackWriter(job: Job, book: Pair<DownloadKind, String>) {
        writers[job] = book
        job.invokeOnCompletion { synchronized(lock) { writers.remove(job) } }
    }

    suspend fun deleteBook(kind: DownloadKind, bookKey: String, delete: () -> Boolean): Boolean {
        val book = kind to bookKey
        val active = synchronized(lock) {
            if (!deleting.add(book)) return false
            writers.filterValues { it == book }.keys.toList()
        }
        try {
            clearByBook(kind, bookKey)
            active.forEach { it.cancel() }
            active.joinAll()
            return delete()
        } finally {
            synchronized(lock) { deleting.remove(book) }
        }
    }

    private fun launchWorkerLocked(key: String) {
        val item = _items.value[key] ?: return
        val book = item.kind to item.bookKey
        if (book in deleting) return
        val executor = executors[key] ?: return
        jobs.remove(key)?.cancel()
        // LAZY 启动保证 jobs[key] 在协程体 finally 运行前就已完成注册，杜绝并发覆盖误删
        val job = DownloadTasks.scope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext[Job]!!
            try {
                semaphore.withPermit {
                    val active = synchronized(lock) {
                        val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized false
                        if (current.status != DownloadStatus.QUEUED) return@synchronized false
                        _items.value = _items.value + (
                            key to current.copy(status = DownloadStatus.RUNNING, error = null)
                        )
                        true
                    }
                    if (!active) return@withPermit

                    val failure = executor { saved, total, fraction ->
                        synchronized(lock) {
                            val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                            if (current.status == DownloadStatus.RUNNING) {
                                _items.value = _items.value + (
                                    key to current.copy(
                                        saved = saved,
                                        total = total,
                                        fraction = fraction ?: current.fraction,
                                    )
                                )
                            }
                        }
                    }

                    synchronized(lock) {
                        val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                        if (current.status != DownloadStatus.RUNNING) return@synchronized
                        if (failure == null) {
                            _items.value = _items.value + (
                                key to current.copy(
                                    status = DownloadStatus.COMPLETED,
                                    saved = if (current.total > 0) current.total else current.saved,
                                    fraction = 1f,
                                    error = null,
                                )
                            )
                            executors.remove(key)
                        } else {
                            _items.value = _items.value + (
                                key to current.copy(
                                    status = DownloadStatus.FAILED,
                                    error = failure,
                                )
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                synchronized(lock) {
                    val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                    if (current.status == DownloadStatus.RUNNING || current.status == DownloadStatus.QUEUED) {
                        _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED))
                    }
                }
            } catch (throwable: Throwable) {
                synchronized(lock) {
                    val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                    if (current.status == DownloadStatus.RUNNING) {
                        _items.value = _items.value + (
                            key to current.copy(
                                status = DownloadStatus.FAILED,
                                error = throwable.message?.take(60) ?: throwable.javaClass.simpleName,
                            )
                        )
                    }
                }
            } finally {
                synchronized(lock) {
                    val currentJob = coroutineContext[Job]
                    if (jobs[key] === currentJob) {
                        jobs.remove(key)
                    }
                }
            }
        }
        jobs[key] = job
        trackWriter(job, book)
        job.start()
    }
}
