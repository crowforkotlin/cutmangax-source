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
import kotlin.math.roundToInt

typealias DownloadExecutor = suspend (report: (saved: Int, total: Int, fraction: Float?) -> Unit) -> String?

/** 小说正文读取阶段在队列进度中的起止百分比，供执行器与采样映射共用。 */
const val NOVEL_STAGE_START = 30
const val NOVEL_STAGE_END = 90
private const val PROGRESS_TOTAL = 100

/** 下载任务归属类型（漫画按话，轻小说按卷）。 */
@Serializable
enum class DownloadKind { COMIC, NOVEL }

/** 下载任务生命周期状态，用于队列 UI、按钮控制和断点重试。 */
@Serializable
enum class DownloadStatus { QUEUED, RUNNING, PAUSED, FAILED, COMPLETED }

/** 队列多选可执行的批量动作；移除会取消运行中任务但保留本机文件。 */
enum class DownloadBatchAction { PAUSE, RESUME, RETRY_FAILED, REMOVE }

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
    // 末尾追加默认值，旧版队列快照缺少该字段时仍按普通优先级恢复。
    val priority: Boolean = false,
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
    private const val NETWORK_RECOVERY_WINDOW_MS = 1_000L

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

    // 记录仅本次 WiFi 等待任务获准使用流量的身份，派发时按 key 与 enqueuedAt 消费。
    private val mobileAllowed = mutableMapOf<String, Long>()

    // 记录任务当前执行代次的归属；失败结算释放派发名额后仍据此拒绝旧任务回调。
    private val owners = mutableMapOf<String, Job>()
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
            cancelNetworkRecoveryLocked()
            val previous = writers.keys.toList()
            if (activeFile != null) {
                // 切换前封存旧快照。取消任务后清掉引用，迟到的回调无法写入新队列。
                persistLocked()
                jobs.clear()
                executors.clear()
                mobileAllowed.clear()
                owners.clear()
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
                        waitFor = if (nextStatus == DownloadStatus.QUEUED) networkWait else null,
                    )
            }
            merged.putAll(_items.value)
            _items.value = merged
            persistLocked()
            dispatchLocked()
        }
    }

    private fun resolveExecutorLocked(item: DownloadQueueItem): DownloadExecutor? {
        executors[item.key]?.let { return it }
        val built = executorFactory?.invoke(item) ?: return null
        executors[item.key] = built
        return built
    }

    // 任务引用可能只存在于失败结算归属中，统一移除并交给锁外取消。
    private fun detachJobLocked(key: String): Job? {
        val job = jobs.remove(key)
        val owner = owners.remove(key)
        return job ?: owner
    }

    // 单项取消与批量移除共用锁内清理，确保执行器、移动网络放行资格与作业归属同时移除。
    private fun discardTaskLocked(key: String): Job? {
        executors.remove(key)
        mobileAllowed.remove(key)
        return detachJobLocked(key)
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
            toCancel = (jobs.values + owners.values).distinct()
            jobs.clear()
            executors.clear()
            mobileAllowed.clear()
            owners.clear()
            _items.value = emptyMap()
            _isPausedAll.value = false
            store = null
            networkWait = null
            cancelNetworkRecoveryLocked()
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
            owners.remove(item.key)
            val initialStatus = if (_isPausedAll.value) DownloadStatus.PAUSED else DownloadStatus.QUEUED
            _items.value = _items.value + (
                item.key to
                    item.copy(
                        status = initialStatus,
                        error = null,
                        waitFor = if (initialStatus == DownloadStatus.QUEUED) networkWait else null,
                    )
            )
            persistLocked()
            if (initialStatus == DownloadStatus.QUEUED) {
                dispatchLocked()
            }
            true
        }

    /**
     * 调整仍在等待派发的任务优先级。
     *
     * 只接受同一 enqueuedAt 身份且状态为 QUEUED 的任务；运行中、暂停、失败或已被替换的任务不受影响。
     */
    fun setPriority(
        key: String,
        enqueuedAt: Long,
        priority: Boolean,
    ) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.enqueuedAt != enqueuedAt || current.status != DownloadStatus.QUEUED) return
            if (current.priority == priority) return
            _items.value = _items.value + (key to current.copy(priority = priority))
            persistLocked()
            dispatchLocked()
        }
    }

    /** 暂停指定任务：先落成 PAUSED 状态再取消协程，确保取消异常不会被误判为失败。 */
    fun pause(key: String) {
        val jobToCancel: Job?
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.RUNNING) return
            _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED, waitFor = null))
            mobileAllowed.remove(key)
            jobToCancel = detachJobLocked(key)
            persistLocked()
            dispatchLocked()
        }
        jobToCancel?.cancel()
    }

    /** 恢复已暂停任务，依赖底层已落盘分片自动断点续传。 */
    fun resume(key: String) {
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.PAUSED || resolveExecutorLocked(current) == null) return
            _isPausedAll.value = false
            mobileAllowed.remove(key)
            owners.remove(key)
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
            )
            persistLocked()
            dispatchLocked()
        }
    }

    /** 重试已失败任务，保留原任务上下文直接重新入列执行。 */
    fun retry(key: String) {
        var stale: Job? = null
        synchronized(lock) {
            val current = _items.value[key] ?: return
            if (current.status != DownloadStatus.FAILED || resolveExecutorLocked(current) == null) return
            _isPausedAll.value = false
            mobileAllowed.remove(key)
            _items.value = _items.value + (
                key to current.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
            )
            stale = detachJobLocked(key)
            persistLocked()
            dispatchLocked()
        }
        stale?.cancel()
    }

    /** 暂停所有等待中或执行中的任务。 */
    fun pauseAll() {
        val toCancel = mutableListOf<Job>()
        synchronized(lock) {
            _isPausedAll.value = true
            mobileAllowed.clear()
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.RUNNING) {
                    updated[key] = item.copy(status = DownloadStatus.PAUSED, waitFor = null)
                    detachJobLocked(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
        }
        toCancel.forEach { it.cancel() }
    }

    /** 恢复队列中所有处于暂停态且具备执行器的任务。 */
    fun resumeAll() {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.PAUSED && resolveExecutorLocked(item) != null) {
                    mobileAllowed.remove(key)
                    owners.remove(key)
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
        }
    }

    /** 一键重试队列内全部失败任务。 */
    fun retryAllFailed() {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.status == DownloadStatus.FAILED && resolveExecutorLocked(item) != null) {
                    mobileAllowed.remove(key)
                    owners.remove(key)
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
        }
    }

    /**
     * 批量执行暂停、移除、继续或重试失败。
     *
     * 选中项以 key + enqueuedAt 定位，调用方传入进入选择时读取的账号代次。
     * 动作只在锁内核对一次代次、更新一次队列并持久化一次；暂停与移除的协程取消放到锁外，
     * 移除只清理队列与执行归属，不删除本机已下载文件；
     * 继续与重试复用现有执行器解析、网络等待和并发调度入口。
     * 返回实际改变的任务数，状态不符、执行器缺失、已完成或已被替换的选中项保持原样。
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
                var count = 0
                for ((key, enqueuedAt) in selection) {
                    val current = _items.value[key] ?: continue
                    if (current.enqueuedAt != enqueuedAt) continue
                    when (action) {
                        DownloadBatchAction.PAUSE -> {
                            if (current.status != DownloadStatus.QUEUED && current.status != DownloadStatus.RUNNING) continue
                            val target = updated ?: _items.value.toMutableMap().also { updated = it }
                            target[key] = current.copy(status = DownloadStatus.PAUSED, waitFor = null)
                            mobileAllowed.remove(key)
                            detachJobLocked(key)?.let { toCancel.add(it) }
                            count++
                        }
                        // 继续与重试失败的目标状态一致，仅允许的源状态不同，合并后避免重复更新与入队逻辑。
                        DownloadBatchAction.RESUME, DownloadBatchAction.RETRY_FAILED -> {
                            val expectedStatus =
                                if (action == DownloadBatchAction.RESUME) DownloadStatus.PAUSED else DownloadStatus.FAILED
                            if (current.status != expectedStatus || resolveExecutorLocked(current) == null) continue
                            val target = updated ?: _items.value.toMutableMap().also { updated = it }
                            mobileAllowed.remove(key)
                            owners.remove(key)
                            target[key] =
                                current.copy(
                                    status = DownloadStatus.QUEUED,
                                    error = null,
                                    waitFor = networkWait,
                                )
                            count++
                        }
                        DownloadBatchAction.REMOVE -> {
                            // 已完成任务保留在队列供查看，只有未完成状态允许移除。
                            if (current.status == DownloadStatus.COMPLETED) continue
                            val target = updated ?: _items.value.toMutableMap().also { updated = it }
                            target.remove(key)
                            discardTaskLocked(key)?.let { toCancel.add(it) }
                            count++
                        }
                    }
                }
                val next = updated ?: return@synchronized 0
                // 只有继续与重试失败会解除全局暂停，移除与暂停不能改变原调度状态。
                if (action == DownloadBatchAction.RESUME || action == DownloadBatchAction.RETRY_FAILED) {
                    _isPausedAll.value = false
                }
                _items.value = next
                persistLocked()
                dispatchLocked()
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
                    mobileAllowed.remove(key)
                    detachJobLocked(key)?.let { toCancel.add(it) }
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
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
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.PAUSED && resolveExecutorLocked(item) != null
                ) {
                    mobileAllowed.remove(key)
                    owners.remove(key)
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
        }
    }

    fun retryFailedByBook(
        kind: DownloadKind,
        bookKey: String,
    ) {
        synchronized(lock) {
            _isPausedAll.value = false
            val updated = _items.value.toMutableMap()
            for ((key, item) in _items.value) {
                if (item.kind == kind && item.bookKey == bookKey &&
                    item.status == DownloadStatus.FAILED && resolveExecutorLocked(item) != null
                ) {
                    mobileAllowed.remove(key)
                    owners.remove(key)
                    updated[key] = item.copy(status = DownloadStatus.QUEUED, error = null, waitFor = networkWait)
                }
            }
            _items.value = updated
            persistLocked()
            dispatchLocked()
        }
    }

    /** 取消并移出单个任务。 */
    fun cancel(key: String) {
        val jobToCancel: Job?
        synchronized(lock) {
            _items.value = _items.value - key
            jobToCancel = discardTaskLocked(key)
            persistLocked()
            dispatchLocked()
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
            completedKeys.forEach {
                executors.remove(it)
                owners.remove(it)
            }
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
                mobileAllowed.remove(key)
                detachJobLocked(key)?.let { toCancel.add(it) }
            }
            persistLocked()
            dispatchLocked()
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

    // 网络恢复稳定窗口内只新增一个派发；定时回调按任务身份校验，失效后绝不操作新队列。
    private var networkRecoveryJob: Job? = null
    private var networkRecoveryDispatched = false

    private fun cancelNetworkRecoveryLocked() {
        networkRecoveryJob?.cancel()
        networkRecoveryJob = null
        networkRecoveryDispatched = false
    }

    private fun hasWaitingTasksLocked(): Boolean =
        _items.value.values.any { item ->
            item.status == DownloadStatus.QUEUED &&
                !jobs.containsKey(item.key) &&
                (item.kind to item.bookKey) !in deleting &&
                resolveExecutorLocked(item) != null
        }

    private fun startNetworkRecoveryLocked() {
        cancelNetworkRecoveryLocked()
        val timer =
            DownloadTasks.scope.launch(start = CoroutineStart.LAZY) {
                delay(NETWORK_RECOVERY_WINDOW_MS)
                val current = coroutineContext[Job]
                synchronized(lock) {
                    // 仅本窗口的定时任务能恢复并发，旧回调在其他状态变化后自动失效。
                    if (networkRecoveryJob !== current) return@synchronized
                    networkRecoveryJob = null
                    networkRecoveryDispatched = false
                    dispatchLocked()
                }
            }
        networkRecoveryJob = timer
        timer.start()
    }

    internal fun setNetworkWait(reason: DownloadWait?) {
        val cancelled = mutableListOf<Job>()
        synchronized(lock) {
            val previous = networkWait
            if (previous == reason) return
            networkWait = reason
            mobileAllowed.clear()
            if (reason != null) cancelNetworkRecoveryLocked()
            _items.value =
                _items.value.mapValues { (key, item) ->
                    when {
                        item.status != DownloadStatus.QUEUED && item.status != DownloadStatus.RUNNING -> item
                        reason != null -> {
                            detachJobLocked(key)?.let { cancelled.add(it) }
                            item.copy(status = DownloadStatus.QUEUED, waitFor = reason)
                        }
                        item.waitFor != null -> item.copy(waitFor = null)
                        else -> item
                    }
                }
            persistLocked()
            if (reason == null && previous != null && hasWaitingTasksLocked()) {
                // 仅非空网络等待恢复到可派发且确有等待任务时启用稳定窗口，空队列不节流后续入队。
                startNetworkRecoveryLocked()
            }
            dispatchLocked()
        }
        cancelled.forEach { it.cancel() }
    }

    fun allowMobileOnce(key: String) {
        synchronized(lock) {
            val item = _items.value[key] ?: return
            if (networkWait != DownloadWait.WIFI || item.waitFor != DownloadWait.WIFI || item.status != DownloadStatus.QUEUED) return
            // 放行资格按任务身份保留到真正进入 RUNNING，未获派发名额或尚未启动时不会丢失。
            mobileAllowed[key] = item.enqueuedAt
            _items.value = _items.value + (key to item.copy(waitFor = null))
            dispatchLocked()
        }
    }

    private suspend fun failIfConnected(
        key: String,
        owner: Job,
        message: String,
    ) {
        // 执行器已经结束，先释放派发名额让后续任务补位，同时保留本次执行归属等待网络确认。
        synchronized(lock) {
            if (jobs[key] === owner && owners[key] === owner) {
                jobs.remove(key)
                dispatchLocked()
            }
        }
        // 连接可能在系统报告丢网前就已断开。结算期间留给网络回调、暂停或删除操作接管任务。
        delay(NETWORK_SETTLE_MS)
        DownloadNetwork.refresh()
        synchronized(lock) {
            if (owners[key] !== owner) return
            val current = _items.value[key]
            if (current == null || current.status != DownloadStatus.RUNNING) {
                owners.remove(key)
                if (current?.status == DownloadStatus.QUEUED) dispatchLocked()
                return
            }
            _items.value = _items.value + (key to current.copy(status = DownloadStatus.FAILED, error = message))
            owners.remove(key)
            persistLocked()
            dispatchLocked()
        }
    }

    /**
     * 在锁内以一次快照发布任务进度与估算信息。
     *
     * [saved] 与 [total] 为空时保留当前阶段值，供正文长度未知时的采样只刷新速度；
     * 仅普通进度上报按计数变化合并持久化，高频采样不产生额外写盘。
     */
    private fun publishProgressLocked(
        key: String,
        owner: Job,
        enqueuedAt: Long,
        saved: Int?,
        total: Int?,
        fraction: Float?,
        averageBytesPerSecond: Long?,
        estimatedRemainingSeconds: Long?,
        schedulePersistence: Boolean,
    ) {
        val current =
            _items.value[key]?.takeIf {
                jobs[key] === owner && it.enqueuedAt == enqueuedAt
            } ?: return
        if (current.status != DownloadStatus.RUNNING) return
        val nextSaved = saved ?: current.saved
        val nextTotal = total ?: current.total
        val countChanged = nextSaved != current.saved || nextTotal != current.total
        _items.value =
            _items.value + (
                key to
                    current.copy(
                        saved = nextSaved,
                        total = nextTotal,
                        fraction = fraction ?: current.fraction,
                        // 速度与预计时间随同一次进度快照发布，避免界面读取到错位组合。
                        averageBytesPerSecond = averageBytesPerSecond,
                        estimatedRemainingSeconds = estimatedRemainingSeconds,
                    )
            )
        if (schedulePersistence && countChanged) {
            scheduleProgressLocked()
        }
    }

    /**
     * 在队列锁内按优先级与入队时间选择至多 MAX_CONCURRENCY 个任务派发。
     *
     * 已派发与运行中的任务共同占用名额且不撤销重启，无空位直接返回；
     * 有名额时单遍选出最优的至多两个任务，并列时保持队列 Map 的入队顺序。
     */
    private fun dispatchLocked() {
        val staleJobs = mutableListOf<Job>()
        for ((key, job) in jobs.entries.toList()) {
            val status = _items.value[key]?.status
            if (status != DownloadStatus.QUEUED && status != DownloadStatus.RUNNING && jobs[key] === job) {
                jobs.remove(key)
                if (owners[key] === job) owners.remove(key)
                staleJobs.add(job)
            }
        }
        staleJobs.forEach { it.cancel() }

        val remainingSlots = MAX_CONCURRENCY - jobs.size
        if (remainingSlots <= 0) return
        val recoveryWindow = networkRecoveryJob != null
        if (recoveryWindow && networkRecoveryDispatched) return
        // 恢复窗口只放行一个新派发，已在途任务继续运行，窗口结束后按原并发补位。
        val slots = if (recoveryWindow) 1 else remainingSlots

        val blocked = networkWait
        // 断网或仅 WiFi 且没有任何放行时不可能派发，直接返回避免扫描整张队列表。
        if (blocked != null && mobileAllowed.isEmpty()) return

        // 单遍维护最多 slots 个候选，优先级高者在前，其次入队时间早者；
        // 两者都相同则保留扫描顺序，即入队 Map 中的先后。
        val picked = ArrayList<DownloadQueueItem>(slots)
        for (item in _items.value.values) {
            if (item.status != DownloadStatus.QUEUED || jobs.containsKey(item.key)) continue
            if ((item.kind to item.bookKey) in deleting) continue
            if (blocked != null && mobileAllowed[item.key] != item.enqueuedAt) continue
            var index = picked.size
            for (position in picked.indices) {
                val current = picked[position]
                val better =
                    if (item.priority != current.priority) {
                        item.priority
                    } else {
                        item.enqueuedAt < current.enqueuedAt
                    }
                if (better) {
                    index = position
                    break
                }
            }
            if (index >= slots) continue
            // 仅对可能入选的任务解析执行器，缺失时跳过并继续比较后续任务。
            if (resolveExecutorLocked(item) == null) continue
            if (picked.size == slots) picked.removeAt(slots - 1)
            picked.add(index, item)
        }

        for (item in picked) {
            val current = _items.value[item.key] ?: continue
            if (current.status != DownloadStatus.QUEUED || jobs.containsKey(item.key)) continue
            if (current.waitFor != null) {
                _items.value = _items.value + (item.key to current.copy(waitFor = null))
            }
            // 派发前占用窗口名额，防止同步完成的回调重入时连续启动第二个任务。
            if (recoveryWindow) networkRecoveryDispatched = true
            launchWorkerLocked(item.key)
        }
    }

    private fun launchWorkerLocked(key: String) {
        val item = _items.value[key] ?: return
        if (item.status != DownloadStatus.QUEUED || jobs.containsKey(key)) return
        val book = item.kind to item.bookKey
        if (book in deleting) return
        val executor = resolveExecutorLocked(item) ?: return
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
                                    val current =
                                        _items.value[key]?.takeIf {
                                            jobs[key] === owner && it.enqueuedAt == item.enqueuedAt
                                        } ?: return@synchronized false
                                    if (current.status != DownloadStatus.QUEUED) return@synchronized false
                                    if (mobileAllowed[key] == current.enqueuedAt) mobileAllowed.remove(key)
                                    _items.value = _items.value + (
                                        key to
                                            current.copy(
                                                status = DownloadStatus.RUNNING,
                                                error = null,
                                                // 进入执行即不再展示网络等待提示。
                                                waitFor = null,
                                                // 新一轮执行从零采样，旧速度与剩余时间不跨轮沿用。
                                                averageBytesPerSecond = null,
                                                estimatedRemainingSeconds = null,
                                            )
                                    )
                                    persistLocked()
                                    true
                                }
                            if (!active) return@launch

                            // 漫画沿用原新页采样；小说在正文读取协程内携带字节速率采样器。
                            val comicMeter = if (item.kind == DownloadKind.COMIC) ComicDownloadMeter() else null
                            val novelMeter =
                                if (item.kind == DownloadKind.NOVEL) {
                                    NovelDownloadMeter { bytesPerSecond, remainingSeconds, fraction ->
                                        synchronized(lock) {
                                            if (fraction == null) {
                                                // 长度未知时保留阶段进度，仅刷新速率并清除无依据的预计时间。
                                                publishProgressLocked(
                                                    key = key,
                                                    owner = owner,
                                                    enqueuedAt = item.enqueuedAt,
                                                    saved = null,
                                                    total = null,
                                                    fraction = null,
                                                    averageBytesPerSecond = bytesPerSecond,
                                                    estimatedRemainingSeconds = null,
                                                    schedulePersistence = false,
                                                )
                                            } else {
                                                val ratio = fraction.coerceIn(0f, 1f)
                                                val percent =
                                                    NOVEL_STAGE_START +
                                                        ratio * (NOVEL_STAGE_END - NOVEL_STAGE_START)
                                                publishProgressLocked(
                                                    key = key,
                                                    owner = owner,
                                                    enqueuedAt = item.enqueuedAt,
                                                    saved =
                                                        percent
                                                            .roundToInt()
                                                            .coerceIn(NOVEL_STAGE_START, NOVEL_STAGE_END),
                                                    total = PROGRESS_TOTAL,
                                                    fraction = percent / PROGRESS_TOTAL,
                                                    averageBytesPerSecond = bytesPerSecond,
                                                    estimatedRemainingSeconds = remainingSeconds,
                                                    schedulePersistence = false,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    null
                                }
                            val report: (saved: Int, total: Int, fraction: Float?) -> Unit = { saved, total, fraction ->
                                val estimate = comicMeter?.estimate(total, saved)
                                synchronized(lock) {
                                    // 漫画估算随进度刷新；小说的普通阶段上报会清空采样速率。
                                    publishProgressLocked(
                                        key = key,
                                        owner = owner,
                                        enqueuedAt = item.enqueuedAt,
                                        saved = saved,
                                        total = total,
                                        fraction = fraction,
                                        averageBytesPerSecond = estimate?.bytesPerSecond,
                                        estimatedRemainingSeconds = estimate?.remainingSeconds,
                                        schedulePersistence = true,
                                    )
                                }
                            }
                            when {
                                comicMeter != null -> withContext(comicMeter) { executor(report) }
                                novelMeter != null -> withContext(novelMeter) { executor(report) }
                                else -> executor(report)
                            }
                        }
                    if (failure != null) {
                        failIfConnected(key, owner, failure)
                    } else {
                        synchronized(lock) {
                            val current =
                                _items.value[key]?.takeIf {
                                    jobs[key] === owner && it.enqueuedAt == item.enqueuedAt
                                } ?: return@synchronized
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
                            mobileAllowed.remove(key)
                            if (owners[key] === owner) owners.remove(key)
                            jobs.remove(key)
                            persistLocked()
                            dispatchLocked()
                        }
                    }
                } catch (_: CancellationException) {
                    synchronized(lock) {
                        val current =
                            _items.value[key]?.takeIf {
                                owners[key] === owner && it.enqueuedAt == item.enqueuedAt
                            }
                        if (current != null &&
                            (current.status == DownloadStatus.RUNNING || current.status == DownloadStatus.QUEUED)
                        ) {
                            _items.value = _items.value + (key to current.copy(status = DownloadStatus.PAUSED, waitFor = null))
                            mobileAllowed.remove(key)
                            owners.remove(key)
                            jobs.remove(key)
                            persistLocked()
                            dispatchLocked()
                        } else if (current != null && owners[key] === owner) {
                            owners.remove(key)
                        }
                    }
                } catch (throwable: Throwable) {
                    failIfConnected(key, owner, throwable.networkHint() ?: AppMessage.DOWNLOAD_FAILED())
                } finally {
                    synchronized(lock) {
                        val currentJob = coroutineContext[Job]
                        var released = false
                        if (jobs[key] === currentJob) {
                            jobs.remove(key)
                            released = true
                        }
                        if (owners[key] === currentJob) owners.remove(key)
                        if (released) dispatchLocked()
                    }
                }
            }
        jobs[key] = job
        owners[key] = job
        trackWriter(job, book)
        job.start()
    }
}
