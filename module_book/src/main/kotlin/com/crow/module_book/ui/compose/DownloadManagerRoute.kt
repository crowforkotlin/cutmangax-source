@file:Suppress("FunctionName")

package com.crow.module_book.ui.compose

import android.content.Context
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadBatchAction
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadResidualScanner
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.DownloadWait
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.download.formatDownloadBytes
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.reader.chrome.ReaderSwitchRow
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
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

/** 短时批量合并窗口：把连续完成或删除事件并入同一次串行增量读取。 */
private const val REFRESH_BATCH_DELAY_MS = 80L

/** 两个文字按钮同行展示的基准可用宽度；系统字体放大时按比例抬高，低于阈值则移到标题下方。 */
private const val QUEUE_ACTIONS_INLINE_MIN_WIDTH_DP = 300f

/** 排队项增加优先图标后共有三个操作，需为图标和间距多留宽度，基准阈值相应提高。 */
private const val QUEUE_PRIORITY_ACTIONS_INLINE_MIN_WIDTH_DP = 360f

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
    val activity = context as? AppCompatActivity

    // 分栏是 0 = 漫画、1 = 小说、2 = 队列，与 [DownloadManagerScreen] 的 tab 下标同一套编号。
    // 用 rememberSaveable：进详情页再返回时目的地会被重新组合，普通 remember 会把分栏丢回漫画。
    var preferences by rememberSaveable { mutableStateOf(false) }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(DownloadSortOrder.DEFAULT) }
    // 漫画与小说各自保留普通浏览和搜索专用两套网格状态，均在动画容器外创建。
    // 普通网格不被搜索流程改写，退出搜索或从详情返回时仍能恢复原位置。
    val comicGrid = rememberLazyGridState()
    val comicSearchGrid = rememberLazyGridState()
    val novelGrid = rememberLazyGridState()
    val novelSearchGrid = rememberLazyGridState()
    val queueScroll = rememberLazyListState()
    var scanState by remember { mutableStateOf(DownloadScanState()) }
    var novelVersion by remember { mutableStateOf(0) }
    var comicCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var novelCache by remember { mutableStateOf<List<DownloadRow>>(emptyList()) }
    var comicTotalBytes by remember { mutableStateOf(0L) }
    var novelTotalBytes by remember { mutableStateOf(0L) }
    // 每次重组只读取一次扫描状态快照，分类空态与错误提示都从同一快照派生。
    val scan = scanState
    val comicEmptyAllowed = scan.comicEmptyAllowed
    val novelEmptyAllowed = scan.novelEmptyAllowed

    // 过滤排序只读内存快照；队列进度变化不会改变这些 key，避免无谓重排。
    val activeQuery = if (searching) query else ""
    val comicVisible =
        remember(comicCache, activeQuery, sortOrder) {
            filterAndSortDownloadRows(comicCache, activeQuery, sortOrder)
        }
    val novelVisible =
        remember(novelCache, activeQuery, sortOrder) {
            filterAndSortDownloadRows(novelCache, activeQuery, sortOrder)
        }

    val queueMap by DownloadQueue.items.collectAsStateWithLifecycle()
    val queueSummary = remember(queueMap) { summarizeDownloadQueue(queueMap.values) }
    val activeCount = queueSummary.active
    val pausedCount = queueSummary.paused
    val failedCount = queueSummary.failed
    val completed = queueSummary.completed
    val queueBadgeCount = activeCount + pausedCount + failedCount

    // 多选按 key + enqueuedAt 保存，不依赖列表位置；进度刷新时只更新队列快照，不重置选择。
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTasks by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var selectionGeneration by remember { mutableStateOf(0L) }
    // 移除确认冻结打开弹窗时的账号代次与 key+enqueuedAt 快照，后续队列刷新不改写待确认内容。
    var pendingRemove by remember { mutableStateOf<DownloadRemoveRequest?>(null) }
    val selectionGenerationValid = selectionMode && DownloadQueue.generation == selectionGeneration
    val activeSelection =
        remember(selectedTasks, queueMap, selectionGenerationValid) {
            if (selectionGenerationValid) {
                pruneDownloadSelection(selectedTasks, queueMap)
            } else {
                emptyMap<String, Long>()
            }
        }
    // 账号切换、退出多选或切页时立即隐藏确认框，避免旧快照落到新队列；状态清理由下方副作用收尾。
    val activeRemoveRequest =
        pendingRemove?.takeIf { selectionMode && tabIndex == 2 && selectionGenerationValid }

    fun clearSelection() {
        selectionMode = false
        selectedTasks = emptyMap()
        selectionGeneration = 0L
        pendingRemove = null
    }

    // 队列变化后把剔除结果同步回状态；无变化时 prune 返回原实例，避免进度刷新触发额外分配。
    LaunchedEffect(activeSelection) {
        if (activeSelection !== selectedTasks) selectedTasks = activeSelection
    }

    // 账号切换会递增队列代次；发现代次变化时立即退出选择，执行时还会在队列锁内复核。
    LaunchedEffect(selectionGenerationValid) {
        if (selectionMode && !selectionGenerationValid) clearSelection()
    }

    // 条件失效时清掉待确认快照，避免重新进入多选后旧弹窗复活。
    LaunchedEffect(selectionMode, tabIndex, selectionGenerationValid) {
        if (pendingRemove != null && (!selectionMode || tabIndex != 2 || !selectionGenerationValid)) {
            pendingRemove = null
        }
    }

    var hasSelectable = false
    var allSelectableSelected = false
    var canPauseSelected = false
    var canResumeSelected = false
    var canRetryFailedSelected = false
    if (selectionMode) {
        allSelectableSelected = true
        for (item in queueMap.values) {
            if (item.status == DownloadStatus.COMPLETED) continue
            hasSelectable = true
            val selected = activeSelection[item.key] == item.enqueuedAt
            if (!selected) allSelectableSelected = false
            if (selected) {
                when (item.status) {
                    DownloadStatus.QUEUED, DownloadStatus.RUNNING -> canPauseSelected = true
                    DownloadStatus.PAUSED -> canResumeSelected = true
                    DownloadStatus.FAILED -> canRetryFailedSelected = true
                    DownloadStatus.COMPLETED -> Unit
                }
            }
        }
        if (!hasSelectable) allSelectableSelected = false
    }

    fun enterSelection() {
        selectionGeneration = DownloadQueue.generation
        selectedTasks = emptyMap()
        selectionMode = true
    }

    fun toggleSelection(item: DownloadQueueItem) {
        if (item.status == DownloadStatus.COMPLETED) return
        val current = activeSelection
        selectedTasks =
            if (current[item.key] == item.enqueuedAt) {
                current - item.key
            } else {
                current + (item.key to item.enqueuedAt)
            }
    }

    fun toggleSelectAll() {
        if (!hasSelectable) return
        if (allSelectableSelected) {
            selectedTasks = emptyMap()
            return
        }
        val all = HashMap<String, Long>()
        for (item in queueMap.values) {
            if (item.status != DownloadStatus.COMPLETED) all[item.key] = item.enqueuedAt
        }
        selectedTasks = all
    }

    fun requestRemoveSelection() {
        if (!selectionMode || tabIndex != 2) return
        val generation = selectionGeneration
        if (!selectionGenerationValid || DownloadQueue.generation != generation) {
            clearSelection()
            return
        }
        // 打开确认前用最新队列复核快照，已完成、被替换或无效项不会进入弹窗。
        val snapshot = pruneDownloadSelection(selectedTasks, DownloadQueue.items.value)
        if (snapshot.isEmpty()) return
        pendingRemove = DownloadRemoveRequest(generation, LinkedHashMap(snapshot))
    }

    fun confirmRemoveSelection() {
        val request = pendingRemove ?: return
        // 先消费待确认请求，避免快速连点或重组导致同一批次重复执行。
        pendingRemove = null
        if (!selectionMode || tabIndex != 2) return
        val generation = request.generation
        // 账号代次在弹窗期间变化时直接放弃，不能把旧选择应用到新账号队列。
        if (DownloadQueue.generation != generation || selectionGeneration != generation) {
            clearSelection()
            return
        }
        // 按最新队列再过滤已完成、enqueuedAt 变化或已失效的项；锁内仍由 batchAction 复核。
        val snapshot = pruneDownloadSelection(request.selection, DownloadQueue.items.value)
        val removed =
            if (snapshot.isEmpty()) {
                0
            } else {
                DownloadQueue.batchAction(DownloadBatchAction.REMOVE, snapshot, generation)
            }
        val message =
            context.resources.getQuantityString(
                R.plurals.download_remove_result,
                removed,
                removed,
            )
        toast(message)
        clearSelection()
    }

    fun runBatchAction(action: DownloadBatchAction) {
        if (!selectionMode) return
        if (action == DownloadBatchAction.REMOVE) {
            requestRemoveSelection()
            return
        }
        val generation = selectionGeneration
        // 锁外先核对账号代次，队列内还会在锁内二次核对，避免切换账号后误操作新队列。
        if (DownloadQueue.generation != generation) {
            clearSelection()
            return
        }
        DownloadQueue.batchAction(action, activeSelection, generation)
        clearSelection()
    }

    // 确认删除后，同一目录只允许一个删除任务。
    var pendingDelete by remember { mutableStateOf<DownloadRow?>(null) }
    val deletingKeys = remember { mutableSetOf<String>() }

    /** 全扫与增量共用一条串行任务和待办集合，避免并发全扫与过期结果覆盖。 */
    val pendingRefresh = remember { DownloadRefreshPending() }
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    fun comicRow(
        appContext: Context,
        book: ComicDownloadStore.BookSummary,
    ): DownloadRow =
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
            totalBytes = book.totalBytes,
        )

    fun comicRows(appContext: Context): Pair<List<DownloadRow>, Long> {
        val list =
            ComicDownloadStore
                .listBookSummaries(appContext, strictSummary = true)
                .map { book -> comicRow(appContext, book) }
        return list to list.sumOf { it.totalBytes }
    }

    fun novelRow(
        appContext: Context,
        book: NovelDownloadStore.BookSummary,
    ): DownloadRow =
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
            totalBytes = book.mTotalBytes,
        )

    fun novelRows(appContext: Context): Pair<List<DownloadRow>, Long> {
        val list =
            NovelDownloadStore
                .listBookSummaries(appContext, strictSummary = true)
                .map { book -> novelRow(appContext, book) }
        return list to list.sumOf { it.totalBytes }
    }

    fun readUpdates(
        appContext: Context,
        targets: Set<DownloadRefreshTarget>,
    ): DownloadIncrementalUpdates =
        readIncrementalUpdates(
            targets = targets,
            readComic = { key -> ComicDownloadStore.readBookSummary(appContext, key) },
            readNovel = { key -> NovelDownloadStore.readBookSummary(appContext, key) },
        )

    fun ensureRefreshWorker() {
        if (refreshJob?.isActive == true) return
        val appContext = context.applicationContext
        refreshJob =
            scope.launch {
                while (true) {
                    if (pendingRefresh.isEmpty()) break
                    // 全扫立即执行；增量先等一个短窗口，把同一批事件合并后再读盘。
                    if (!pendingRefresh.hasFull()) delay(REFRESH_BATCH_DELAY_MS)
                    val batch = pendingRefresh.drain() ?: break
                    if (batch.full) {
                        val (comic, novel) =
                            withContext(Dispatchers.IO) {
                                readDownloadTarget { comicRows(appContext) } to
                                    readDownloadTarget { novelRows(appContext) }
                            }
                        comic.onSuccess { result ->
                            comicCache = result.first
                            comicTotalBytes = result.second
                        }
                        novel.onSuccess { result ->
                            novelTotalBytes = result.second
                            if (result.first != novelCache) {
                                novelCache = result.first
                                novelVersion++
                            }
                        }
                        scanState =
                            scanState.afterFullScan(
                                comicSuccess = comic.isSuccess,
                                novelSuccess = novel.isSuccess,
                            )
                    } else {
                        val updates =
                            withContext(Dispatchers.IO) {
                                readUpdates(appContext, batch.targets)
                            }
                        if (updates.comic.isNotEmpty()) {
                            val (rows, total) =
                                mergeComicRows(comicCache, updates.comic) { book ->
                                    comicRow(appContext, book)
                                }
                            comicCache = rows
                            comicTotalBytes = total
                        }
                        if (updates.novel.isNotEmpty()) {
                            val (rows, total) =
                                mergeNovelRows(novelCache, updates.novel) { book ->
                                    novelRow(appContext, book)
                                }
                            val novelChanged = rows != novelCache
                            novelTotalBytes = total
                            if (novelChanged) {
                                novelCache = rows
                                novelVersion++
                            }
                        }
                        scanState =
                            scanState.afterIncremental(
                                comicFailure = updates.comicFailed,
                                novelFailure = updates.novelFailed,
                            )
                    }
                }
            }
    }

    fun requestIncremental(targets: Collection<DownloadRefreshTarget>) {
        val valid = targets.filter { it.bookKey.isNotBlank() }
        if (valid.isEmpty()) return
        pendingRefresh.add(valid)
        ensureRefreshWorker()
    }

    /** 初次进入、ON_RESUME 与修复后走全扫；未开始的旧待办会被这次全扫覆盖。 */
    fun refresh() {
        pendingRefresh.requestFull()
        ensureRefreshWorker()
    }

    fun cancelRefresh() {
        refreshJob?.cancel()
        refreshJob = null
        pendingRefresh.clear()
    }

    /** 换词或进入搜索时同步重置两个搜索网格，不启动协程，避免每次输入都排队滚动。 */
    fun resetSearchGrids() {
        comicSearchGrid.requestScrollToItem(0)
        novelSearchGrid.requestScrollToItem(0)
    }

    /** 排序变化会重排漫画与小说的普通及搜索列表，受影响网格一并回到顶部。 */
    fun resetSortedGrids() {
        comicGrid.requestScrollToItem(0)
        comicSearchGrid.requestScrollToItem(0)
        novelGrid.requestScrollToItem(0)
        novelSearchGrid.requestScrollToItem(0)
    }

    /** 进入搜索：清空关键词并重置两个搜索网格，普通网格位置保持不变。 */
    fun enterSearch() {
        if (tabIndex == 2 || searching) return
        query = ""
        resetSearchGrids()
        searching = true
    }

    /** 退出搜索只清关键词并关闭搜索态，普通网格自身状态保留，无需手动恢复位置。 */
    fun exitSearch() {
        if (!searching) return
        searching = false
        query = ""
    }

    // 搜索状态下的系统返回优先退出搜索并回到普通列表，队列分栏不拦截返回。
    DisposableEffect(activity, searching, tabIndex) {
        val owner = activity
        if (owner == null || !searching || tabIndex == 2) {
            onDispose {}
        } else {
            val callback =
                object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() {
                        exitSearch()
                    }
                }
            owner.onBackPressedDispatcher.addCallback(owner, callback)
            onDispose { callback.remove() }
        }
    }

    // 队列多选时系统返回优先退出选择，不直接离开下载管理页。
    BackHandler(enabled = tabIndex == 2 && selectionMode) {
        clearSelection()
    }

    // 只在小说页补齐旧下载的元数据。依赖 novelVersion，漫画增量刷新不会重启本流程。
    if (preferences) DownloadPreferences(onRepaired = ::refresh, onDismiss = { preferences = false })

    LaunchedEffect(tabIndex == 1, novelVersion) {
        if (tabIndex != 1) return@LaunchedEffect
        val appContext = context.applicationContext
        val version = novelVersion
        for (row in novelCache.filter { it.needsMetadata }) {
            val pathword = row.pathword
            try {
                val response = withTimeout(12_000L) { vm.repository.getNovelInfo(pathword).first() }
                if (response.mCode != 200) continue
                val book = response.mResults.mNovel ?: continue
                if (version != novelVersion || tabIndex != 1) break
                if (row.deleteKey in deletingKeys) continue
                val saved =
                    withContext(Dispatchers.IO) {
                        NovelDownloadStore.writeBookInfo(appContext, pathword, book.mName, book.mCover)
                    }
                if (saved && version == novelVersion) {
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
        val target = row.refreshTarget()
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
                if (target != null) requestIncremental(listOf(target))
            } finally {
                deletingKeys.remove(key)
            }
        }
    }

    // 首次进入由生命周期触发扫描。完成数相同时也可能有新任务替换了旧任务。
    var previousCompleted by remember { mutableStateOf(completed) }
    LaunchedEffect(completed) {
        val targets = newCompletedTargets(queueMap.values, previousCompleted)
        previousCompleted = completed
        if (targets.isNotEmpty()) requestIncremental(targets)
    }

    // onResume 等价：从详情页返回、或有别的页面写入了新下载后回来，磁盘内容可能已经变了。
    // 手写 LifecycleEventObserver：module_book 的依赖清单里没有 lifecycle-runtime-compose，
    // LifecycleEventEffect 之类的 Compose 版生命周期 API 不可用。
    DisposableEffect(activity) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> refresh()
                    Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> cancelRefresh()
                    else -> Unit
                }
            }
        // 注册观察者会同步当前生命周期，已恢复的 Activity 会立即收到 ON_RESUME。
        if (activity == null) refresh() else activity.lifecycle.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            // 页面已销毁，扫描与补齐都没有接收者了；不取消会继续占用网络与磁盘
            cancelRefresh()
        }
    }

    val showScanError =
        when (tabIndex) {
            0 -> scan.comicFailed
            1 -> scan.novelFailed
            else -> false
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
        activeRemoveRequest?.let { request ->
            val count = request.selection.size
            AlertDialog(
                onDismissRequest = { pendingRemove = null },
                title = {
                    Text(pluralStringResource(R.plurals.download_remove_title, count, count))
                },
                text = {
                    Text(pluralStringResource(R.plurals.download_remove_message, count, count))
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemove = null }) {
                        Text(stringResource(R.string.book_download_cancel))
                    }
                },
                confirmButton = {
                    TextButton(onClick = ::confirmRemoveSelection) {
                        Text(
                            text = stringResource(R.string.download_remove_confirm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
        }
        DownloadManagerScreen(
            tab = tabIndex,
            isEmpty =
                when (tabIndex) {
                    0 -> comicEmptyAllowed && comicVisible.isEmpty()
                    1 -> novelEmptyAllowed && novelVisible.isEmpty()
                    else -> queueMap.isEmpty()
                },
            noMatches =
                when (tabIndex) {
                    0 ->
                        comicEmptyAllowed &&
                            activeQuery.isNotBlank() &&
                            comicCache.isNotEmpty() &&
                            comicVisible.isEmpty()
                    1 ->
                        novelEmptyAllowed &&
                            activeQuery.isNotBlank() &&
                            novelCache.isNotEmpty() &&
                            novelVisible.isEmpty()
                    else -> false
                },
            queueCount = queueBadgeCount,
            selectionMode = selectionMode,
            onEnterSelection = ::enterSelection,
            onExitSelection = ::clearSelection,
            searching = searching,
            query = query,
            sortOrder = sortOrder,
            onQueryChange = { value ->
                query = value
                resetSearchGrids()
            },
            onExitSearch = { exitSearch() },
            onSearch = { enterSearch() },
            onSortChange = { value ->
                if (value != sortOrder) {
                    sortOrder = value
                    resetSortedGrids()
                }
            },
            onBack = onBack,
            onTabChange = { nextTab ->
                if (nextTab != 2) clearSelection()
                tabIndex = nextTab
            },
            onSettings = { preferences = true },
            header = {
                if (showScanError) {
                    BrowseInlineError(
                        onRetry = ::refresh,
                        message = stringResource(R.string.download_refresh_failed),
                    )
                }
                if (tabIndex == 2) {
                    if (selectionMode) {
                        DownloadSelectionHeader(
                            selectedCount = activeSelection.size,
                            allSelected = allSelectableSelected,
                            hasSelectable = hasSelectable,
                            canPause = canPauseSelected,
                            canResume = canResumeSelected,
                            canRetryFailed = canRetryFailedSelected,
                            canRemove = activeSelection.isNotEmpty(),
                            onToggleSelectAll = ::toggleSelectAll,
                            onExit = ::clearSelection,
                            onAction = ::runBatchAction,
                        )
                    } else if (queueMap.isNotEmpty()) {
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
                        val queueList = remember(queueMap) { queueMap.values.sortedWith(downloadQueueComparator) }
                        LazyColumn(
                            state = queueScroll,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp12)),
                        ) {
                            lazyItems(queueList, key = { it.key }) { task ->
                                QueueTaskRow(
                                    item = task,
                                    onPriorityChange = { prioritized ->
                                        if (page == tabIndex &&
                                            tabIndex == 2 &&
                                            !selectionMode &&
                                            task.status == DownloadStatus.QUEUED
                                        ) {
                                            DownloadQueue.setPriority(task.key, task.enqueuedAt, prioritized)
                                        }
                                    },
                                    onPause = { if (page == tabIndex) DownloadQueue.pause(task.key) },
                                    onResume = { if (page == tabIndex) DownloadQueue.resume(task.key) },
                                    onRetry = { if (page == tabIndex) DownloadQueue.retry(task.key) },
                                    onCancel = { if (page == tabIndex) DownloadQueue.cancel(task.key) },
                                    selectionMode = selectionMode && tabIndex == 2,
                                    selected = activeSelection[task.key] == task.enqueuedAt,
                                    onToggleSelection = { if (page == tabIndex && tabIndex == 2) toggleSelection(task) },
                                )
                            }
                        }
                    } else {
                        // 列数按窗口宽度算：手机上挤成一条缝和把卡片拉成巨幅都是不能接受的
                        val rows = if (page == 0) comicVisible else novelVisible
                        // 页内按搜索态选用对应网格，普通与搜索互不覆盖滚动位置。
                        val gridState =
                            when (page) {
                                0 -> if (searching) comicSearchGrid else comicGrid
                                else -> if (searching) novelSearchGrid else novelGrid
                            }
                        LazyVerticalGrid(
                            state = gridState,
                            columns = rememberWorkGridCells(WorkView.Downloads.grid),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp),
                            verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                            horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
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
                                    grid = WorkView.Downloads.grid,
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

private val downloadQueueComparator =
    Comparator<DownloadQueueItem> { left, right ->
        compareDownloadQueueOrder(
            leftStatus = left.status,
            leftPriority = left.priority,
            leftEnqueuedAt = left.enqueuedAt,
            rightStatus = right.status,
            rightPriority = right.priority,
            rightEnqueuedAt = right.enqueuedAt,
        )
    }

private fun downloadQueueStatusRank(status: DownloadStatus): Int =
    when (status) {
        DownloadStatus.RUNNING -> 0
        DownloadStatus.QUEUED -> 1
        DownloadStatus.PAUSED -> 2
        DownloadStatus.FAILED -> 3
        DownloadStatus.COMPLETED -> 4
    }

/**
 * 比较两个队列任务的展示顺序。
 *
 * 先按状态分组；同组内仅 QUEUED 使用 priority 优先，优先级相同时按原入队时间。
 * 非 QUEUED 状态忽略 priority，避免运行、暂停或失败任务被重新排序。
 */
internal fun compareDownloadQueueOrder(
    leftStatus: DownloadStatus,
    leftPriority: Boolean,
    leftEnqueuedAt: Long,
    rightStatus: DownloadStatus,
    rightPriority: Boolean,
    rightEnqueuedAt: Long,
): Int {
    val statusOrder = downloadQueueStatusRank(leftStatus) - downloadQueueStatusRank(rightStatus)
    if (statusOrder != 0) return statusOrder
    if (leftStatus == DownloadStatus.QUEUED && leftPriority != rightPriority) {
        return if (leftPriority) -1 else 1
    }
    return leftEnqueuedAt.compareTo(rightEnqueuedAt)
}

/**
 * 判定队列任务的操作区是否需要移到标题下方独立成行。
 *
 * widthDp 取条目容器的可用宽度而非设备总宽，fontScale 为系统字体缩放；
 * 字体放大时标题与按钮同步变宽，所以阈值按字体比例抬高，小字体不降低基准阈值。
 * 两个文字按钮沿用 300dp 阈值，存在优先图标时改用 360dp 阈值；
 * 非有限或非正宽度按受限处理，非法字体缩放退回 1 倍，避免异常输入被误判为宽松。
 */
internal fun shouldStackQueueActions(
    widthDp: Float,
    fontScale: Float,
    hasPriorityAction: Boolean = false,
): Boolean {
    if (!widthDp.isFinite() || widthDp <= 0f) return true
    val safeFontScale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val minWidthDp =
        if (hasPriorityAction) {
            QUEUE_PRIORITY_ACTIONS_INLINE_MIN_WIDTH_DP
        } else {
            QUEUE_ACTIONS_INLINE_MIN_WIDTH_DP
        }
    return widthDp < minWidthDp * safeFontScale
}

/**
 * 队列任务行：标题与状态占主列，操作区按容器可用宽度决定同行紧凑还是独立成行。
 *
 * 选择模式下整行作为复选控件朗读，复选框只负责视觉呈现并清空自身语义，避免重复播报。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueTaskRow(
    item: DownloadQueueItem,
    onPriorityChange: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelection: () -> Unit = {},
) {
    val selectable = item.status != DownloadStatus.COMPLETED
    // 仅普通浏览、未完成的任务需要显示暂停/继续/重试与取消操作。
    val hasActions = !selectionMode && item.status != DownloadStatus.COMPLETED
    // 仅等待中的排队项在非多选时提供优先切换，不影响移动数据、选择与其他状态操作。
    val showPriorityToggle = !selectionMode && item.status == DownloadStatus.QUEUED
    val rowModifier =
        Modifier
            .fillMaxWidth()
            .then(
                if (selectionMode) {
                    Modifier.toggleable(
                        value = selectable && selected,
                        enabled = selectable,
                        role = Role.Checkbox,
                        onValueChange = { onToggleSelection() },
                    )
                } else {
                    Modifier
                },
            ).padding(vertical = 10.dp)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stacked =
            shouldStackQueueActions(
                widthDp = maxWidth.value,
                fontScale = LocalDensity.current.fontScale,
                hasPriorityAction = showPriorityToggle,
            )
        Column(
            modifier = rowModifier,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = selectable && selected,
                        onCheckedChange = null,
                        enabled = selectable,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.bookName} · ${item.itemName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasActions && !stacked) {
                    QueueTaskActions(
                        status = item.status,
                        priority = item.priority,
                        showPriorityToggle = showPriorityToggle,
                        onPriorityChange = onPriorityChange,
                        onPause = onPause,
                        onResume = onResume,
                        onRetry = onRetry,
                        onCancel = onCancel,
                    )
                }
            }
            if (hasActions && stacked) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QueueTaskActions(
                        status = item.status,
                        priority = item.priority,
                        showPriorityToggle = showPriorityToggle,
                        onPriorityChange = onPriorityChange,
                        onPause = onPause,
                        onResume = onResume,
                        onRetry = onRetry,
                        onCancel = onCancel,
                    )
                }
            }
            if (!selectionMode && item.status == DownloadStatus.QUEUED && item.waitFor == DownloadWait.WIFI) {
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
                val averageBytes = item.averageBytesPerSecond
                val remainingSeconds = item.estimatedRemainingSeconds
                if (item.status == DownloadStatus.RUNNING &&
                    item.total > item.saved &&
                    averageBytes != null && averageBytes > 0L
                ) {
                    // 小说未知内容长度时仍以 total=100 做阶段计数，不能按总长度区分；
                    // 仅用 remainingSeconds==null 判定未知长度并只展示速率，剩余为零时不伪造时间。
                    val rateText =
                        when {
                            remainingSeconds == null ->
                                stringResource(
                                    R.string.book_download_rate_only,
                                    formatDownloadBytes(averageBytes),
                                )
                            remainingSeconds > 0L ->
                                stringResource(
                                    R.string.book_download_rate,
                                    formatDownloadBytes(averageBytes),
                                    formatDownloadRemainingTime(remainingSeconds),
                                )
                            else -> null
                        }
                    if (rateText != null) {
                        Text(
                            text = rateText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** 操作按钮只有一份实现：同行与换行都在此处按状态直接渲染按钮分支，不创建额外集合或中间对象。 */
@Composable
private fun QueueTaskActions(
    status: DownloadStatus,
    priority: Boolean,
    showPriorityToggle: Boolean,
    onPriorityChange: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    if (showPriorityToggle && status == DownloadStatus.QUEUED) {
        val priorityStateDescription =
            stringResource(
                if (priority) {
                    R.string.book_download_priority_on
                } else {
                    R.string.book_download_priority_off
                },
            )
        IconToggleButton(
            checked = priority,
            onCheckedChange = onPriorityChange,
            modifier =
                Modifier
                    .size(48.dp)
                    .semantics { stateDescription = priorityStateDescription },
        ) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription =
                    stringResource(
                        if (priority) {
                            R.string.book_download_cancel_priority
                        } else {
                            R.string.book_download_priority
                        },
                    ),
                tint =
                    if (priority) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
    when (status) {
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
    if (status != DownloadStatus.COMPLETED) {
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.book_download_cancel))
        }
    }
}

@Composable
private fun formatDownloadRemainingTime(seconds: Long): String =
    when {
        seconds < 60L -> stringResource(R.string.book_download_eta_seconds, seconds)
        seconds < 3_600L ->
            stringResource(
                R.string.book_download_eta_minutes,
                (seconds / 60L).coerceAtLeast(1L),
            )
        else ->
            stringResource(
                R.string.book_download_eta_hours,
                (seconds / 3_600L).coerceAtLeast(1L),
            )
    }

/** 剔除已完成、已删除或已被新 enqueuedAt 替换的选择项；未变化时返回原映射避免重复分配。 */
internal fun pruneDownloadSelection(
    selected: Map<String, Long>,
    items: Map<String, DownloadQueueItem>,
): Map<String, Long> {
    if (selected.isEmpty()) return selected
    var pruned: MutableMap<String, Long>? = null
    for ((key, enqueuedAt) in selected) {
        val item = items[key]
        if (key.isNotBlank() &&
            item != null &&
            item.enqueuedAt == enqueuedAt &&
            item.status != DownloadStatus.COMPLETED
        ) {
            continue
        }
        val target = pruned ?: LinkedHashMap(selected).also { pruned = it }
        target.remove(key)
    }
    return pruned ?: selected
}

/** 移除确认使用的冻结快照：账号代次决定队列归属，key+enqueuedAt 唯一定位任务实例。 */
private data class DownloadRemoveRequest(
    val generation: Long,
    val selection: Map<String, Long>,
)

@Composable
private fun DownloadSelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    hasSelectable: Boolean,
    canPause: Boolean,
    canResume: Boolean,
    canRetryFailed: Boolean,
    canRemove: Boolean,
    onToggleSelectAll: () -> Unit,
    onExit: () -> Unit,
    onAction: (DownloadBatchAction) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(
                        horizontal = dimensionResource(baseR.dimen.base_dp10),
                        vertical = 4.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.download_selection_selected_count, selectedCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            TextButton(onClick = onToggleSelectAll, enabled = hasSelectable) {
                Text(
                    text =
                        stringResource(
                            if (allSelected) {
                                R.string.download_selection_deselect_all
                            } else {
                                R.string.download_selection_select_all
                            },
                        ),
                )
            }
            DownloadBatchActionMenu(
                canPause = canPause,
                canResume = canResume,
                canRetryFailed = canRetryFailed,
                canRemove = canRemove,
                onAction = onAction,
            )
            TextButton(onClick = onExit) {
                Text(stringResource(R.string.download_selection_exit))
            }
        }
    }
}

@Composable
private fun DownloadBatchActionMenu(
    canPause: Boolean,
    canResume: Boolean,
    canRetryFailed: Boolean,
    canRemove: Boolean,
    onAction: (DownloadBatchAction) -> Unit,
) {
    val hasAction = canPause || canResume || canRetryFailed || canRemove
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            enabled = hasAction,
        ) {
            Text(stringResource(R.string.download_selection_actions))
        }
        DropdownMenu(
            expanded = expanded && hasAction,
            onDismissRequest = { expanded = false },
        ) {
            if (canPause) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.download_selection_pause)) },
                    onClick = {
                        expanded = false
                        onAction(DownloadBatchAction.PAUSE)
                    },
                )
            }
            if (canResume) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.download_selection_resume)) },
                    onClick = {
                        expanded = false
                        onAction(DownloadBatchAction.RESUME)
                    },
                )
            }
            if (canRetryFailed) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.download_selection_retry_failed),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        expanded = false
                        onAction(DownloadBatchAction.RETRY_FAILED)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.download_remove_selected),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    expanded = false
                    onAction(DownloadBatchAction.REMOVE)
                },
                enabled = canRemove,
            )
        }
    }
}

/**
 * 一张卡片的数据。
 *
 * @param key 删除时定位存储用的键：漫画 `bookUuid`，小说 `pathword`。
 * @param isComic 条目自身的类型，避免切换分栏期间按新分栏解释旧卡片。
 * @param cover 封面 URL，取自详情缓存；为 null 时卡片显示占位色块。
 * @param subtitle 副标题；按作品聚合展示时一般为 null。
 * @param totalBytes 该作品当前占用的磁盘字节数，增量合并后据此重算总字节。
 */
internal data class DownloadRow(
    val key: String,
    val title: String,
    val cover: String?,
    val pathword: String,
    val isComic: Boolean,
    val subtitle: String? = null,
    val needsMetadata: Boolean = false,
    val totalBytes: Long = 0L,
) {
    val deleteKey: String get() = "$isComic:$key"
}

private fun DownloadRow.refreshTarget(): DownloadRefreshTarget? {
    val bookKey = if (isComic) key else pathword
    if (bookKey.isBlank()) return null
    return DownloadRefreshTarget(if (isComic) DownloadKind.COMIC else DownloadKind.NOVEL, bookKey)
}

internal data class DownloadRefreshTarget(
    val kind: DownloadKind,
    val bookKey: String,
)

internal fun DownloadQueueItem.refreshTarget(): DownloadRefreshTarget? {
    if (bookKey.isBlank()) return null
    val downloadKind = kind
    if (downloadKind != DownloadKind.COMIC && downloadKind != DownloadKind.NOVEL) return null
    return DownloadRefreshTarget(downloadKind, bookKey)
}

/** 只提取本次新完成的队列项，保持 key + enqueuedAt 的完成判定语义。 */
internal fun newCompletedTargets(
    items: Collection<DownloadQueueItem>,
    previous: Set<Pair<String, Long>>,
): Set<DownloadRefreshTarget> =
    items
        .asSequence()
        .filter { it.status == DownloadStatus.COMPLETED && (it.key to it.enqueuedAt) !in previous }
        .mapNotNull { it.refreshTarget() }
        .toSet()

internal data class DownloadRefreshBatch(
    val full: Boolean,
    val targets: Set<DownloadRefreshTarget>,
)

/**
 * 刷新待办：全扫标记与增量目标集合分开保存，目标按 kind + bookKey 去重。
 *
 * 全扫一旦开始，期间新增的目标仍留在集合里等下一轮；尚未开始的全扫则覆盖旧待办，
 * 因为它会在这些事件之后重新读取磁盘。
 */
internal class DownloadRefreshPending {
    private var fullScan = false
    private val targets = LinkedHashSet<DownloadRefreshTarget>()

    fun requestFull() {
        fullScan = true
        targets.clear()
    }

    fun add(items: Collection<DownloadRefreshTarget>) {
        items.forEach { if (it.bookKey.isNotBlank()) targets.add(it) }
    }

    fun hasFull(): Boolean = fullScan

    fun isEmpty(): Boolean = !fullScan && targets.isEmpty()

    fun clear() {
        fullScan = false
        targets.clear()
    }

    fun drain(): DownloadRefreshBatch? {
        if (!fullScan && targets.isEmpty()) return null
        if (fullScan) {
            fullScan = false
            targets.clear()
            return DownloadRefreshBatch(full = true, targets = emptySet())
        }
        val batch = DownloadRefreshBatch(full = false, targets = targets.toSet())
        targets.clear()
        return batch
    }
}

/** 按键合并更新；null 表示该作品已无有效内容需要移除，未出现的旧条目原样保留。 */
internal fun <T> mergeKeyed(
    existing: List<T>,
    updates: Map<String, T?>,
    keyOf: (T) -> String,
    compare: Comparator<T>? = null,
): List<T> {
    if (updates.isEmpty()) return existing
    val result = ArrayList<T>(existing.size + updates.size)
    val handled = HashSet<String>(updates.size)
    for (item in existing) {
        val key = keyOf(item)
        if (key in updates) {
            if (handled.add(key)) {
                updates[key]?.let { result.add(it) }
            }
        } else {
            result.add(item)
        }
    }
    var added = false
    for ((key, value) in updates) {
        if (key !in handled && value != null) {
            result.add(value)
            added = true
        }
    }
    // 新增项先统一追加再整体排序，避免逐条 indexOfFirst 插入退化为二次复杂度；
    // 小说无比较器时保持原有追加顺序不变。
    if (added && compare != null) result.sortWith(compare)
    return result
}

internal fun mergeComicRows(
    existing: List<DownloadRow>,
    updates: Map<String, ComicDownloadStore.BookSummary?>,
    toRow: (ComicDownloadStore.BookSummary) -> DownloadRow,
): Pair<List<DownloadRow>, Long> {
    val mapped = updates.mapValues { (_, summary) -> summary?.let(toRow) }
    val rows =
        mergeKeyed<DownloadRow>(
            existing = existing,
            updates = mapped,
            keyOf = { it.key },
            compare = compareBy<DownloadRow> { it.key },
        )
    return rows to rows.sumOf { it.totalBytes }
}

internal fun mergeNovelRows(
    existing: List<DownloadRow>,
    updates: Map<String, NovelDownloadStore.BookSummary?>,
    toRow: (NovelDownloadStore.BookSummary) -> DownloadRow,
): Pair<List<DownloadRow>, Long> {
    val mapped = updates.toSortedMap().mapValues { (_, summary) -> summary?.let(toRow) }
    val rows =
        mergeKeyed<DownloadRow>(
            existing = existing,
            updates = mapped,
            keyOf = { it.key },
        )
    return rows to rows.sumOf { it.totalBytes }
}

/** 读取异常与确认无下载内容分别保留，取消时结束整批读取。 */
internal fun <T> readDownloadTarget(read: () -> T): Result<T> =
    try {
        Result.success(read())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

internal data class DownloadIncrementalUpdates(
    val comic: Map<String, ComicDownloadStore.BookSummary?>,
    val novel: Map<String, NovelDownloadStore.BookSummary?>,
    val comicFailed: Boolean,
    val novelFailed: Boolean,
)

/** 按目标分别读取漫画与小说；单本失败只标记所属分类，成功返回 null 表示确认删除。 */
internal fun readIncrementalUpdates(
    targets: Set<DownloadRefreshTarget>,
    readComic: (String) -> ComicDownloadStore.BookSummary?,
    readNovel: (String) -> NovelDownloadStore.BookSummary?,
): DownloadIncrementalUpdates {
    val comic = LinkedHashMap<String, ComicDownloadStore.BookSummary?>()
    val novel = LinkedHashMap<String, NovelDownloadStore.BookSummary?>()
    var comicFailed = false
    var novelFailed = false
    for (target in targets) {
        if (target.bookKey.isBlank()) continue
        if (target.kind == DownloadKind.COMIC) {
            readDownloadTarget { readComic(target.bookKey) }
                .onSuccess { summary -> comic[summary?.bookUuid ?: target.bookKey] = summary }
                .onFailure { comicFailed = true }
        } else if (target.kind == DownloadKind.NOVEL) {
            readDownloadTarget { readNovel(target.bookKey) }
                .onSuccess { summary -> novel[summary?.mPathword ?: target.bookKey] = summary }
                .onFailure { novelFailed = true }
        }
    }
    return DownloadIncrementalUpdates(comic, novel, comicFailed, novelFailed)
}

/**
 * 漫画与小说各自的扫描状态：加载成功与读取异常分开记录。
 *
 * 读取异常只影响对应分类的错误提示，成功加载后才允许该分类展示空态；
 * 增量成功不清除未解决的错误，只有全扫成功才清除对应分类的异常。
 */
internal data class DownloadScanState(
    val comicLoaded: Boolean = false,
    val comicFailed: Boolean = false,
    val novelLoaded: Boolean = false,
    val novelFailed: Boolean = false,
) {
    val comicEmptyAllowed: Boolean get() = comicLoaded && !comicFailed
    val novelEmptyAllowed: Boolean get() = novelLoaded && !novelFailed

    fun afterFullScan(
        comicSuccess: Boolean,
        novelSuccess: Boolean,
    ): DownloadScanState =
        copy(
            comicLoaded = comicLoaded || comicSuccess,
            comicFailed = !comicSuccess,
            novelLoaded = novelLoaded || novelSuccess,
            novelFailed = !novelSuccess,
        )

    fun afterIncremental(
        comicFailure: Boolean,
        novelFailure: Boolean,
    ): DownloadScanState =
        copy(
            comicFailed = comicFailed || comicFailure,
            novelFailed = novelFailed || novelFailure,
        )
}

internal data class DownloadQueueSummary(
    val active: Int,
    val paused: Int,
    val failed: Int,
    val completed: Set<Pair<String, Long>>,
)

// 一次遍历同时计算角标与完成项，避免进度刷新时重复扫描队列。
internal fun summarizeDownloadQueue(items: Collection<DownloadQueueItem>): DownloadQueueSummary {
    var active = 0
    var paused = 0
    var failed = 0
    val completed = mutableSetOf<Pair<String, Long>>()
    for (item in items) {
        when (item.status) {
            DownloadStatus.QUEUED, DownloadStatus.RUNNING -> active++
            DownloadStatus.PAUSED -> paused++
            DownloadStatus.FAILED -> failed++
            DownloadStatus.COMPLETED -> completed.add(item.key to item.enqueuedAt)
        }
    }
    return DownloadQueueSummary(active, paused, failed, completed)
}

/** 仅运行中或排队中的下载会阻塞残留预览，其余状态不阻止只读扫描。 */
internal fun isActiveDownloadStatus(status: DownloadStatus): Boolean = status == DownloadStatus.RUNNING || status == DownloadStatus.QUEUED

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
                DownloadResidualPreview()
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

@Composable
private fun DownloadResidualPreview() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<DownloadResidualScanner.Report?>(null) }
    var checking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun preview() {
        if (checking) return
        // 重扫先清旧结果，避免旧残留统计与新状态混淆。
        report = null
        // 只在点击时读取一次队列快照，不订阅进度流，避免下载刷新触发高频重组。
        val active =
            DownloadQueue.items.value.values.any { item ->
                isActiveDownloadStatus(item.status)
            }
        if (active) {
            busy = true
            failed = false
            return
        }
        busy = false
        failed = false
        checking = true
        // 协程作用域随组合离开自动取消，无需手动持有任务。
        scope.launch {
            try {
                report =
                    withContext(Dispatchers.IO) {
                        DownloadResidualScanner.scan(context)
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                checking = false
            }
        }
    }

    TextButton(enabled = !checking, onClick = { preview() }) {
        Text(
            stringResource(
                if (checking) {
                    R.string.book_download_preview_checking
                } else {
                    R.string.book_download_preview_action
                },
            ),
        )
    }
    if (busy) {
        Text(
            text = stringResource(R.string.book_download_preview_busy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    report?.let { result ->
        Text(
            text = stringResource(R.string.book_download_preview_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text =
                stringResource(
                    R.string.book_download_preview_temp,
                    result.tempCount,
                    formatDownloadBytes(result.tempBytes),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text =
                stringResource(
                    R.string.book_download_preview_extra,
                    result.extraImageCount,
                    formatDownloadBytes(result.extraImageBytes),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (failed) {
        Text(
            text = stringResource(R.string.book_download_preview_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
