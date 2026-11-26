package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.R
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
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
    val downloader = remember { ComicDownloader(appContext) }
    val volumeJson = remember { kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true } }

    var volumes by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    var tabIndex by remember { mutableStateOf(0) }
    // key = volumeId
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshing by remember { mutableStateOf(false) }
    val queueItems by DownloadQueue.items.collectAsState()
    val bookQueue = remember(queueItems, pathword) {
        queueItems.values.filter { it.kind == DownloadKind.NOVEL && it.bookKey == pathword }
    }
    val completedIds = remember(bookQueue) {
        bookQueue.filter { it.status == DownloadStatus.COMPLETED }.map { it.itemId }.toSet()
    }
    val activeQueueCount = bookQueue.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
    val pausedQueueCount = bookQueue.count { it.status == DownloadStatus.PAUSED }
    val failedQueueCount = bookQueue.count { it.status == DownloadStatus.FAILED }

    // 一级标签只有「全部 / 已缓存」：小说下载单位是卷，没有像漫画那样的章节分段
    val tabs = listOf(
        stringResource(mangaR.string.mangax_all),
        stringResource(R.string.book_download_cached),
    )

    fun refreshDownloaded() {
        downloadedIds = volumes.mapNotNull { it.id?.takeIf { id -> NovelDownloadStore.isDownloaded(appContext, pathword, id) } }.toSet()
    }

    LaunchedEffect(completedIds) {
        if (completedIds.isEmpty()) return@LaunchedEffect
        refreshDownloaded()
        completedIds.forEach { selected[it] = false }
    }

    LaunchedEffect(vm) {
        refreshing = true
        vm.input(BookIntent.GetNovelChapter(pathword))
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetNovelChapter -> intent.mViewState
                    .doOnError { _, _ ->
                        refreshing = false
                        // 断网进入下载管理页时回退到本地已下载卷，让用户仍可直达阅读或删包释放空间
                        scope.launch {
                            val localVolumes = withContext(Dispatchers.IO) {
                                NovelDownloadStore.listBookVolumeMetas(
                                    context = appContext,
                                    pathword = pathword,
                                    includeReadCache = false,
                                ).mapNotNull { raw ->
                                    runCatching { volumeJson.decodeFromString(Volume.serializer(), raw) }.getOrNull()
                                }.sortedBy { it.sort }.map { vol ->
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
                                refreshDownloaded()
                                tabIndex = 1
                            } else {
                                toast(context.getString(mangaR.string.mangax_loading_error))
                            }
                        }
                    }
                    .doOnSuccess {
                        refreshing = false
                        volumes = intent.novelChapter?.mList.orEmpty()
                        refreshDownloaded()
                    }

                else -> Unit
            }
        }
    }

    fun enqueueVolumeDownload(volume: NovelChapterResult) {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return
        val repo = vm.repository
        val loadErrorText = context.getString(mangaR.string.mangax_loading_error)
        val key = DownloadQueue.novelKey(pathword, volumeId)
        DownloadQueue.enqueue(
            DownloadQueueItem(
                key = key,
                kind = DownloadKind.NOVEL,
                bookKey = pathword,
                bookName = name.ifBlank { pathword },
                itemId = volumeId,
                itemName = volume.name,
                status = DownloadStatus.QUEUED,
                total = 100,
            )
        ) { report ->
            report(0, 100, 0f)
            val catalogue = runCatching { repo.getNovelCatelogueByVolume(pathword, volumeId).toDataNullable() }.getOrNull()
            val catalogueVolume = catalogue?.mResults?.volume ?: return@enqueue loadErrorText
            val address = catalogueVolume.txtAddr.orEmpty()
            if (address.isBlank()) return@enqueue loadErrorText
            report(30, 100, 0.3f)
            val (text, reason) = downloader.fetchTextResult(address)
            if (text.isNullOrEmpty()) {
                return@enqueue reason.takeIf { it.isNotBlank() }?.take(60) ?: loadErrorText
            }
            report(90, 100, 0.9f)
            // meta 必须是阅读器能直接反序列化的 Volume（含各章行区间），
            // 否则离线打开时切不出章节，会报「加载失败」
            val meta = volumeJson.encodeToString(Volume.serializer(), catalogueVolume)
            NovelDownloadStore.writeBookInfo(appContext, pathword, name, null)
            val ok = NovelDownloadStore.save(
                context = appContext,
                pathword = pathword,
                volumeId = volumeId,
                text = text,
                meta = meta,
                // 用户主动下载：写下载标记，下载页才会把它当成「已缓存」
                markDownloaded = true,
            )
            if (ok) {
                report(100, 100, 1f)
                null
            } else {
                loadErrorText
            }
        }
    }

    fun deleteVolume(volume: NovelChapterResult) {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return
        DownloadQueue.cancel(DownloadQueue.novelKey(pathword, volumeId))
        NovelDownloadStore.delete(appContext, pathword, volumeId)
        selected[volumeId] = false
        refreshDownloaded()
        toast(context.getString(R.string.book_download_removed))
    }

    val visible = when (tabIndex) {
        1 -> volumes.filter { it.id in downloadedIds }
        else -> volumes
    }
    val selectable = visible.filter { it.id !in downloadedIds }
    val allSelected = selectable.isNotEmpty() && selectable.all { selected[it.id] == true }

    NovelDownloadScreen(
        title = stringResource(R.string.book_download_novel_title),
        tabIndex = tabIndex,
        tabLabels = tabs,
        selectAll = allSelected,
        onBack = onBack,
        onTabSelect = { tabIndex = it },
        onToggleSelectAll = {
            val target = !allSelected
            selectable.forEach { selected[it.id.orEmpty()] = target }
        },
        onDownload = {
            val target = visible.filter { it.id !in downloadedIds && selected[it.id] == true }
            if (target.isEmpty()) {
                toast(context.getString(R.string.book_download_none_selected))
                return@NovelDownloadScreen
            }
            toast(context.getString(R.string.book_download_started_count) + "（${target.size}）")
            target.forEach { enqueueVolumeDownload(it) }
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
                            item = NovelVolumeItem(
                                id = volumeId,
                                name = volume.name,
                                count = stringResource(R.string.book_download_volume_chapters, volume.count),
                                existing = volumeId in downloadedIds,
                                selected = selected[volumeId] == true,
                                queueItem = queueItems[queueKey],
                            ),
                            showDelete = tabIndex == 1,
                            onOpen = { if (volumeId in downloadedIds) onOpenVolume(pathword, volumeId, volume.name) },
                            onToggle = { selected[volumeId] = !(selected[volumeId] ?: false) },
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
private fun JSONString(raw: String): String =
    "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

