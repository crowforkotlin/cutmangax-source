package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.R
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.ui.helper.BookDownloadRunner
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.io.IOException
import com.crow.mangax.R as mangaR

/**
 * 小说下载页（Route）。
 *
 * 下载单位是「卷」：每卷对应一个 `volumeId`，正文是 CDN 上的一份 TXT。
 * 接口与存储在旧实现里都已经具备（`getCatalogueOnce` → `txtAddr` → `fetchTextResult`
 * → `NovelDownloadStore.save`），这里把它们组织成和漫画下载页同样的版式：
 * 顶栏（返回 + 全选 + 下载所选）、一行筛选标签、下面一列带勾选框的卷。
 *
 * 已下载的卷显示「删除」，点了就清掉该卷缓存。
 */
@Composable
fun NovelDownloadRoute(
    pathword: String,
    name: String,
    onBack: () -> Unit,
    /** 打开已缓存卷的阅读器（离线可读） */
    onOpenVolume: (pathword: String, volumeId: String, name: String) -> Unit,
) {
    val vm: BookViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appContext = context.applicationContext
    val volumeJson =
        remember {
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        }

    var volumes by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    var tabIndex by remember { mutableStateOf(0) }
    // key = volumeId
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var downloadedReady by remember { mutableStateOf(false) }
    var downloadedCheckToken by remember { mutableStateOf(0) }
    var handledCompletedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deletedVolumeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var completedDuringScan by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshing by remember { mutableStateOf(false) }
    val queueItems by DownloadQueue.items.collectAsStateWithLifecycle()
    val bookQueue =
        remember(queueItems, pathword) {
            queueItems.values.filter { it.kind == DownloadKind.NOVEL && it.bookKey == pathword }
        }
    val completedIds =
        remember(bookQueue) {
            bookQueue.filter { it.status == DownloadStatus.COMPLETED }.map { it.itemId }.toSet()
        }
    val queueIds =
        remember(bookQueue) {
            bookQueue.map { it.itemId }.toSet()
        }
    val activeQueueCount = bookQueue.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
    val pausedQueueCount = bookQueue.count { it.status == DownloadStatus.PAUSED }
    val failedQueueCount = bookQueue.count { it.status == DownloadStatus.FAILED }

    // 一级标签只有「全部 / 已缓存」：小说下载单位是卷，没有像漫画那样的章节分段
    val tabs =
        listOf(
            stringResource(mangaR.string.mangax_all),
            stringResource(R.string.book_download_cached),
        )

    fun refreshDownloaded(source: List<NovelChapterResult> = volumes) {
        val ids = source.mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }
        val token = downloadedCheckToken + 1
        downloadedCheckToken = token
        downloadedReady = false
        scope.launch {
            val found =
                withContext(Dispatchers.IO) {
                    ids.filter { id -> NovelDownloadStore.isDownloaded(appContext, pathword, id) }.toSet()
                }
            if (token == downloadedCheckToken) {
                // 合并扫描期间新完成的卷，避免较早发起的全量扫描覆盖完成结果
                downloadedIds = (found + completedDuringScan) - deletedVolumeIds
                // 扫描应用后清空暂存，避免过期完成记录影响后续状态
                completedDuringScan = emptySet()
                downloadedReady = true
            }
        }
    }

    LaunchedEffect(completedIds) {
        val newlyCompleted = completedIds - handledCompletedIds
        handledCompletedIds = completedIds
        val additions = newlyCompleted - deletedVolumeIds
        if (additions.isEmpty()) return@LaunchedEffect
        // 完成事件仅在落盘成功后发出，直接合入已下载集合并保留当前可勾选状态
        downloadedIds = downloadedIds + additions
        // 仅在扫描未完成时暂存，扫描应用后清空，避免旧结果覆盖刚完成的卷
        if (!downloadedReady) {
            completedDuringScan = completedDuringScan + additions
        }
    }

    LaunchedEffect(downloadedIds, queueIds, deletedVolumeIds) {
        val blocked = downloadedIds + queueIds + deletedVolumeIds
        if (blocked.isNotEmpty()) {
            blocked.forEach { selected.remove(it) }
        }
    }

    LaunchedEffect(vm) {
        refreshing = true
        vm.input(BookIntent.GetNovelChapter(pathword))
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetNovelChapter ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            refreshing = false
                            // 断网进入下载管理页时回退到本地已下载卷，让用户仍可直达阅读或删包释放空间
                            scope.launch {
                                val localVolumes =
                                    withContext(Dispatchers.IO) {
                                        NovelDownloadStore
                                            .listBookVolumeMetas(
                                                context = appContext,
                                                pathword = pathword,
                                                includeReadCache = false,
                                            ).mapNotNull { raw ->
                                                runCatching { volumeJson.decodeFromString(Volume.serializer(), raw) }.getOrNull()
                                            }.sortedBy { it.sort }
                                            .map { vol ->
                                                NovelChapterResult(
                                                    bookId = vol.bookId,
                                                    bookPathWord = vol.bookPathWord.ifBlank { pathword },
                                                    count = vol.count,
                                                    id = vol.id,
                                                    index = vol.index,
                                                    name = vol.name,
                                                    next = vol.next.orEmpty(),
                                                    prev = "",
                                                    sort = vol.sort,
                                                )
                                            }
                                    }
                                if (localVolumes.isNotEmpty()) {
                                    volumes = localVolumes
                                    refreshDownloaded(localVolumes)
                                    tabIndex = 1
                                } else {
                                    toast(context.getString(mangaR.string.mangax_loading_error))
                                }
                            }
                        }.doOnSuccess {
                            refreshing = false
                            val list = intent.novelChapter?.mList.orEmpty()
                            volumes = list
                            refreshDownloaded(list)
                        }

                else -> Unit
            }
        }
    }

    fun enqueueVolumeDownload(volume: NovelChapterResult): Boolean {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return false
        val key = DownloadQueue.novelKey(pathword, volumeId)
        // 已知重复先跳过，避免白建执行器；最终是否入队仍以锁内返回值为准。
        if (key in DownloadQueue.items.value) return false
        val repo = vm.repository
        val queueItem =
            DownloadQueueItem(
                key = key,
                kind = DownloadKind.NOVEL,
                bookKey = pathword,
                bookName = name.ifBlank { pathword },
                itemId = volumeId,
                itemName = volume.name,
                status = DownloadStatus.QUEUED,
                total = 100,
                pathword = pathword,
            )
        return DownloadQueue.enqueue(
            queueItem,
            BookDownloadRunner.createExecutor(appContext, repo, queueItem),
        )
    }

    fun deleteVolume(volume: NovelChapterResult) {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return
        DownloadQueue.cancel(DownloadQueue.novelKey(pathword, volumeId))
        selected[volumeId] = false
        // 删除前使旧扫描失效并记录正在删除的卷，防止较早扫描或完成事件重新标为已下载
        downloadedCheckToken += 1
        deletedVolumeIds = deletedVolumeIds + volumeId
        downloadedIds = downloadedIds - volumeId
        completedDuringScan = completedDuringScan - volumeId
        scope.launch {
            val deleted =
                try {
                    withContext(Dispatchers.IO) {
                        try {
                            NovelDownloadStore.delete(appContext, pathword, volumeId)
                        } catch (e: IOException) {
                            // 磁盘读写失败按删除失败处理
                            false
                        } catch (e: SecurityException) {
                            // 无存储权限按删除失败处理，取消等异常继续向上传递
                            false
                        }
                    }
                } finally {
                    // 删除结束即移出正在删除集合，避免长期累积并允许后续重新下载
                    deletedVolumeIds = deletedVolumeIds - volumeId
                }
            if (deleted) {
                // 删除成功保持已移除；仅当此前扫描被取消时补扫，避免无条件全书扫描
                if (!downloadedReady) refreshDownloaded()
                successFeedback(context.getString(R.string.book_download_removed))
            } else {
                // 删除失败按磁盘重新检查结果恢复状态，并提示失败原因
                refreshDownloaded()
                toast(context.getString(R.string.book_download_delete_failed, volume.name))
            }
        }
    }

    val visible =
        when (tabIndex) {
            1 -> volumes.filter { it.id in downloadedIds }
            else -> volumes
        }
    val blockedIds = remember(downloadedIds, queueIds, deletedVolumeIds) { downloadedIds + queueIds + deletedVolumeIds }
    val selectable = if (downloadedReady) visible.filter { it.id !in blockedIds } else emptyList()
    val allSelected = downloadedReady && selectable.isNotEmpty() && selectable.all { selected[it.id] == true }

    NovelDownloadScreen(
        title = stringResource(R.string.book_download_novel_title),
        tabIndex = tabIndex,
        tabLabels = tabs,
        selectAll = allSelected,
        onBack = onBack,
        onTabSelect = { tabIndex = it },
        onToggleSelectAll = {
            if (downloadedReady) {
                val target = !allSelected
                selectable.forEach { selected[it.id.orEmpty()] = target }
            }
        },
        onDownload = {
            // 磁盘已下载查询未完成时不能把空集合当成“未下载”，避免误重复入队。
            if (!downloadedReady) return@NovelDownloadScreen
            val selectedCount = visible.count { selected[it.id] == true }
            if (selectedCount == 0) {
                showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(0, 0))
                return@NovelDownloadScreen
            }
            // 仅按磁盘已下载与正在删除过滤；队列重复交由逐项当前 key 判重与入队锁内最终判断。
            val target = visible.filter { it.id !in downloadedIds && it.id !in deletedVolumeIds && selected[it.id] == true }
            if (target.isEmpty()) {
                showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(selectedCount, 0))
                return@NovelDownloadScreen
            }
            var added = 0
            target.forEach { volume ->
                if (enqueueVolumeDownload(volume)) added++
            }
            showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(selectedCount, added))
            target.forEach { selected[it.id.orEmpty()] = false }
        },
        list = {
            Column(modifier = Modifier.fillMaxSize()) {
                BookQueueControlBar(
                    activeCount = activeQueueCount,
                    pausedCount = pausedQueueCount,
                    failedCount = failedQueueCount,
                    onPauseAll = { DownloadQueue.pauseByBook(DownloadKind.NOVEL, pathword) },
                    onResumeAll = { DownloadQueue.resumeByBook(DownloadKind.NOVEL, pathword) },
                    onRetryFailed = { DownloadQueue.retryFailedByBook(DownloadKind.NOVEL, pathword) },
                )
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(visible, key = { it.id.orEmpty() }) { volume ->
                        val volumeId = volume.id.orEmpty()
                        val queueKey = DownloadQueue.novelKey(pathword, volumeId)
                        NovelVolumeRow(
                            item =
                                NovelVolumeItem(
                                    id = volumeId,
                                    name = volume.name,
                                    existing = volumeId in downloadedIds,
                                    selected = selected[volumeId] == true,
                                    queueItem = queueItems[queueKey],
                                ),
                            showDelete = tabIndex == 1,
                            onOpen = { if (volumeId in downloadedIds) onOpenVolume(pathword, volumeId, name) },
                            onToggle = {
                                if (downloadedReady && volumeId !in blockedIds && queueKey !in DownloadQueue.items.value) {
                                    selected[volumeId] = !(selected[volumeId] ?: false)
                                }
                            },
                            onDelete = { deleteVolume(volume) },
                            onPause = { DownloadQueue.pause(queueKey) },
                            onResume = { DownloadQueue.resume(queueKey) },
                            onRetry = { DownloadQueue.retry(queueKey) },
                        )
                    }
                }
            }
        },
    )
}

/** 拼 JSON 字面量用：只处理名称里可能出现的引号与反斜杠 */
private fun jsonString(raw: String): String = "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
