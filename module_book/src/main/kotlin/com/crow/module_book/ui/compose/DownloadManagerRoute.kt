@file:Suppress("FunctionName")

package com.crow.module_book.ui.compose

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.DownloadWait
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.download.formatDownloadBytes
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.reader.chrome.ReaderSwitchRow
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.lazy.items as lazyItems
import com.crow.base.R as baseR

/**
 * 下载管理页的路由串。
 *
 * 抽屉入口直接往这个目的地跳，外壳按 route 字符串判断是否显示底栏，
 * 所以它必须和抽屉里的常量是同一个字面量，不能各写一份。
 */
const val BASE = "download"

/**
 * 下载管理页的 Compose Route：磁盘上已经存了什么。
 *
 * 版式与书架一致：顶部两个分栏切换类型，下方网格卡片。漫画一部作品一张卡片，
 * 小说一卷一张卡片。目录扫描与删除在 IO 线程执行，界面只接收扫描结果。
 *
 * 导航全部上抛：漫画详情与小说详情分别由外壳接到自己的目的地，Route 里不碰 NavController，
 * 这样 Route 本身不依赖外层用的是 Navigation、Activity 还是别的宿主。
 */
@Composable
fun DownloadManagerRoute(
    onBack: () -> Unit,
    /** 漫画详情：offlineOnly 为 true 时详情页只读本地缓存，不再发详情/章节/历史三次请求 */
    onComicInfo: (name: String, pathword: String, offlineOnly: Boolean) -> Unit,
    /** 小说详情：offlineOnly 为 true 时详情页只读本地详情与卷 meta 缓存，断网也可进详情与阅读器 */
    onNovelInfo: (name: String, pathword: String, offlineOnly: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()

    // 分栏是 0 = 漫画、1 = 小说、2 = 队列，与 [DownloadManagerScreen] 的 tab 下标同一套编号。
    // 用 rememberSaveable：进详情页再返回时目的地会被重新组合，普通 remember 会把分栏丢回漫画。
    var preferences by rememberSaveable { mutableStateOf(false) }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    // 每页的列表状态在动画容器外创建，退场结束后仍保留滚动位置。
    val comicGrid = rememberLazyGridState()
    val novelGrid = rememberLazyGridState()
    val queueScroll = rememberLazyListState()
    var scanVersion by remember { mutableStateOf(0) }
    var comicCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var novelCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var comicTotalBytes by remember { mutableStateOf(0L) }
    var novelTotalBytes by remember { mutableStateOf(0L) }

    val queueMap by DownloadQueue.items.collectAsStateWithLifecycle()
    val queueList =
        remember(queueMap) {
            queueMap.values.sortedWith(
                compareBy<DownloadQueueItem> {
                    when (it.status) {
                        DownloadStatus.RUNNING -> 0
                        DownloadStatus.QUEUED -> 1
                        DownloadStatus.PAUSED -> 2
                        DownloadStatus.FAILED -> 3
                        DownloadStatus.COMPLETED -> 4
                    }
                }.thenBy { it.enqueuedAt },
            )
        }
    val activeCount = queueList.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
    val pausedCount = queueList.count { it.status == DownloadStatus.PAUSED }
    val failedCount = queueList.count { it.status == DownloadStatus.FAILED }
    val completed = remember(queueMap) { completedDownloads(queueMap.values) }
    val queueBadgeCount = activeCount + pausedCount + failedCount

    // 确认删除后，同一目录只允许一个删除任务。
    var pendingDelete by remember { mutableStateOf<DownloadRow?>(null) }
    val deletingKeys = remember { mutableSetOf<String>() }

    /** 书目扫描与当前分栏无关，只有更新的扫描可以取代它。 */
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    fun comicRows(appContext: Context): Pair<List<DownloadRow>, Long> {
        val summaries = ComicDownloadStore.listBookSummaries(appContext)
        val total = summaries.sumOf { it.totalBytes }
        val list =
            summaries.map { book ->
                DownloadRow(
                    key = book.bookUuid,
                    title = book.name.orEmpty().ifBlank { book.bookUuid },
                    cover = book.cover,
                    pathword = book.pathWord.orEmpty(),
                    isComic = true,
                    subtitle =
                        appContext.getString(
                            R.string.book_download_comic_summary,
                            book.chapterCount,
                            formatDownloadBytes(book.totalBytes),
                        ),
                )
            }
        return list to total
    }

    fun novelRows(appContext: Context): Pair<List<DownloadRow>, Long> {
        val summaries = NovelDownloadStore.listBookSummaries(appContext)
        val total = summaries.sumOf { it.mTotalBytes }
        val list =
            summaries.map { book ->
                DownloadRow(
                    key = book.mPathword,
                    title = book.mBookName?.ifBlank { book.mPathword } ?: book.mPathword,
                    needsMetadata = book.mBookName.isNullOrBlank() || book.mCover.isNullOrBlank(),
                    cover = book.mCover,
                    pathword = book.mPathword,
                    isComic = false,
                    subtitle =
                        appContext.getString(
                            R.string.book_download_novel_summary,
                            book.mVolumeCount,
                            formatDownloadBytes(book.mTotalBytes),
                        ),
                )
            }
        return list to total
    }

    fun refresh() {
        val appContext = context.applicationContext
        refreshJob?.cancel()
        refreshJob =
            scope.launch {
                val (comicResult, novelResult) =
                    withContext(Dispatchers.IO) {
                        comicRows(appContext) to novelRows(appContext)
                    }
                val (comicList, comicBytes) = comicResult
                val (novelList, novelBytes) = novelResult
                comicCache = comicList
                novelCache = novelList
                comicTotalBytes = comicBytes
                novelTotalBytes = novelBytes

                scanVersion++
            }
    }

    // 只在小说页补齐旧下载的元数据。用首次扫描的结果，避免每本书都重扫整个目录。
    if (preferences) DownloadPreferences(onRepaired = ::refresh, onDismiss = { preferences = false })

    LaunchedEffect(tabIndex == 1, scanVersion) {
        if (tabIndex != 1) return@LaunchedEffect
        val appContext = context.applicationContext
        val version = scanVersion
        for (row in novelCache.filter { it.needsMetadata }) {
            val pathword = row.pathword
            try {
                val response = withTimeout(12_000L) { vm.repository.getNovelInfo(pathword).first() }
                if (response.mCode != 200) continue
                val book = response.mResults.mNovel ?: continue
                if (version != scanVersion || tabIndex != 1) break
                if (row.deleteKey in deletingKeys) continue
                val saved =
                    withContext(Dispatchers.IO) {
                        NovelDownloadStore.writeBookInfo(appContext, pathword, book.mName, book.mCover)
                    }
                if (saved && version == scanVersion) {
                    novelCache =
                        novelCache.map {
                            if (it.key != row.key) {
                                it
                            } else {
                                it.copy(
                                    title = book.mName,
                                    cover = book.mCover.takeIf { url -> url.isNotBlank() } ?: it.cover,
                                    needsMetadata = false,
                                )
                            }
                        }
                }
            } catch (_: TimeoutCancellationException) {
                // 单本超时不影响其余作品。
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 保留本地条目，下一次进入时可再次尝试。
            }
        }
    }

    /**
     * 打开详情页，与书架点卡片一致。
     *
     * 下载管理里的条目都是本地缓存，漫画和轻小说详情都带 offlineOnly：断网也能直接看详情和已缓存目录。
     */
    fun openDetail(row: DownloadRow) {
        if (row.pathword.isBlank()) {
            toast(context.getString(R.string.book_download_detail_unavailable))
            return
        }
        if (row.isComic) {
            onComicInfo(row.title, row.pathword, true)
        } else {
            onNovelInfo(row.title, row.pathword, true)
        }
    }

    /**
     * 删除一张卡片对应的全部缓存。
     *
     * 漫画和轻小说卡片均按作品聚合，删除时清空该作品本地全部缓存目录。
     */
    fun delete(row: DownloadRow) {
        val key = row.deleteKey
        if (!deletingKeys.add(key)) return
        val appContext = context.applicationContext
        scope.launch {
            try {
                val deleted =
                    withContext(Dispatchers.IO + NonCancellable) {
                        try {
                            if (row.isComic) {
                                DownloadQueue.deleteBook(DownloadKind.COMIC, row.key) {
                                    ComicDownloadStore.deleteBook(appContext, row.key)
                                }
                            } else {
                                DownloadQueue.deleteBook(DownloadKind.NOVEL, row.pathword) {
                                    NovelDownloadStore.deleteBook(appContext, row.pathword)
                                }
                            }
                        } catch (_: java.io.IOException) {
                            false
                        } catch (_: SecurityException) {
                            false
                        }
                    }
                val message = if (deleted) R.string.book_download_deleted else R.string.book_download_delete_failed
                toast(context.getString(message, row.title))
                refresh()
            } finally {
                deletingKeys.remove(key)
            }
        }
    }

    // 首次进入由生命周期触发扫描。完成数相同时也可能有新任务替换了旧任务。
    var previousCompleted by remember { mutableStateOf(completed) }
    LaunchedEffect(completed) {
        val added = completed.any { it !in previousCompleted }
        previousCompleted = completed
        if (added) refresh()
    }

    // onResume 等价：从详情页返回、或有别的页面写入了新下载后回来，磁盘内容可能已经变了。
    // 手写 LifecycleEventObserver：module_book 的依赖清单里没有 lifecycle-runtime-compose，
    // LifecycleEventEffect 之类的 Compose 版生命周期 API 不可用。
    val activity = context as? AppCompatActivity
    DisposableEffect(activity) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) refresh()
            }
        // 注册观察者会同步当前生命周期，已恢复的 Activity 会立即收到 ON_RESUME。
        if (activity == null) refresh() else activity.lifecycle.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            // 页面已销毁，扫描与补齐都没有接收者了；不取消会继续占用网络与磁盘
            refreshJob?.cancel()
            refreshJob = null
        }
    }

    MangaXTheme {
        pendingDelete?.let { row ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(stringResource(R.string.book_download_confirm_delete, row.title)) },
                text = { Text(stringResource(R.string.book_download_delete_description, row.subtitle.orEmpty())) },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text(stringResource(R.string.book_download_cancel))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDelete = null
                        delete(row)
                    }) {
                        Text(stringResource(R.string.book_download_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
            )
        }
        DownloadManagerScreen(
            tab = tabIndex,
            isEmpty =
                when (tabIndex) {
                    0 -> scanVersion > 0 && comicCache.isEmpty()
                    1 -> scanVersion > 0 && novelCache.isEmpty()
                    else -> queueList.isEmpty()
                },
            queueCount = queueBadgeCount,
            onBack = onBack,
            onTabChange = { tabIndex = it },
            onSettings = { preferences = true },
            header = {
                if (tabIndex == 2) {
                    if (queueList.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = dimensionResource(baseR.dimen.base_dp10),
                                            vertical = 4.dp,
                                        ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (activeCount > 0) {
                                    TextButton(onClick = { DownloadQueue.pauseAll() }) {
                                        Text(stringResource(R.string.book_download_pause_all))
                                    }
                                } else if (pausedCount > 0) {
                                    TextButton(onClick = { DownloadQueue.resumeAll() }) {
                                        Text(stringResource(R.string.book_download_resume_all))
                                    }
                                }
                                if (failedCount > 0) {
                                    TextButton(onClick = { DownloadQueue.retryAllFailed() }) {
                                        Text(
                                            text = stringResource(R.string.book_download_retry_failed),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                if (completed.isNotEmpty()) {
                                    TextButton(onClick = { DownloadQueue.clearCompleted() }) {
                                        Text(stringResource(R.string.book_download_clear_done))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = dimensionResource(baseR.dimen.base_dp12),
                                        vertical = 8.dp,
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.book_download_storage_summary,
                                            formatDownloadBytes(comicTotalBytes + novelTotalBytes),
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text =
                                        stringResource(
                                            R.string.book_download_storage_breakdown,
                                            formatDownloadBytes(comicTotalBytes),
                                            formatDownloadBytes(novelTotalBytes),
                                        ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (queueBadgeCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color =
                                        if (failedCount > 0) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                    modifier = Modifier.clickable { tabIndex = 2 },
                                ) {
                                    Text(
                                        text =
                                            stringResource(
                                                R.string.book_download_active_banner,
                                                activeCount + pausedCount,
                                                failedCount,
                                            ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color =
                                            if (failedCount > 0) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            list = {
                // 漫画 / 小说 / 队列三栏按左右滑动切换，方向随栏位下标
                TabSlideContent(selectedIndex = tabIndex, modifier = Modifier.fillMaxSize()) { page ->
                    if (page == 2) {
                        LazyColumn(
                            state = queueScroll,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp12)),
                        ) {
                            lazyItems(queueList, key = { it.key }) { task ->
                                QueueTaskRow(
                                    item = task,
                                    onPause = { if (page == tabIndex) DownloadQueue.pause(task.key) },
                                    onResume = { if (page == tabIndex) DownloadQueue.resume(task.key) },
                                    onRetry = { if (page == tabIndex) DownloadQueue.retry(task.key) },
                                    onCancel = { if (page == tabIndex) DownloadQueue.cancel(task.key) },
                                )
                            }
                        }
                    } else {
                        // 列数按窗口宽度算：手机上挤成一条缝和把卡片拉成巨幅都是不能接受的
                        val rows = if (page == 0) comicCache else novelCache
                        LazyVerticalGrid(
                            state = if (page == 0) comicGrid else novelGrid,
                            columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                        ) {
                            items(rows, key = { it.key }) { row ->
                                DownloadCard(
                                    state =
                                        DownloadCardUiState(
                                            title = row.title,
                                            subtitle = row.subtitle,
                                            cover = row.cover,
                                        ),
                                    onClick = { if (page == tabIndex) openDetail(row) },
                                    onLongClick = { if (page == tabIndex) pendingDelete = row },
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun QueueTaskRow(
    item: DownloadQueueItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.bookName} · ${item.itemName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val statusText =
                    when (item.status) {
                        DownloadStatus.QUEUED -> queuedStatus(item)
                        DownloadStatus.RUNNING ->
                            if (item.total > 0) {
                                "${item.saved}/${item.total}"
                            } else {
                                stringResource(R.string.book_download_started_count)
                            }
                        DownloadStatus.PAUSED -> stringResource(R.string.book_download_paused)
                        DownloadStatus.FAILED -> stringResource(R.string.book_download_failed, item.error.orEmpty())
                        DownloadStatus.COMPLETED -> stringResource(R.string.book_download_ready)
                    }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        if (item.status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (item.status) {
                DownloadStatus.QUEUED, DownloadStatus.RUNNING ->
                    TextButton(onClick = onPause) {
                        Text(stringResource(R.string.book_download_pause))
                    }
                DownloadStatus.PAUSED ->
                    TextButton(onClick = onResume) {
                        Text(stringResource(R.string.book_download_resume))
                    }
                DownloadStatus.FAILED ->
                    TextButton(onClick = onRetry) {
                        Text(
                            text = stringResource(R.string.book_download_retry),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                DownloadStatus.COMPLETED -> Unit
            }
            if (item.status != DownloadStatus.COMPLETED) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.book_download_cancel))
                }
            }
        }
        if (item.status == DownloadStatus.QUEUED && item.waitFor == DownloadWait.WIFI) {
            TextButton(onClick = { DownloadQueue.allowMobileOnce(item.key) }) {
                Text(stringResource(R.string.book_download_once))
            }
        }
        if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PAUSED) {
            val fraction = item.fraction
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (item.status == DownloadStatus.RUNNING) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * 一张卡片的数据。
 *
 * @param key 删除时定位存储用的键：漫画 `bookUuid`，小说 `pathword`。
 * @param isComic 条目自身的类型，避免切换分栏期间按新分栏解释旧卡片。
 * @param cover 封面 URL，取自详情缓存；为 null 时卡片显示占位色块。
 * @param subtitle 副标题；按作品聚合展示时一般为 null。
 */
private data class DownloadRow(
    val key: String,
    val title: String,
    val cover: String?,
    val pathword: String,
    val isComic: Boolean,
    val subtitle: String? = null,
    val needsMetadata: Boolean = false,
) {
    val deleteKey: String get() = "$isComic:$key"
}

internal fun completedDownloads(items: Collection<DownloadQueueItem>): Set<Pair<String, Long>> =
    items
        .asSequence()
        .filter { it.status == DownloadStatus.COMPLETED }
        .map { it.key to it.enqueuedAt }
        .toSet()

@Composable
private fun DownloadPreferences(
    onRepaired: () -> Unit,
    onDismiss: () -> Unit,
) {
    val wifi by DownloadNetwork.wifiOnly.collectAsStateWithLifecycle()
    val saver by DownloadNetwork.saveData.collectAsStateWithLifecycle()
    val clean by DownloadNetwork.autoClean.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.book_download_preferences)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ComicCacheCheck(onRepaired)
                ReaderSwitchRow(
                    stringResource(R.string.book_download_wifi_only),
                    stringResource(R.string.book_download_wifi_hint),
                    wifi,
                    DownloadNetwork::setWifiOnly,
                )
                ReaderSwitchRow(
                    stringResource(R.string.book_download_saver),
                    stringResource(R.string.book_download_saver_hint),
                    saver,
                    DownloadNetwork::setSaveData,
                )
                ReaderSwitchRow(
                    stringResource(R.string.book_download_clean),
                    stringResource(R.string.book_download_clean_hint),
                    clean,
                    DownloadNetwork::setAutoClean,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(baseR.string.base_action_close)) }
        },
    )
}

@Composable
private fun ComicCacheCheck(onRepaired: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var audit by remember { mutableStateOf<ComicDownloadStore.Audit?>(null) }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun check(page: ComicDownloadStore.DamagedPage? = null) {
        if (checking) return
        checking = true
        error = false
        scope.launch {
            try {
                if (page != null) {
                    if (!DownloadNetwork.canDownload() || !ComicDownloader(context).repairPage(page.file)) {
                        error = true
                        return@launch
                    }
                    onRepaired()
                }
                audit = withContext(Dispatchers.IO) { ComicDownloadStore.inspect(context) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                checking = false
            }
        }
    }

    TextButton(enabled = !checking, onClick = { check() }) {
        Text(stringResource(if (checking) R.string.book_checking_pages else R.string.book_check_pages))
    }
    audit?.let { report ->
        Text(
            stringResource(R.string.book_check_summary, report.pages, report.damaged, report.invalidManifests),
            style = MaterialTheme.typography.bodySmall,
        )
        report.repairable?.let { page ->
            Text(stringResource(R.string.book_check_target, page.chapter, page.page), style = MaterialTheme.typography.bodyMedium)
            TextButton(enabled = !checking, onClick = { check(page) }) {
                Text(stringResource(R.string.book_repair_page))
            }
        }
    }
    if (error) {
        Text(
            stringResource(if (DownloadNetwork.canDownload()) R.string.book_check_failed else R.string.book_repair_wait),
            color = MaterialTheme.colorScheme.error,
        )
    }
}
