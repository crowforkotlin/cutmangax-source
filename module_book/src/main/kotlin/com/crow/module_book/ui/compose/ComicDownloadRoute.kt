@file:Suppress("FunctionName")

package com.crow.module_book.ui.compose

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.animation.rememberTabTransition
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.helper.BookDownloadRunner
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 下载选章页的路由串与拼装工具。
 *
 * [PATTERN] 只用于建图，必须带 `{占位}` 段：只声明 navArgument 而不给占位段，
 * Navigation 建图时直接抛 IllegalArgumentException（启动即崩），所以拼真值一律走 [build]。
 */
object ComicDownloadRouteNav {
    const val BASE = "download/comic"

    const val PATTERN = "$BASE/{download}/{bookUuid}/{bookName}/{pathword}"

    /** 占位段名，建图时按同一份常量声明 navArgument，避免两处各写一个字面量 */
    const val ARG_DOWNLOAD = "download"
    const val ARG_BOOK_UUID = "bookUuid"
    const val ARG_BOOK_NAME = "bookName"
    const val ARG_PATH_WORD = "pathword"

    /**
     * 拼出下载选章页的目的地。
     *
     * [Download] 里带着整张分组表，拆不成几个标量参数；编成 JSON 再逐段 URL 编码。
     * 书名可能含 `/`、空格或中文，不编码会把一段拆成多段，路径段数与占位段数对不上，
     * Navigation 解码后 `bookName` 只剩前半截。
     */
    fun build(
        download: Download,
        bookUuid: String,
        bookName: String,
        pathword: String,
    ): String {
        val encodedDownload = Uri.encode(toJson(download))
        return "$BASE/$encodedDownload/${Uri.encode(bookUuid)}/${Uri.encode(bookName)}/${Uri.encode(pathword)}"
    }
}

/**
 * 下载选章页的 Compose Route。
 *
 * 列出当前分组的所有章节，每话一个勾选框，选中后交给 [ComicDownloader] 逐话下载；
 * 磁盘上已经下完的话会标记成已下载并跳过，再次进入就等于续传。
 *
 * 章节列表由本页面绘制（选择态与下载进度都挂在条目上），顶栏、分组 Tab、页码范围 Tab
 * 由 [ComicDownloadScreen] 绘制。返回、分组切换、全选、下载四个入口都在这里接成状态变更，
 * 导航只靠 [onBack] 上抛，Route 内不碰 NavController。
 */
@Composable
fun ComicDownloadRoute(
    downloadJson: String,
    bookUuid: String,
    bookName: String,
    pathword: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()
    val appContext = context.applicationContext

    // 路径段已由 Navigation 解码过一次，这里只解 JSON。解不出来说明参数损坏
    // （旧链接、手改的 route、序列化不兼容），退回上一页比留一个空白页面更接近事实。
    val download = remember(downloadJson) { downloadJson.toTypeEntity<Download>() }

    if (download == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val groups =
        remember(download) {
            download.mGroups.map { (key, group) -> ComicGroupTab(group.mPathWord.ifBlank { key }, group.mName) }
        }
    var groupIndex by remember(groups) { mutableIntStateOf(groups.indexOfFirst { it.pathWord == "default" }.coerceAtLeast(0)) }
    val group =
        groups
            .getOrNull(groupIndex)
            ?.pathWord
            .orEmpty()
            .ifBlank { "default" }
    val catalogs = remember(pathword, vm) { mutableMapOf<String, DownloadChapterCatalog>() }
    val catalog =
        catalogs.getOrPut(group) {
            DownloadChapterCatalog { offset, limit ->
                withContext(Dispatchers.IO) {
                    val resp = vm.getChapterOnce(pathword, group, offset, limit).toDataNullable()
                    check(resp != null && resp.mCode == 200)
                    val tree = ModelTreeCoercer.complete(resp.mResults)
                    checkNotNull(toTypeEntity<ComicChapterResp>(tree) ?: toTypeEntity<ComicChapterResp>(resp.mResults))
                }
            }
        }
    val selections = remember(bookUuid) { mutableStateMapOf<String, ChapterSelection>() }
    val selection = selections[group] ?: ChapterSelection()
    var downloaded by remember(bookUuid) { mutableStateOf<Set<String>?>(null) }
    var pageIndex by remember(catalog) { mutableIntStateOf(0) }
    var total by remember(catalog) { mutableIntStateOf(catalog.total) }
    val cachedLabel = stringResource(R.string.book_download_cached)
    val chapterTabs =
        remember(catalog, total, cachedLabel) {
            if (total == 0) return@remember emptyList()
            val size = DownloadChapterCatalog.PAGE_SIZE
            List(catalog.pageCount) { index ->
                "${index * size + 1}-${minOf((index + 1) * size, total)}"
            } + cachedLabel
        }
    val cachedView = total > 0 && pageIndex == chapterTabs.lastIndex
    var selectAllRequest by remember(catalog, pageIndex) { mutableIntStateOf(0) }
    var retry by remember(catalog) { mutableIntStateOf(0) }
    var visible by remember(catalog, pageIndex, selectAllRequest, retry) { mutableStateOf<List<ComicChapterResult>?>(null) }
    var failed by remember(catalog, pageIndex, selectAllRequest, retry) { mutableStateOf(false) }

    val queueItems by DownloadQueue.items.collectAsStateWithLifecycle()
    val bookQueue =
        remember(queueItems, bookUuid) {
            queueItems.values.filter { it.kind == DownloadKind.COMIC && it.bookKey == bookUuid }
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

    val existing = remember(downloaded, completedIds) { downloaded.orEmpty() + completedIds }
    val blockedIds = remember(existing, queueIds) { existing + queueIds }
    val selectedAll =
        catalog.complete && selection.ids.isNotEmpty() &&
            catalog.loadedChapters().all { it.uuid in blockedIds || it.uuid in selection.ids }

    LaunchedEffect(completedIds, queueIds) {
        if (completedIds.isNotEmpty()) {
            downloaded = downloaded?.plus(completedIds)
        }
        if (queueIds.isNotEmpty()) {
            selections.keys.toList().forEach { key ->
                selections[key]?.let { selections[key] = it.excluding(queueIds) }
            }
        }
    }

    // 切换分组或分段时取消旧请求，全选须等目录完整后再替换原有勾选。
    LaunchedEffect(catalog, pageIndex, selectAllRequest, retry) {
        try {
            if (downloaded == null) {
                downloaded =
                    withContext(Dispatchers.IO) {
                        ComicDownloadStore.downloadedChapters(appContext, bookUuid).toSet()
                    }
            }
            val all = if (cachedView || selectAllRequest > 0) catalog.all() else emptyList()
            val rows = if (cachedView) all else catalog.page(pageIndex)
            total = catalog.total
            if (selectAllRequest > 0) {
                // 队列快照可能晚于目录请求，取当前快照排除已有队列项，但不把它们并入已下载集合。
                val queuedNow =
                    DownloadQueue.items.value.values
                        .filter { it.kind == DownloadKind.COMIC && it.bookKey == bookUuid }
                        .mapTo(hashSetOf()) { it.itemId }
                selections[group] = ChapterSelection.all(catalog, downloaded.orEmpty() + completedIds + queuedNow)
            }
            visible = rows
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    /** 打开已缓存的一话：漫画阅读器支持 offline，直接从本地缓存读 */
    fun openChapter(item: ChapterItem) {
        val uuid = item.chapter.uuid.orEmpty()
        if (uuid.isEmpty()) return
        runCatching {
            context.startActivity<ComicActivity> {
                putExtra(
                    ComicActivity.INFO,
                    toJson(
                        ComicActivityInfo(
                            mTitle = bookName.ifBlank { item.chapter.name },
                            mSubTitle = item.chapter.name,
                            mPathword = pathword,
                            mComicUuid = bookUuid,
                            mChapterCurrentUuid = uuid,
                            mChapterNextUuid = "",
                            mChapterPrevUuid = "",
                        ),
                    ),
                )
            }
        }.onFailure {
            toast(context.getString(UiR.string.base_ui_open_error))
        }
    }

    /** 删除已下载的一话：只在「已缓存」视图里由删除按钮触发 */
    fun deleteChapter(item: ChapterItem) {
        val uuid = item.chapter.uuid.orEmpty()
        if (uuid.isEmpty()) return
        DownloadQueue.cancel(DownloadQueue.comicKey(bookUuid, uuid))
        downloaded = downloaded.orEmpty() - uuid
        scope.launch {
            withContext(Dispatchers.IO) {
                ComicDownloadStore.delete(appContext, bookUuid, uuid)
            }
            toast(context.getString(R.string.book_download_removed))
        }
    }

    fun startDownload() {
        // 磁盘已下载查询未完成时不能把空集合当成“未下载”，避免误重复入队。
        if (downloaded == null) return
        val selectedCount = selection.ids.size
        if (selectedCount == 0) {
            showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(0, 0))
            return
        }
        // 仅按磁盘已有过滤；队列重复交由逐项当前 key 判重与入队锁内最终判断。
        val chosen = selection.excluding(existing).inOrder(catalog)
        if (chosen.isEmpty()) {
            selections[group] = selection.excluding(existing)
            showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(selectedCount, 0))
            return
        }
        // 只捕获 repository 与 applicationContext，确保退出页面后 ViewModel 清理不影响后台队列续传
        val repo = vm.repository
        var added = 0
        chosen.forEach { chapter ->
            val uuid = chapter.uuid.orEmpty()
            if (uuid.isEmpty()) return@forEach
            val key = DownloadQueue.comicKey(bookUuid, uuid)
            // 已知重复先跳过，避免白建执行器；最终是否入队仍以锁内返回值为准。
            if (key in DownloadQueue.items.value) return@forEach
            val queueItem =
                DownloadQueueItem(
                    key = key,
                    kind = DownloadKind.COMIC,
                    bookKey = bookUuid,
                    bookName = bookName.ifBlank { pathword },
                    itemId = uuid,
                    itemName = chapter.name,
                    status = DownloadStatus.QUEUED,
                    total = chapter.size,
                    pathword = pathword,
                    group = chapter.groupPathWord.ifBlank { group },
                    chapterIndex = chapter.index,
                    previous = chapter.prev,
                    next = chapter.next,
                )
            val executor = BookDownloadRunner.createExecutor(appContext, repo, queueItem)
            if (DownloadQueue.enqueue(queueItem, executor)) added++
        }
        if (added > 0) {
            // 仅实际入队后补作品信息，避免重复请求；执行器缺信息时自身也会补齐。
            BookDownloadRunner.ensureComicBookInfo(appContext, repo, bookUuid, pathword)
        }
        showDownloadEnqueueFeedback(context, summarizeDownloadEnqueue(selectedCount, added))
        selections.remove(group)
    }

    MangaXTheme {
        ComicDownloadScreen(
            groups = groups,
            groupIndex = groupIndex,
            chapterTabs = chapterTabs,
            pageIndex = pageIndex,
            onPageSelect = { pageIndex = it },
            selectAll = selectedAll,
            actionsEnabled = visible != null,
            onBack = onBack,
            onGroupSelect = { groupIndex = it },
            onToggleSelectAll = {
                if (selectedAll) selections.remove(group) else selectAllRequest++
            },
            onDownload = { startDownload() },
            list = {
                // 分组 / 分段切换时整块章节滑入淡入：动画值由外层持有、所有行共用，
                // 列表本身不重建，所以既有动画又不会丢状态
                val transition = rememberTabTransition(groupIndex * 100 + pageIndex)
                Column(modifier = Modifier.fillMaxSize()) {
                    BookQueueControlBar(
                        activeCount = activeQueueCount,
                        pausedCount = pausedQueueCount,
                        failedCount = failedQueueCount,
                        onPauseAll = { DownloadQueue.pauseByBook(DownloadKind.COMIC, bookUuid) },
                        onResumeAll = { DownloadQueue.resumeByBook(DownloadKind.COMIC, bookUuid) },
                        onRetryFailed = { DownloadQueue.retryFailedByBook(DownloadKind.COMIC, bookUuid) },
                    )
                    val rows = visible
                    if (rows == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (failed) {
                                TextButton(onClick = { retry++ }) { Text(stringResource(UiR.string.base_ui_retry)) }
                            } else {
                                CircularProgressIndicator()
                            }
                        }
                        return@ComicDownloadScreen
                    }
                    val visibleItems = if (cachedView) rows.filter { it.uuid in existing } else rows
                    LazyColumn(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                    ) {
                        items(visibleItems, key = { it.uuid.orEmpty() }) { chapter ->
                            val uuid = chapter.uuid.orEmpty()
                            val item = ChapterItem(chapter, uuid in selection.ids, uuid in existing)
                            val queueKey = DownloadQueue.comicKey(bookUuid, uuid)
                            val queueItem = queueItems[queueKey]
                            Box(
                                modifier =
                                    Modifier
                                        .offset { IntOffset(transition.offsetX.roundToInt(), 0) }
                                        .alpha(transition.opacity),
                            ) {
                                ChapterRow(
                                    item = item,
                                    queueItem = queueItem,
                                    showDelete = cachedView,
                                    onToggle = {
                                        if (uuid !in blockedIds && queueKey !in DownloadQueue.items.value) {
                                            selections[group] = selection.toggle(uuid)
                                        }
                                    },
                                    onDelete = { deleteChapter(item) },
                                    onOpen = { openChapter(item) },
                                    onPause = { DownloadQueue.pause(queueKey) },
                                    onResume = { DownloadQueue.resume(queueKey) },
                                    onRetry = { DownloadQueue.retry(queueKey) },
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/** 一行章节：书名 + 状态文字 + 勾选框；已下载的章节不可选 */
@Composable
private fun ChapterRow(
    item: ChapterItem,
    queueItem: DownloadQueueItem?,
    showDelete: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
) {
    // 繁简转换是 native 调用，只能放进协程；转换失败时 convert 会退回原文，不需要额外兜底
    var name by remember(item.chapter.name) { mutableStateOf(item.chapter.name) }
    LaunchedEffect(item.chapter.name) {
        name = if (mChineseConvert) MangaXChineseConverter.convert(item.chapter.name) else item.chapter.name
    }
    val state =
        resolveDownloadItemState(
            queueItem = queueItem,
            existing = item.existing,
            selected = item.selected,
        )
    DownloadItemRow(
        title = name,
        subtitle =
            when (state) {
                DownloadItemState.Downloaded -> stringResource(R.string.book_download_ready)
                DownloadItemState.Queued -> queuedStatus(queueItem)
                is DownloadItemState.Downloading -> {
                    if (queueItem != null && queueItem.total > 0) {
                        "${queueItem.saved}/${queueItem.total}"
                    } else {
                        item.chapter.datetimeCreated.orEmpty()
                    }
                }
                is DownloadItemState.Paused -> stringResource(R.string.book_download_paused)
                is DownloadItemState.Failed -> stringResource(R.string.book_download_failed, state.reason)
                else -> item.chapter.datetimeCreated.orEmpty()
            },
        state = state,
        showDelete = showDelete,
        onToggle = onToggle,
        onOpen = onOpen,
        onDelete = onDelete,
        onPause = onPause,
        onResume = onResume,
        onRetry = onRetry,
    )
}

/**
 * 一行章节的数据。
 *
 * @param selected 用户勾选状态
 * @param existing 磁盘上已经有这一话：不可再选，重进页面时等于续传
 */
private data class ChapterItem(
    val chapter: ComicChapterResult,
    val selected: Boolean,
    val existing: Boolean = false,
)
