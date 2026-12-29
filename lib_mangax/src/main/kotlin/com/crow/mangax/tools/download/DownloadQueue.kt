package com.crow.mangax.tools.download

import android.content.Context
import com.crow.base.application.AppMessage
import com.crow.base.application.networkHint
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

typealias DownloadExecutor = suspend (report: (saved: Int, total: Int, fraction: Float?) -> Unit) -> String?

/** 下载任务归属类型（漫画按话，轻小说按卷）。 */
@Serializable
enum class DownloadKind { COMIC, NOVEL }

/** 下载任务生命周期状态，用于队列 UI、按钮控制和断点重试。 */
@Serializable
enum class DownloadStatus { QUEUED, RUNNING, PAUSED, FAILED, COMPLETED }

/** 队列多选可执行的批量动作；批量删除与取消不在支持范围内。 */
enum class DownloadBatchAction { PAUSE, RESUME, RETRY_FAILED }

/**
 * 进程级下载队列里的单个任务快照。
 *
 * 状态变更经 [DownloadQueue.items] 发出，让选章页与「我的下载 -> 队列」共用同一份真相；
 * 同时保存章节恢复所需的路径与邻章信息，使进程重启后仍能重建执行器继续下载。
 */
@Serializable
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
    val pathword: String = "",
    val group: String = "",
    val chapterIndex: Int = 0,
    val previous: String = "",
    val next: String = "",
    @kotlinx.serialization.Transient val waitFor: DownloadWait? = null,
    @kotlinx.serialization.Transient val averageBytesPerSecond: Long? = null,
    @kotlinx.serialization.Transient val estimatedRemainingSeconds: Long? = null,
)

/** 落盘的队列快照，仅保留未完成的任务与全局暂停标记。 */
@Serializable
data class PersistedDownloadQueue(
    val isPausedAll: Boolean = false,
    val items: List<DownloadQueueItem> = emptyList(),
)

/** 下载队列持久化读写接口，拆出以便在无 Android 运行时的 JVM 单测中直接验证恢复行为。 */
interface DownloadQueueStore {
    fun read(): PersistedDownloadQueue?

    fun write(snapshot: PersistedDownloadQueue)
}

/** 基于临时文件写盘加原子替换的本地队列存储。 */
class FileDownloadQueueStore(
    private val file: File,
) : DownloadQueueStore {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val backup = File(file.path + ".bak")
    private val temp = File(file.path + ".tmp")
    private val log = Logger.getLogger("DownloadQueue")

    @Synchronized
    override fun read(): PersistedDownloadQueue? {
        for (source in listOf(file, backup)) {
            if (!source.isFile) continue
            try {
                return json.decodeFromString(PersistedDownloadQueue.serializer(), source.readText())
            } catch (error: Exception) {
                log.warning("Queue read failed: " + error.javaClass.simpleName)
            }
        }
        return null
    }

    @Synchronized
    override fun write(snapshot: PersistedDownloadQueue) {
        try {
            val parent = requireNotNull(file.absoluteFile.parentFile)
            if (snapshot.items.isEmpty() && !snapshot.isPausedAll) {
                for (entry in listOf(backup, file, temp)) check(!entry.exists() || entry.delete())
                return
            }
            check(parent.isDirectory || parent.mkdirs() || parent.isDirectory)
            FileOutputStream(temp).use { out ->
                out.write(json.encodeToString(snapshot).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            // Android 同目录 rename 可原子替换，兼容 API 23。部分 JVM 不允许覆盖已有文件。
            if (!temp.renameTo(file)) {
                check(file.isFile)
                check(!backup.exists() || backup.delete())
                check(file.renameTo(backup))
                if (!temp.renameTo(file)) {
                    backup.renameTo(file)
                    error("Cannot replace queue")
                }
            }
            if (backup.exists()) check(backup.delete())
        } catch (error: Exception) {
            log.warning("Queue write failed: " + error.javaClass.simpleName)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }
}

// 旧 download_queue.json 没有账号归属，不自动认领或覆盖。
internal fun queueFileName(account: String): String {
    if (account.isBlank()) return "queue-guest.json"
    val digest = MessageDigest.getInstance("SHA-256").digest(account.toByteArray(Charsets.UTF_8))
    return "queue-" + digest.joinToString("") { "%02x".format(Locale.ROOT, it) } + ".json"
}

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
    private const val NETWORK_SETTLE_MS = 750L

    private val semaphore = Semaphore(MAX_CONCURRENCY)
    private val lock = Any()
    private val persistIO = Dispatchers.IO.limitedParallelism(1)

    private val _items = MutableStateFlow<Map<String, DownloadQueueItem>>(emptyMap())
    val items: StateFlow<Map<String, DownloadQueueItem>> = _items.asStateFlow()

    private val _isPausedAll = MutableStateFlow(false)
    val isPausedAll: StateFlow<Boolean> = _isPausedAll.asStateFlow()

    // pause/cancel 会先移除 jobs 中的引用。文件删除仍须等这些写盘协程实际退出。
    private val writers = mutableMapOf<Job, Pair<DownloadKind, String>>()
    private val deleting = mutableSetOf<Pair<DownloadKind, String>>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val executors = ConcurrentHashMap<String, DownloadExecutor>()
    private var store: DownloadQueueStore? = null
    private var executorFactory: ((DownloadQueueItem) -> DownloadExecutor?)? = null
    private var pendingPersistJob: Job? = null

    fun comicKey(
        bookUuid: String,
        chapterUuid: String,
    ): String = "comic:$bookUuid:$chapterUuid"

    fun novelKey(
        pathword: String,
        volumeId: String,
    ): String = "novel:$pathword:$volumeId"

    /**
     * 在应用启动后挂载本地队列文件与执行器工厂，恢复上次进程未完成的任务。
     */
    fun configure(
        context: Context,
        isCompleteOnDisk: (DownloadQueueItem) -> Boolean,
        executorFactory: (DownloadQueueItem) -> DownloadExecutor?,
    ) {
        DownloadNetwork.watch(context)
        if (DownloadNetwork.autoClean.value) {
            val app = context.applicationContext
            DownloadTasks.scope.launch { runCatching { NovelDownloadStore.pruneReadCache(app) } }
        }
        bindDirectory(
            File(context.applicationContext.filesDir, "downloads"),
            isCompleteOnDisk,
            executorFactory,
        ) { MangaXPreferencesConfig.mCopyName }
    }

    internal fun bindDirectory(
        root: File,
        isCompleteOnDisk: (DownloadQueueItem) -> Boolean,
        factory: (DownloadQueueItem) -> DownloadExecutor?,
        account: () -> String,
    ) {
        synchronized(lock) {
            directory = root
            completionCheck = isCompleteOnDisk
            executorFactory = factory
            switchAccount(account())
        }
    }

    private var directory: File? = null
    private var completionCheck: (DownloadQueueItem) -> Boolean = { false }
    private var activeFile: File? = null
    private var accountGeneration = 0L
    private var restoring: Job? = null

    /** 当前队列的账号代次；只暴露不透明计数，切换账号后递增，供批量动作防止串号。 */
    val generation: Long get() = synchronized(lock) { accountGeneration }

    internal fun switchAccount(account: String) {
        synchronized(lock) {
            val root = directory ?: return
            val file = File(root, queueFileName(account))
            if (file == activeFile) return
            val previous = writers.keys.toList()
            if (activeFile != null) {
                // 切换前封存旧快照。取消任务后清掉引用，迟到的回调无法写入新队列。
                persistLocked()
                jobs.clear()
                executors.clear()
                _items.value = emptyMap()
                _isPausedAll.value = false
                previous.forEach { it.cancel() }
            }
            activeFile = file
            store = null
            val epoch = ++accountGeneration
            val check = completionCheck
            restoring =
                DownloadTasks.scope.launch(persistIO) {
                    previous.joinAll()
                    restore(FileDownloadQueueStore(file), check, expectedGeneration = epoch)
                }
        }
    }

    internal fun restore(
        queueStore: DownloadQueueStore,
        isCompleteOnDisk: (DownloadQueueItem) -> Boolean = { false },
        executorFactory: ((DownloadQueueItem) -> DownloadExecutor?)? = null,
        expectedGeneration: Long? = null,
    ) {
        val persisted = queueStore.read()
        val completedKeys =
            persisted
                ?.items
                .orEmpty()
                .filter { runCatching { isCompleteOnDisk(it) }.getOrDefault(false) }
                .mapTo(hashSetOf()) { it.key }

        synchronized(lock) {
            if (expectedGeneration != null && expectedGeneration != accountGeneration) return
            this.store = queueStore
            if (executorFactory != null) {
                this.executorFactory = executorFactory
            }
            if (persisted == null) {
                if (_items.value.isNotEmpty() || _isPausedAll.value) persistLocked()
                return
            }
            if (_items.value.isEmpty() && persisted.isPausedAll) {
                _isPausedAll.value = true
            }
            val merged = LinkedHashMap<String, DownloadQueueItem>()
            val toLaunch = ArrayList<String>()
            for (saved in persisted.items.sortedBy { it.enqueuedAt }) {
                if (saved.key in completedKeys) continue
                if ((saved.kind to saved.bookKey) in deleting) continue
                if (saved.key in _items.value) continue
                if (saved.status == DownloadStatus.COMPLETED) continue

                val nextStatus =
                    when {
                        saved.status == DownloadStatus.FAILED -> DownloadStatus.FAILED
                        saved.status == DownloadStatus.PAUSED || _isPausedAll.value -> DownloadStatus.PAUSED
                        else -> {
                            if (resolveExecutorLocked(saved) != null) {
                                toLaunch.add(saved.key)
                                DownloadStatus.QUEUED
                            } else {
                                DownloadStatus.PAUSED
                            }
                        }
                    }
                merged[saved.key] =
                    saved.copy(
                        status = nextStatus,
                        error = if (nextStatus == DownloadStatus.FAILED) saved.error else null,
                    )
            }
            merged.putAll(_items.value)
            _items.value = merged
            persistLocked()
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    private fun resolveExecutorLocked(item: DownloadQueueItem): DownloadExecutor? {
        executors[item.key]?.let { return it }
        val built = executorFactory?.invoke(item) ?: return null
        executors[item.key] = built
        return built
    }

    private var progressJob: Job? = null
    private var queuedWrite: DownloadQueueStore? = null

    // 进度实时推给 UI，连续翻页下载最多每秒保存一次进度。状态变化立即提交。
    private fun scheduleProgressLocked() {
        if (store == null || progressJob != null) return
        progressJob =
            DownloadTasks.scope.launch(persistIO) {
                delay(1_000L)
                val timer = coroutineContext[Job]
                synchronized(lock) {
                    if (progressJob !== timer) return@synchronized
                    progressJob = null
                    persistLocked()
                }
            }
    }

    private fun persistLocked() {
        progressJob?.cancel()
        progressJob = null
        val target = store ?: return
        // 队列每次更新都替换整张 map。只捕获引用，排序与序列化留在 IO 线程。
        val rows = _items.value
        val paused = _isPausedAll.value
        if (queuedWrite === target) pendingPersistJob?.cancel()
        queuedWrite = target
        pendingPersistJob =
            DownloadTasks.scope.launch(persistIO) {
                val writer = coroutineContext[Job]
                synchronized(lock) {
                    if (pendingPersistJob === writer) queuedWrite = null
                }
                target.write(
                    PersistedDownloadQueue(
                        isPausedAll = paused,
                        items = rows.values.filter { it.status != DownloadStatus.COMPLETED }.sortedBy { it.enqueuedAt },
                    ),
                )
            }
    }

    internal suspend fun flushPersistenceForTest() {
        synchronized(lock) { restoring }?.join()
        synchronized(lock) {
            if (progressJob != null) persistLocked()
            pendingPersistJob
        }?.join()
    }

    internal fun resetForTest() {
        val toCancel: List<Job>
        val pending: Job?
        synchronized(lock) {
            toCancel = jobs.values.toList()
            jobs.clear()
            executors.clear()
            _items.value = emptyMap()
            _isPausedAll.value = false
            store = null
            networkWait = null
            executorFactory = null
            accountGeneration++
            restoring?.cancel()
            restoring = null
            activeFile = null
            directory = null
            completionCheck = { false }
            progressJob?.cancel()
            progressJob = null
            queuedWrite = null
            pending = pendingPersistJob
            pendingPersistJob = null
        }
        toCancel.forEach { it.cancel() }
        pending?.cancel()
    }

    /**
     * 将一个任务加入队列。
     *
     * 同一 key 只要已有任务（含等待网络、全局暂停、失败或已完成）就拒绝重复加入，
     * 保留原进度、时间与执行器且不重发持久化；恢复或重试只走显式入口。
     * 若处于「全部暂停」状态则先以 PAUSED 入列等待用户恢复。
     */
    fun enqueue(
        item: DownloadQueueItem,
        executor: suspend (report: (saved: Int, total: Int, fraction: Float?) -> Unit) -> String?,
    ): Boolean =
        synchronized(lock) {
            if ((item.kind to item.bookKey) in deleting) return@synchronized false
            if (item.key in _items.value) return@synchronized false
            executors[item.key] = executor
            val initialStatus = if (_isPausedAll.value) DownloadStatus.PAUSED else DownloadStatus.QUEUED
            _items.value = _items.value + (
                item.key to item.copy(status = initialStatus, error = null)
            )
            persistLocked()
            if (initialStatus == DownloadStatus.QUEUED) {
                launchWorkerLocked(item.key)
            }
            true
        }

    /** 暂停指定任务：先落成 PAUSED 状态再取消协程，确保取消异常不会被误判为失败。 */
    fun pause(key: String) {
        val jobToCancel: Job?
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.RUNNING) return
            _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED, waitFor = null))
            jobToCancel = jobs.remove(key)
            persistLocked()
        }
        jobToCancel?.cancel()
    }

    /** 恢复已暂停任务，依赖底层已落盘分片自动断点续传。 */
    fun resume(key: String) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.PAUSED || resolveExecutorLocked(current) == null) return
            _isPausedAll.value = false
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null)
            )
            persistLocked()
            launchWorkerLocked(key)
        }
    }

    /** 重试已失败任务，保留原任务上下文直接重新入列执行。 */
    fun retry(key: String) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.FAILED || resolveExecutorLocked(current) == null) return
            _isPausedAll.value = false
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null)
            )
            persistLocked()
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
                    updated[key] = item.copy(status = DownloadStatus.PAUSED, waitFor = null)
                    jobs.remove(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
            persistLocked()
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
                if (item.status == DownloadStatus.PAUSED && resolveExecutorLocked(item) != null) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            persistLocked()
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
                if (item.status == DownloadStatus.FAILED && resolveExecutorLocked(item) != null) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            persistLocked()
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    /**
     * 批量执行暂停、继续或重试失败。
     *
     * 选中项以 key + enqueuedAt 定位，调用方传入进入选择时读取的账号代次。
     * 动作只在锁内核对一次代次、更新一次队列并持久化一次；暂停的协程取消放到锁外，
     * 继续与重试复用现有执行器解析、网络等待和并发调度入口。
     * 返回实际改变的任务数，状态不符、执行器缺失或已被替换的选中项保持原样。
     */
    fun batchAction(
        action: DownloadBatchAction,
        selection: Map<String, Long>,
        expectedGeneration: Long,
    ): Int {
        val toCancel = mutableListOf<Job>()
        val changed =
            synchronized(lock) {
                // 锁内再次核对账号代次，避免切换账号后把旧选择作用到新队列。
                if (expectedGeneration != accountGeneration || selection.isEmpty()) return@synchronized 0
                var updated: MutableMap<String, DownloadQueueItem>? = null
                val toLaunch = mutableListOf<String>()
                var count = 0
                for ((key, enqueuedAt) in selection) {
                    val current = _items.value[key] ?: continue
                    if (current.enqueuedAt != enqueuedAt) continue
                    when (action) {
                        DownloadBatchAction.PAUSE -> {
                            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.RUNNING) continue
                            val target = updated ?: _items.value.toMutableMap().also { updated = it }
                            target[key] = current.copy(status = DownloadStatus.PAUSED, waitFor = null)
                            jobs.remove(key)?.let { toCancel.add(it) }
                            count++
                        }
                        // 继续与重试失败的目标状态一致，仅允许的源状态不同，合并后避免重复更新与入队逻辑。
                        DownloadBatchAction.RESUME, DownloadBatchAction.RETRY_FAILED -> {
                            val expectedStatus =
                                if (action == DownloadBatchAction.RESUME) DownloadStatus.PAUSED else DownloadStatus.FAILED
                            if (current.status != expectedStatus || resolveExecutorLocked(current) == null) continue
                            val target = updated ?: _items.value.toMutableMap().also { updated = it }
                            target[key] = current.copy(status = DownloadStatus.QUEUED, error = null)
                            toLaunch.add(key)
                            count++
                        }
                    }
                }
                val next = updated ?: return@synchronized 0
                if (action != DownloadBatchAction.PAUSE) _isPausedAll.value = false
                _items.value = next
                persistLocked()
                toLaunch.forEach { launchWorkerLocked(it) }
                count
            }
        toCancel.forEach { it.cancel() }
        return changed
    }

    /** 暂停并恢复单个作品下全部活动任务，给详情页/下载页的控制条复用。 */
    fun pauseByBook(
        kind: DownloadKind,
        bookKey: String,
    ) {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.RUNNING)
                ) {
                    updated[key] = item.copy(status = DownloadStatus.PAUSED, waitFor = null)
                    jobs.remove(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
            persistLocked()
        }
        toCancel.forEach { it.cancel() }
    }

    fun resumeByBook(
        kind: DownloadKind,
        bookKey: String,
    ) {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.PAUSED && resolveExecutorLocked(item) != null
                ) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            persistLocked()
            toLaunch.forEach { launchWorkerLocked(it) }
        }
    }

    fun retryFailedByBook(
        kind: DownloadKind,
        bookKey: String,
    ) {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            val toLaunch = mutableListOf<String>()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.FAILED && resolveExecutorLocked(item) != null
                ) {
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null)
                    toLaunch.add(key)
                }
            }
            _items.value = updated
            persistLocked()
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
            persistLocked()
        }
        jobToCancel?.cancel()
    }

    /** 清空已完成任务记录。 */
    fun clearCompleted() {
        synchronized(lock) {
            val completedKeys =
                _items.value.values
                    .filter { it.status == DownloadStatus.COMPLETED }
                    .map { it.key }
            if (completedKeys.isEmpty()) return
            _items.value = _items.value - completedKeys.toSet()
            completedKeys.forEach { executors.remove(it) }
            persistLocked()
        }
    }

    /** 删除整本缓存时同步清理对应作品的所有队列任务，避免队列里残留失效条目。 */
    fun clearByBook(
        kind: DownloadKind,
        bookKey: String,
    ) {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            val targetKeys =
                _items.value.values
                    .filter { it.kind == kind && it.bookKey == bookKey }
                    .map { it.key }
            if (targetKeys.isEmpty()) return
            _items.value = _items.value - targetKeys.toSet()
            targetKeys.forEach { key ->
                executors.remove(key)
                jobs.remove(key)?.let { toCancel.add(it) }
            }
            persistLocked()
        }
        toCancel.forEach { it.cancel() }
    }

    // 元数据下载也会创建作品目录，和章节写入一起纳入删除等待。
    fun writeMetadata(
        kind: DownloadKind,
        bookKey: String,
        block: suspend () -> Unit,
    ) {
        val book = kind to bookKey
        synchronized(lock) {
            if (book in deleting) return
            val job = DownloadTasks.scope.launch(start = CoroutineStart.LAZY) { block() }
            trackWriter(job, book)
            job.start()
        }
    }

    private fun trackWriter(
        job: Job,
        book: Pair<DownloadKind, String>,
    ) {
        writers[job] = book
        job.invokeOnCompletion { synchronized(lock) { writers.remove(job) } }
    }

    suspend fun deleteBook(
        kind: DownloadKind,
        bookKey: String,
        delete: () -> Boolean,
    ): Boolean {
        val book = kind to bookKey
        val active =
            synchronized(lock) {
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

    private var networkWait: DownloadWait? = null

    internal fun setNetworkWait(reason: DownloadWait?) {
        val cancelled = mutableListOf<Job>()
        synchronized(lock) {
            if (networkWait == reason) return
            networkWait = reason
            val restart = mutableListOf<String>()
            _items.value =
                _items.value.mapValues { (key, item) ->
                    when {
                        item.status != DownloadStatus.QUEUED && item.status != DownloadStatus.RUNNING -> item
                        reason != null -> {
                            jobs.remove(key)?.let { cancelled.add(it) }
                            item.copy(status = DownloadStatus.QUEUED, waitFor = reason)
                        }
                        item.waitFor != null -> {
                            restart.add(key)
                            item.copy(waitFor = null)
                        }
                        else -> item
                    }
                }
            persistLocked()
            restart.forEach { launchWorkerLocked(it) }
        }
        cancelled.forEach { it.cancel() }
    }

    fun allowMobileOnce(key: String) {
        synchronized(lock) {
            val item = _items.value[key] ?: return
            if (networkWait != DownloadWait.WIFI || item.waitFor != DownloadWait.WIFI || item.status != DownloadStatus.QUEUED) return
            launchWorkerLocked(key, allowMobile = true)
        }
    }

    private suspend fun failIfConnected(
        key: String,
        owner: Job,
        message: String,
    ) {
        // 连接可能在系统报告丢网前就已断开。先释放下载名额，留给网络回调、暂停或删除操作接管任务的时间。
        delay(NETWORK_SETTLE_MS)
        DownloadNetwork.refresh()
        synchronized(lock) {
            val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return
            if (current.status != DownloadStatus.RUNNING) return
            _items.value = _items.value + (key to current.copy(status = DownloadStatus.FAILED, error = message))
            persistLocked()
        }
    }

    private fun launchWorkerLocked(
        key: String,
        allowMobile: Boolean = false,
    ) {
        val item = _items.value[key] ?: return
        val book = item.kind to item.bookKey
        if (book in deleting) return
        val executor = resolveExecutorLocked(item) ?: return
        val blocked = networkWait?.takeUnless { allowMobile && it == DownloadWait.WIFI }
        if (item.waitFor != blocked) _items.value = _items.value + (key to item.copy(waitFor = blocked))
        if (blocked != null) return
        jobs.remove(key)?.cancel()
        // LAZY 启动保证 jobs[key] 在协程体 finally 运行前就已完成注册，杜绝并发覆盖误删
        val job =
            DownloadTasks.scope.launch(start = CoroutineStart.LAZY) {
                val owner = coroutineContext[Job]!!
                try {
                    val failure =
                        semaphore.withPermit {
                            // 继续或重试可能早于网络回调。锁外核对后，断网任务会失去执行权，保留在等待队列。
                            DownloadNetwork.refresh()
                            val active =
                                synchronized(lock) {
                                    val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized false
                                    if (current.status != DownloadStatus.QUEUED) return@synchronized false
                                    _items.value = _items.value + (
                                        key to
                                            current.copy(
                                                status = DownloadStatus.RUNNING,
                                                error = null,
                                                // 新一轮执行从零采样，旧速度与剩余时间不跨轮沿用。
                                                averageBytesPerSecond = null,
                                                estimatedRemainingSeconds = null,
                                            )
                                    )
                                    persistLocked()
                                    true
                                }
                            if (!active) return@launch

                            // 仅漫画任务携带采样器；小说按虚拟阶段推进，不参与速度与剩余时间估算。
                            val meter = if (item.kind == DownloadKind.COMIC) ComicDownloadMeter() else null
                            val report: (saved: Int, total: Int, fraction: Float?) -> Unit = { saved, total, fraction ->
                                val estimate = meter?.estimate(total, saved)
                                synchronized(lock) {
                                    val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                                    if (current.status == DownloadStatus.RUNNING) {
                                        val countChanged = saved != current.saved || total != current.total
                                        _items.value = _items.value + (
                                            key to
                                                current.copy(
                                                    saved = saved,
                                                    total = total,
                                                    fraction = fraction ?: current.fraction,
                                                    // 与进度同一次快照写入，不额外发布队列状态。
                                                    averageBytesPerSecond = estimate?.bytesPerSecond,
                                                    estimatedRemainingSeconds = estimate?.remainingSeconds,
                                                )
                                        )
                                        if (countChanged) {
                                            scheduleProgressLocked()
                                        }
                                    }
                                }
                            }
                            if (meter != null) {
                                withContext(meter) { executor(report) }
                            } else {
                                executor(report)
                            }
                        }
                    if (failure != null) {
                        failIfConnected(key, owner, failure)
                    } else {
                        synchronized(lock) {
                            val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                            if (current.status != DownloadStatus.RUNNING) return@synchronized
                            _items.value = _items.value + (
                                key to
                                    current.copy(
                                        status = DownloadStatus.COMPLETED,
                                        saved = if (current.total > 0) current.total else current.saved,
                                        fraction = 1f,
                                        error = null,
                                    )
                            )
                            executors.remove(key)
                            persistLocked()
                        }
                    }
                } catch (_: CancellationException) {
                    synchronized(lock) {
                        val current = _items.value[key]?.takeIf { jobs[key] === owner } ?: return@synchronized
                        if (current.status == DownloadStatus.RUNNING || current.status == DownloadStatus.QUEUED) {
                            _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED, waitFor = null))
                            persistLocked()
                        }
                    }
                } catch (throwable: Throwable) {
                    failIfConnected(key, owner, throwable.networkHint() ?: AppMessage.DOWNLOAD_FAILED())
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
