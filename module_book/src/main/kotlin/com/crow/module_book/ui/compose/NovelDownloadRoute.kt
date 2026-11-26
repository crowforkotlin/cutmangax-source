package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.fillMaxSize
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
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadTasks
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
    val progress = remember { mutableStateMapOf<String, Float>() }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshing by remember { mutableStateOf(false) }

    // 一级标签只有「全部 / 已缓存」：小说下载单位是卷，没有像漫画那样的章节分段
    val tabs = listOf(
        stringResource(mangaR.string.mangax_all),
        stringResource(R.string.book_download_cached),
    )

    fun refreshDownloaded() {
        downloadedIds = volumes.mapNotNull { it.id?.takeIf { id -> NovelDownloadStore.isDownloaded(appContext, pathword, id) } }.toSet()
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

    fun downloadVolume(volume: NovelChapterResult) {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return
        // 放进进程级域：离开页面后下载继续
        DownloadTasks.scope.launch(Dispatchers.Main) {
            progress[volumeId] = 0f
            val catalogue = runCatching { vm.getCatalogueOnce(pathword, volumeId).toDataNullable() }.getOrNull()
            val catalogueVolume = catalogue?.mResults?.volume
            val address = catalogueVolume?.txtAddr.orEmpty()
            if (address.isBlank()) {
                progress.remove(volumeId)
                toast(context.getString(mangaR.string.mangax_loading_error))
                return@launch
            }
            progress[volumeId] = 0.3f
            val (text, reason) = withContext(Dispatchers.IO) { downloader.fetchTextResult(address) }
            if (text.isNullOrEmpty()) {
                progress.remove(volumeId)
                toast(reason?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_loading_error))
                return@launch
            }
            progress[volumeId] = 0.9f
            // meta 必须是阅读器能直接反序列化的 Volume（含各章行区间），
            // 否则离线打开时切不出章节，会报「加载失败」
            val meta = catalogueVolume?.let { volumeJson.encodeToString(Volume.serializer(), it) }
                ?: return@launch
            val ok = withContext(Dispatchers.IO) {
                NovelDownloadStore.writeBookInfo(appContext, pathword, name, null)
                NovelDownloadStore.save(
                    context = appContext,
                    pathword = pathword,
                    volumeId = volumeId,
                    text = text,
                    meta = meta,
                    // 用户主动下载：写下载标记，下载页才会把它当成「已缓存」
                    markDownloaded = true,
                )
            }
            progress.remove(volumeId)
            if (ok) {
                selected[volumeId] = false
                refreshDownloaded()
                toast(context.getString(R.string.book_download_success))
            } else {
                toast(context.getString(mangaR.string.mangax_loading_error))
            }
        }
    }

    fun deleteVolume(volume: NovelChapterResult) {
        val volumeId = volume.id.orEmpty()
        if (volumeId.isEmpty()) return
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
            target.forEach { downloadVolume(it) }
        },
        list = {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(visible, key = { it.id.orEmpty() }) { volume ->
                    val volumeId = volume.id.orEmpty()
                    NovelVolumeRow(
                        item = NovelVolumeItem(
                            id = volumeId,
                            name = volume.name,
                            count = stringResource(R.string.book_download_volume_chapters, volume.count),
                            existing = volumeId in downloadedIds,
                            selected = selected[volumeId] == true,
                            progress = progress[volumeId],
                        ),
                        showDelete = tabIndex == 1,
                        onOpen = { if (volumeId in downloadedIds) onOpenVolume(pathword, volumeId, volume.name) },
                        onToggle = { selected[volumeId] = !(selected[volumeId] ?: false) },
                        onDelete = { deleteVolume(volume) },
                    )
                }
            }
        },
    )
}

/** 拼 JSON 字面量用：只处理名称里可能出现的引号与反斜杠 */
private fun JSONString(raw: String): String =
    "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

