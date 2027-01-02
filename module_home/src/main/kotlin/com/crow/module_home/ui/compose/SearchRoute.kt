package com.crow.module_home.ui.compose

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.application.networkHint
import com.crow.base.tools.extensions.baseMMKV
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.doOnError
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.BrowseInlineError
import com.crow.mangax.ui.compose.BrowseMessage
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.workGridCoverMaxWidth
import com.crow.mangax.ui.compose.card.workNames
import com.crow.mangax.ui.compose.loadingSkeletonItems
import com.crow.mangax.ui.compose.rememberLoadingGridState
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.search.SearchResult
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.ui.helper.SearchHistoryStore
import com.crow.module_home.ui.helper.SearchHistoryUndo
import com.crow.module_home.ui.helper.SearchHistoryUndoAction
import com.crow.module_home.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_anime.R as animeR

/** 搜索详情联动所选条目。 */
data class SearchResultSelection(
    val tab: Int,
    val pathword: String,
)

/** 搜索请求身份：账号、标签、已提交关键词、筛选类型完全一致才允许复用原分页对象。 */
internal data class SearchRequest(
    val account: String,
    val tab: Int,
    val keyword: String,
    val filter: String,
)

/** 同一关键词换筛选条件时仍能看到刚才操作的那一行。 */
internal fun SearchRequest.startsNewSearch(previous: SearchRequest?): Boolean =
    previous == null || account != previous.account || tab != previous.tab || keyword != previous.keyword

private fun searchSortKey(tab: Int): String = "home_search_sort_$tab"

private fun searchAscendingKey(tab: Int): String = "home_search_ascending_$tab"

private fun readSearchSort(tab: Int): Int = baseMMKV.getInt(searchSortKey(tab), 0).takeIf { it in SearchSort.entries.indices } ?: 0

internal enum class SearchSort {
    Relevance,
    Popular,
    Updated,
}

/** 保存已提交查询身份，保证从详情页返回或重建后仍能识别同条件重搜。 */
private val searchRequestSaver =
    listSaver<SearchRequest?, String>(
        save = { request ->
            if (request == null) {
                emptyList()
            } else {
                listOf(request.account, request.tab.toString(), request.keyword, request.filter)
            }
        },
        restore = { saved ->
            if (saved.size == 4) {
                val tab = saved[1].toIntOrNull()
                if (tab != null) {
                    SearchRequest(
                        account = saved[0],
                        tab = tab,
                        keyword = saved[2],
                        filter = saved[3],
                    )
                } else {
                    null
                }
            } else {
                null
            }
        },
    )

/** 同条件提交时对已有分页对象采取的动作。 */
internal enum class SearchSubmitAction {
    Ignore,
    Retry,
    Refresh,
    NewStream,
}

/**
 * 纯提交策略：不同条件或没有分页对象时新建流；同条件加载中忽略、refresh 失败 retry，
 * 其余走 refresh 保留锚点。
 */
internal fun decideSearchSubmit(
    submitted: SearchRequest?,
    request: SearchRequest,
    hasPagingItems: Boolean,
    refreshLoading: Boolean,
    refreshFailed: Boolean,
): SearchSubmitAction =
    when {
        !hasPagingItems || submitted != request -> SearchSubmitAction.NewStream
        refreshLoading -> SearchSubmitAction.Ignore
        refreshFailed -> SearchSubmitAction.Retry
        else -> SearchSubmitAction.Refresh
    }

/** 同一查询身份（含账号）在 800ms 内重复提交才节流，切换账号或改词立即放行。 */
internal fun shouldThrottleSearch(
    lastSubmitted: SearchRequest?,
    request: SearchRequest,
    lastSubmitAt: Long,
    now: Long,
): Boolean = lastSubmitted == request && now - lastSubmitAt <= 800L

/** 分页列表的展示状态：首屏加载/错误、已有内容时刷新失败提示与细进度。 */
internal data class SearchPagingUiState(
    val firstLoading: Boolean,
    val firstError: Boolean,
    val refreshErrorWithContent: Boolean,
    val refreshingWithContent: Boolean,
)

internal fun resolveSearchPagingUiState(
    itemCount: Int,
    refreshLoading: Boolean,
    refreshFailed: Boolean,
): SearchPagingUiState {
    val hasContent = itemCount > 0
    return SearchPagingUiState(
        firstLoading = refreshLoading && !hasContent,
        firstError = refreshFailed && !hasContent,
        refreshErrorWithContent = refreshFailed && hasContent,
        refreshingWithContent = refreshLoading && hasContent,
    )
}

/**
 * 成功空结果只依据分页真实状态判定：refresh 已结束且未失败、append 已到末页且没有条目。
 * 不依赖中间观察状态，快速返回或切标签错过加载帧仍能提示，初始帧与失败响应不会误报。
 */
internal fun shouldShowEmptyResult(
    itemCount: Int,
    refresh: LoadState,
    append: LoadState,
): Boolean =
    itemCount == 0 &&
        refresh is LoadState.NotLoading &&
        append is LoadState.NotLoading &&
        append.endOfPaginationReached

/**
 * 搜索目的地：漫画与轻小说共用一个路由，内部用标签页切换。
 *
 * 两个旧 Fragment 只差筛选芯片数量与结果模型，收敛成一份关键词、一份筛选、一份提示文案，
 * 切标签互不覆盖。
 *
 * 两条分页流与两份滚动状态都记在本函数里，不放进各自的列表宿主：列表宿主会随标签页
 * 进出组合，把 `collectAsLazyPagingItems` 写在里面，每次切回来都要重新收集一遍、
 * 从第一页重新要数据（封面闪一下、列表回顶）。分页流对象换了才说明换了查询，
 * 那时才重新开始；切标签不换对象，已加载的页与滚动位置都留着。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchRoute(
    initialTab: Int = 0,
    historyAccount: String,
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onAnimeInfo: (name: String, pathword: String) -> Unit = { _, _ -> },
    selectedResult: SearchResultSelection? = null,
    onResetSelection: () -> Unit = {},
) {
    val vm: HomeViewModel = koinViewModel()
    // 番剧搜索在番剧模块自己的 ViewModel 上（mSearchPageFlow），三个标签共用这一个搜索页
    val animeVm: AnimeViewModel = koinViewModel()
    val context = LocalContext.current

    // 关键词、当前 Tab、筛选条件都要跨进程/返回恢复：从详情页返回时页面会重建，
    // 用 remember 会让「在轻小说 Tab 点进详情、返回后跳回漫画 Tab」，输入的关键词也会丢
    val poster = WorkView.Search.grid
    var keyword by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var comicFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var novelFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var comicSortIndex by rememberSaveable { mutableIntStateOf(readSearchSort(0)) }
    var novelSortIndex by rememberSaveable { mutableIntStateOf(readSearchSort(1)) }
    var animeSortIndex by rememberSaveable { mutableIntStateOf(readSearchSort(2)) }
    var comicAscending by rememberSaveable { mutableStateOf(baseMMKV.getBoolean(searchAscendingKey(0), false)) }
    var novelAscending by rememberSaveable { mutableStateOf(baseMMKV.getBoolean(searchAscendingKey(1), false)) }
    var animeAscending by rememberSaveable { mutableStateOf(baseMMKV.getBoolean(searchAscendingKey(2), false)) }
    val comicSort = SearchSort.entries[comicSortIndex.coerceIn(SearchSort.entries.indices)]
    val novelSort = SearchSort.entries[novelSortIndex.coerceIn(SearchSort.entries.indices)]
    val animeSort = SearchSort.entries[animeSortIndex.coerceIn(SearchSort.entries.indices)]
    val comicSelected = comicFilters()[comicFilterIndex.coerceIn(0, comicFilters().lastIndex)]
    val novelSelected = novelFilters()[novelFilterIndex.coerceIn(0, novelFilters().lastIndex)]
    // 最近搜索只存本机并按账号分区；以 historyAccount 为 key，登录/登出切换账号时立即重建状态
    // 并读取新账号分区。旧组合里的回调捕获的是旧账号与旧状态对象，不会写入新账号或覆盖新界面。
    var history by remember(historyAccount) { mutableStateOf(SearchHistoryStore.load(historyAccount)) }
    // 开关同样按账号分区读取，切换账号时与历史列表一起重建，界面立即同步
    var historyEnabled by remember(historyAccount) { mutableStateOf(SearchHistoryStore.isHistoryEnabled(historyAccount)) }
    // 待撤销快照只保存在页面内且随账号重建，不写入持久化存储；离页或切号后旧提示不会恢复数据
    var historyUndo by remember(historyAccount) { mutableStateOf<SearchHistoryUndo?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val latestHistoryAccount by rememberUpdatedState(historyAccount)

    /** 立即作废当前快照并收起提示，避免旧提示在状态清空后仍可点击。 */
    fun cancelHistoryUndo() {
        historyUndo = null
        snackbarHostState.currentSnackbarData?.dismiss()
    }

    DisposableEffect(historyAccount) {
        onDispose {
            // 离页或切换账号时同步作废旧快照并收起提示，防止延迟回调写回旧账号
            cancelHistoryUndo()
        }
    }

    // 提示文案：null 表示不显示；首次进入给引导文案，查无结果换成空结果文案
    val guideTips = stringResource(R.string.home_search_tips)
    val emptyResultTips = stringResource(R.string.home_saerch_null_result)
    val undoRemoveMessage = stringResource(R.string.home_search_undo_remove)
    val undoClearMessage = stringResource(R.string.home_search_undo_clear)
    val undoActionLabel = stringResource(R.string.home_search_undo_action)
    var comicTips by remember { mutableStateOf<String?>(null) }
    var novelTips by remember { mutableStateOf<String?>(null) }
    var animeTips by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(historyAccount, historyUndo) {
        val snapshot = historyUndo ?: return@LaunchedEffect
        // 先收起旧提示，保证任意时刻只保留最后一次删除或清空的撤销机会
        snackbarHostState.currentSnackbarData?.dismiss()
        val result =
            snackbarHostState.showSnackbar(
                message =
                    if (snapshot.action == SearchHistoryUndoAction.Clear) {
                        undoClearMessage
                    } else {
                        undoRemoveMessage
                    },
                actionLabel = undoActionLabel,
                duration = SnackbarDuration.Short,
            )
        // 回调前再次核对快照仍属于当前页面与账号，离页、切号或关闭历史后不写回任何数据
        if (
            result == SnackbarResult.ActionPerformed &&
            historyUndo === snapshot &&
            latestHistoryAccount == snapshot.account
        ) {
            val restored = SearchHistoryStore.restore(latestHistoryAccount, snapshot)
            if (restored != null) history = restored
        }
        if (historyUndo === snapshot) historyUndo = null
    }
    LaunchedEffect(Unit) {
        // 从详情返回时 VM 里可能已经有结果，这时不能再盖上引导文案，否则结果被挡住
        if (vm.mComicSearchFlowPage == null) comicTips = guideTips
        if (vm.mNovelSearchFlowPage == null) novelTips = guideTips
        if (animeVm.mSearchPageFlow == null) animeTips = guideTips
    }

    // 搜索序号：仅在换查询新建分页流时 +1。列表宿主用它做 key —— 换一次搜索就重建收集器、
    // 并把网格滚回顶部；同条件重搜走原分页对象 refresh，不动序号也不滚顶。
    var comicSearchSeq by remember { mutableIntStateOf(0) }
    var novelSearchSeq by remember { mutableIntStateOf(0) }
    var animeSearchSeq by remember { mutableIntStateOf(0) }

    // 滚动位置留在宿主层：列表随 Tab 离开组合时位置还在
    val comicGridState = rememberLazyGridState()
    val novelGridState = rememberLazyGridState()
    val animeGridState = rememberLazyGridState()

    fun searchGrid(target: Int): LazyGridState =
        when (target) {
            0 -> comicGridState
            1 -> novelGridState
            else -> animeGridState
        }

    // 每个 Tab 最后一次真正提交的查询身份：账号、标签、已提交关键词、筛选类型。
    // 用 rememberSaveable 保留，从详情页返回后仍能判断同条件重搜并复用原分页对象。
    var comicRequest by rememberSaveable(stateSaver = searchRequestSaver) { mutableStateOf<SearchRequest?>(null) }
    var novelRequest by rememberSaveable(stateSaver = searchRequestSaver) { mutableStateOf<SearchRequest?>(null) }
    var animeRequest by rememberSaveable(stateSaver = searchRequestSaver) { mutableStateOf<SearchRequest?>(null) }

    // 节流记录：只在同一查询身份（含账号）的 800ms 连点内拦截，改词或切换账号立即放行
    var lastSubmitAt by remember { mutableLongStateOf(0L) }
    var lastSubmittedRequest by remember { mutableStateOf<SearchRequest?>(null) }

    // 错误提示沿用服务器原话；列表与空结果文案由当前 Paging 实际状态驱动，
    // 不在这里改写，避免过期或限流响应把已有结果/空结果提示覆盖掉。
    fun showSearchError(
        state: BaseViewState,
        msg: String?,
    ) {
        (state as? BaseViewState.Error)?.showOnce {
            toast(msg?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_unknow_error))
        }
    }

    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is HomeIntent.SearchComic ->
                    intent.mViewState.doOnError { _, msg -> showSearchError(intent.mViewState, msg) }

                is HomeIntent.SearchNovel ->
                    intent.mViewState.doOnError { _, msg -> showSearchError(intent.mViewState, msg) }

                else -> Unit
            }
        }
    }

    LaunchedEffect(animeVm) {
        animeVm.output { intent ->
            when (intent) {
                is AnimeIntent.AnimeSearchIntent ->
                    intent.mViewState.doOnError { _, msg -> showSearchError(intent.mViewState, msg) }

                else -> Unit
            }
        }
    }

    // 收集器必须挂在标签页之外：三个标签共用一个搜索路由，切标签不换分页流，
    // 在分支内部收集会随标签离场销毁，切回来重新请求并闪一下。
    // 放在提交函数之前，同条件重搜时才能直接拿到原分页对象做 refresh / retry。
    val comicItems =
        vm.mComicSearchFlowPage?.let { flow ->
            key(comicSearchSeq, flow) { flow.collectAsLazyPagingItems() }
        }
    val novelItems =
        vm.mNovelSearchFlowPage?.let { flow ->
            key(novelSearchSeq, flow) { flow.collectAsLazyPagingItems() }
        }
    val animeItems =
        animeVm.mSearchPageFlow?.let { flow ->
            key(animeSearchSeq, flow) { flow.collectAsLazyPagingItems() }
        }

    val timeCache = remember(historyAccount) { SearchTimeCache() }
    var timeResults by remember(historyAccount) { mutableStateOf<Map<SearchRequest, Map<SearchTimeKey, SearchTime?>>>(emptyMap()) }
    var timeBatch by remember(historyAccount) { mutableStateOf<SearchTimeBatch?>(null) }
    var failedRequest by remember(historyAccount) { mutableStateOf<SearchRequest?>(null) }
    val activeRequest =
        when (tab) {
            0 -> comicRequest
            1 -> novelRequest
            else -> animeRequest
        }?.takeIf { it.account == historyAccount }
    val activeSort =
        when (tab) {
            0 -> comicSort
            1 -> novelSort
            else -> animeSort
        }

    fun loadedTimeKeys(target: Int): List<SearchTimeKey> =
        when (target) {
            0 -> comicItems?.itemSnapshotList?.items?.map { it.mPathWord }
            1 -> novelItems?.itemSnapshotList?.items?.map { it.mPathWord }
            else -> animeItems?.itemSnapshotList?.items?.map { it.mPathWord }
        }.orEmpty().filter { it.isNotBlank() }.distinct().map { SearchTimeKey(target, it) }

    fun startTimeBatch() {
        val request = activeRequest ?: return
        if (timeBatch != null) return
        val values = timeResults[request].orEmpty()
        val keys = loadedTimeKeys(tab).filterNot { it in values || timeCache.get(it) != null }.take(10)
        if (keys.isEmpty()) return
        failedRequest = null
        timeBatch = SearchTimeBatch(request, keys)
    }

    LaunchedEffect(tab, historyAccount, activeRequest, activeSort, timeBatch) {
        val batch = timeBatch ?: return@LaunchedEffect
        if (batch.request != activeRequest || activeSort != SearchSort.Updated) {
            timeBatch = null
            return@LaunchedEffect
        }
        val result =
            fetchSearchTimes(batch.keys, timeCache) { key ->
                if (key.tab == 2) animeVm.searchUpdateTime(key.path) else vm.searchUpdateTime(key.tab, key.path)
            }
        currentCoroutineContext().ensureActive()
        val retained = timeResults.filterKeys { it.tab != batch.request.tab || it == batch.request }
        // 异步补齐更新时间会再次重排，不能把用户的阅读位置带到旧作品的新下标。
        val grid = searchGrid(batch.request.tab)
        if (!grid.isScrollInProgress) grid.retainVisiblePosition()
        timeResults = retained + (batch.request to (retained[batch.request].orEmpty() + result.completed))
        failedRequest = batch.request.takeIf { result.failed }
        timeBatch = null
    }

    val activeKeys =
        if (activeRequest != null && (activeSort == SearchSort.Updated || !poster)) {
            remember(tab, comicItems?.itemSnapshotList, novelItems?.itemSnapshotList, animeItems?.itemSnapshotList) {
                loadedTimeKeys(tab)
            }
        } else {
            emptyList()
        }
    val storedTimes = activeRequest?.let { timeResults[it] }.orEmpty()
    // 已有缓存可直接显示与排序，缺失时只由用户选择更新时间后显式请求。
    val activeTimes =
        remember(activeKeys, storedTimes, timeCache) {
            knownSearchTimes(activeKeys, storedTimes, timeCache::get)
        }
    val timeProgress =
        SearchTimeProgress(
            checked = activeKeys.count { it in activeTimes },
            available = activeKeys.count { activeTimes[it] != null },
            loaded = activeKeys.size,
            loading = timeBatch?.request == activeRequest && timeBatch != null,
            failed = failedRequest == activeRequest && failedRequest != null,
        )

    /**
     * 统一提交策略：空关键词不发请求；查询身份完全一致且已有分页对象时复用原对象，
     * 加载中忽略、失败 retry、其余 refresh（保持锚点、不滚顶）；不同条件才走新流。
     */
    fun submitSearch(
        request: SearchRequest,
        items: LazyPagingItems<*>?,
        submitted: SearchRequest?,
        clearTips: () -> Unit,
        startNewStream: () -> Unit,
    ) {
        if (request.keyword.isEmpty()) return
        val refreshState = items?.loadState?.refresh
        val action =
            decideSearchSubmit(
                submitted = submitted,
                request = request,
                hasPagingItems = items != null,
                refreshLoading = refreshState is LoadState.Loading,
                refreshFailed = refreshState is LoadState.Error,
            )
        if (action == SearchSubmitAction.Ignore) return
        // 仅在确实执行搜索时作废撤销快照；空搜索与加载中忽略都不影响旧提示
        cancelHistoryUndo()
        history = SearchHistoryStore.add(historyAccount, request.keyword)
        lastSubmitAt = SystemClock.elapsedRealtime()
        lastSubmittedRequest = request
        clearTips()
        when (action) {
            SearchSubmitAction.Retry -> items?.retry()
            SearchSubmitAction.Refresh -> items?.refresh()
            SearchSubmitAction.NewStream -> {
                if (request.startsNewSearch(submitted)) {
                    searchGrid(request.tab).requestScrollToItem(0)
                } else {
                    searchGrid(request.tab).retainVisiblePosition()
                }
                startNewStream()
            }
            SearchSubmitAction.Ignore -> Unit
        }
    }

    /**
     * 漫画搜索：空关键词不发请求，与旧版一致。
     *
     * 筛选条件作为参数传进来，而不是在函数里读 `comicSelected`：点芯片时先改索引、
     * 同一帧里再提交，用状态读到的还是旧值（会搜成上一个字段）。
     */
    fun runComicSearch(type: String) {
        val request = SearchRequest(historyAccount, 0, keyword, type)
        submitSearch(
            request = request,
            items = comicItems,
            submitted = comicRequest,
            clearTips = { comicTips = null },
            startNewStream = {
                onResetSelection()
                comicRequest = request
                vm.input(HomeIntent.SearchComic(request.keyword, type))
                comicSearchSeq++
            },
        )
    }

    /** 轻小说搜索：同漫画，筛选条件显式传入 */
    fun runNovelSearch(type: String) {
        val request = SearchRequest(historyAccount, 1, keyword, type)
        submitSearch(
            request = request,
            items = novelItems,
            submitted = novelRequest,
            clearTips = { novelTips = null },
            startNewStream = {
                onResetSelection()
                novelRequest = request
                vm.input(HomeIntent.SearchNovel(request.keyword, type))
                novelSearchSeq++
            },
        )
    }

    /** 番剧搜索：接口只有关键词，没有字段筛选 */
    fun runAnimeSearch() {
        val request = SearchRequest(historyAccount, 2, keyword, "")
        submitSearch(
            request = request,
            items = animeItems,
            submitted = animeRequest,
            clearTips = { animeTips = null },
            startNewStream = {
                onResetSelection()
                animeRequest = request
                animeVm.input(AnimeIntent.AnimeSearchIntent(request.keyword))
                animeSearchSeq++
            },
        )
    }

    val submitComic: () -> Unit = { runComicSearch(comicSelected.value) }
    val submitNovel: () -> Unit = { runNovelSearch(novelSelected.value) }
    val submitAnime: () -> Unit = { runAnimeSearch() }

    fun changeSort(
        target: Int,
        sort: SearchSort,
    ) {
        if (target != tab) return
        searchGrid(target).retainVisiblePosition()
        baseMMKV.putInt(searchSortKey(target), sort.ordinal)
        when (target) {
            0 -> comicSortIndex = sort.ordinal
            1 -> novelSortIndex = sort.ordinal
            else -> animeSortIndex = sort.ordinal
        }
        if (sort == SearchSort.Updated) startTimeBatch() else timeBatch = null
    }

    fun changeDirection(
        target: Int,
        ascending: Boolean,
    ) {
        if (target != tab) return
        searchGrid(target).retainVisiblePosition()
        baseMMKV.putBoolean(searchAscendingKey(target), ascending)
        when (target) {
            0 -> comicAscending = ascending
            1 -> novelAscending = ascending
            else -> animeAscending = ascending
        }
    }

    /** 当前标签的提交入口：标题栏放大镜与回车都走这里 */
    val submitCurrent: () -> Unit =
        when (tab) {
            0 -> submitComic
            1 -> submitNovel
            else -> submitAnime
        }

    /**
     * 切换标签（漫画 / 轻小说 / 番剧）。
     *
     * 已经用某个词搜过一边，再切到另一边时用同一个词自动搜一次：否则切过去是一张空列表，
     * 用户还得改词再点一次搜索。只在「离开的那一边确实搜过当前关键词」时自动搜，
     * 避免刚输入完还没提交就被带着发请求。
     */
    fun switchTab(target: Int) {
        if (tab == target) return
        onResetSelection()
        timeBatch = null
        val leavingTabSearched =
            when (tab) {
                0 -> comicRequest == SearchRequest(historyAccount, 0, keyword, comicSelected.value)
                1 -> novelRequest == SearchRequest(historyAccount, 1, keyword, novelSelected.value)
                else -> animeRequest == SearchRequest(historyAccount, 2, keyword, "")
            }
        // 目标页还没有这次关键词的结果（从没搜过 / VM 被回收后重建）时，即使离开页没搜过也补一次
        val targetHasNoResult =
            when (target) {
                0 -> vm.mComicSearchFlowPage == null
                1 -> vm.mNovelSearchFlowPage == null
                else -> animeVm.mSearchPageFlow == null
            }
        val targetRequest =
            when (target) {
                0 -> SearchRequest(historyAccount, 0, keyword, comicSelected.value)
                1 -> SearchRequest(historyAccount, 1, keyword, novelSelected.value)
                else -> SearchRequest(historyAccount, 2, keyword, "")
            }
        val targetSubmitted =
            when (target) {
                0 -> comicRequest
                1 -> novelRequest
                else -> animeRequest
            }
        tab = target
        if (keyword.isEmpty() || !(leavingTabSearched || targetHasNoResult)) return
        // 目标标签已经用同一个词搜过就保留现有结果，不重复请求
        if (!targetHasNoResult && targetSubmitted == targetRequest) return
        when (target) {
            0 -> runComicSearch(comicSelected.value)
            1 -> runNovelSearch(novelSelected.value)
            else -> runAnimeSearch()
        }
    }

    // 提交节流：只拦 800ms 内重复提交同一查询身份（含账号）的连点、连按回车。
    // 不用 BaseEvent.getSIngleInstance() 那套全局间隔：它被全应用共用，别的页面点一下就会刷新
    // 它的时间戳，把本页的提交直接吞掉（实机表现就是「搜索按钮点了没反应」）
    val throttleSubmit: (() -> Unit) -> Unit = { action ->
        val request =
            SearchRequest(
                account = historyAccount,
                tab = tab,
                keyword = keyword,
                filter =
                    when (tab) {
                        0 -> comicSelected.value
                        1 -> novelSelected.value
                        else -> ""
                    },
            )
        val now = SystemClock.elapsedRealtime()
        if (!shouldThrottleSearch(lastSubmittedRequest, request, lastSubmitAt, now)) {
            action()
        }
    }

    /** 点最近搜索：填回输入框并按当前标签提交 */
    val submitHistory: (String) -> Unit = { entry ->
        keyword = entry
        throttleSubmit(submitCurrent)
    }

    /** 删除与清空共用：读取存储新鲜值执行变更，仅在内容实际变化时生成短时撤销快照。 */
    fun applyHistoryMutation(
        action: SearchHistoryUndoAction,
        mutate: () -> Unit,
    ) {
        val before = SearchHistoryStore.load(historyAccount)
        mutate()
        val after = history
        if (before != after) {
            historyUndo =
                SearchHistoryUndo(
                    account = historyAccount,
                    before = before,
                    after = after,
                    action = action,
                )
        } else {
            cancelHistoryUndo()
        }
    }
    val removeHistory: (String) -> Unit = { entry ->
        applyHistoryMutation(SearchHistoryUndoAction.Remove) {
            history = SearchHistoryStore.remove(historyAccount, entry)
        }
    }
    val clearHistory: () -> Unit = {
        applyHistoryMutation(SearchHistoryUndoAction.Clear) {
            history = SearchHistoryStore.clear(historyAccount)
        }
    }
    val changeHistoryEnabled: (Boolean) -> Unit = { enabled ->
        cancelHistoryUndo()
        historyEnabled = SearchHistoryStore.setHistoryEnabled(historyAccount, enabled)
        // 重新读取当前分区：关闭时立即隐藏，开启时恢复保留的旧记录
        history = SearchHistoryStore.load(historyAccount)
    }

    Scaffold(
        topBar = {
            SearchTopBar(
                query = keyword,
                onQueryChange = { value -> keyword = value },
                onBack = {
                    cancelHistoryUndo()
                    onBack()
                },
                onSearch = { throttleSubmit(submitCurrent) },
                historyEnabled = historyEnabled,
                onHistoryEnabledChange = changeHistoryEnabled,
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.imePadding(),
            )
        },
    ) { paddingValues ->
        // 横滑覆盖标签栏与内容区，排除顶部输入框；复用 switchTab 保留自动搜索逻辑。
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .tabSwipe(
                        tabCount = 3,
                        selectedIndex = tab,
                        onTabSelect = { switchTab(it) },
                    ),
        ) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { switchTab(0) },
                    text = { Text(text = stringResource(R.string.home_comic), fontWeight = FontWeight.Bold) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { switchTab(1) },
                    text = { Text(text = stringResource(R.string.home_novel), fontWeight = FontWeight.Bold) },
                )
                Tab(
                    selected = tab == 2,
                    onClick = { switchTab(2) },
                    text = { Text(text = stringResource(animeR.string.anime_name), fontWeight = FontWeight.Bold) },
                )
            }

            // 漫画 / 小说两页按左右滑动的标签页切换（TabSlideContent），方向随标签下标
            TabSlideContent(
                selectedIndex = tab,
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                // 退场列表仍可命中触摸，点击时读取最新选中项，避免打开上个标签的详情。
                if (index == 0) {
                    SearchScreen(
                        filters = comicFilters(),
                        sort = comicSort,
                        onSort = { changeSort(0, it) },
                        ascending = comicAscending,
                        onAscendingChange = { changeDirection(0, it) },
                        timeProgress = timeProgress.takeIf { tab == 0 && activeRequest != null },
                        onTimeContinue = { if (tab == 0) startTimeBatch() },
                        selected = comicSelected,
                        onSelect = { filter ->
                            if (filter != comicSelected) {
                                comicFilterIndex = comicFilters().indexOf(filter)
                                // 换筛选条件等于换查询：立即发包并更新查询签名，不能被 800ms 吞掉
                                runComicSearch(filter.value)
                            }
                        },
                        tips = if (keyword.isEmpty()) guideTips else comicTips,
                        poster = poster,
                        onPosterChange = { WorkView.Search.saveGrid(it) },
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = { header ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                ComicSearchList(
                                    active = tab == 0,
                                    header = header,
                                    poster = poster,
                                    selectedResult = selectedResult,
                                    items = comicItems,
                                    awaitingItems = keyword.isNotEmpty() && activeRequest != null,
                                    sort = comicSort,
                                    ascending = comicAscending,
                                    times = activeTimes,
                                    gridState = comicGridState,
                                    onContentLoaded = { comicTips = null },
                                    onEmptyResult = { comicTips = emptyResultTips },
                                    // 第一页实际是错误（限流 / 超时）时撤掉提示文案：
                                    // 错误原因和重试按钮由列表中央展示，避免两层文字叠在一起
                                    onLoadError = { error -> if (error != null) comicTips = null },
                                    onComicInfo = { name, pathword ->
                                        if (index == tab) {
                                            cancelHistoryUndo()
                                            onComicInfo(name, pathword)
                                        }
                                    },
                                )
                            }
                        },
                    )
                } else if (index == 1) {
                    SearchScreen(
                        filters = novelFilters(),
                        sort = novelSort,
                        onSort = { changeSort(1, it) },
                        ascending = novelAscending,
                        onAscendingChange = { changeDirection(1, it) },
                        timeProgress = timeProgress.takeIf { tab == 1 && activeRequest != null },
                        onTimeContinue = { if (tab == 1) startTimeBatch() },
                        selected = novelSelected,
                        onSelect = { filter ->
                            if (filter != novelSelected) {
                                novelFilterIndex = novelFilters().indexOf(filter)
                                runNovelSearch(filter.value)
                            }
                        },
                        tips = if (keyword.isEmpty()) guideTips else novelTips,
                        poster = poster,
                        onPosterChange = { WorkView.Search.saveGrid(it) },
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = { header ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                NovelSearchList(
                                    active = tab == 1,
                                    header = header,
                                    poster = poster,
                                    selectedResult = selectedResult,
                                    items = novelItems,
                                    awaitingItems = keyword.isNotEmpty() && activeRequest != null,
                                    sort = novelSort,
                                    ascending = novelAscending,
                                    times = activeTimes,
                                    gridState = novelGridState,
                                    onContentLoaded = { novelTips = null },
                                    onEmptyResult = { novelTips = emptyResultTips },
                                    onLoadError = { error -> if (error != null) novelTips = null },
                                    onNovelInfo = { name, pathword ->
                                        if (index == tab) {
                                            cancelHistoryUndo()
                                            onNovelInfo(name, pathword)
                                        }
                                    },
                                )
                            }
                        },
                    )
                } else {
                    SearchScreen(
                        // 番剧接口只有关键词，没有字段筛选：不渲染筛选行
                        filters = emptyList(),
                        sort = animeSort,
                        onSort = { changeSort(2, it) },
                        ascending = animeAscending,
                        onAscendingChange = { changeDirection(2, it) },
                        timeProgress = timeProgress.takeIf { tab == 2 && activeRequest != null },
                        onTimeContinue = { if (tab == 2) startTimeBatch() },
                        selected = SearchFilter("", R.string.home_all),
                        onSelect = { },
                        tips = if (keyword.isEmpty()) guideTips else animeTips,
                        poster = poster,
                        onPosterChange = { WorkView.Search.saveGrid(it) },
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = { header ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                AnimeSearchList(
                                    active = tab == 2,
                                    header = header,
                                    poster = poster,
                                    selectedResult = selectedResult,
                                    items = animeItems,
                                    awaitingItems = keyword.isNotEmpty() && activeRequest != null,
                                    sort = animeSort,
                                    ascending = animeAscending,
                                    times = activeTimes,
                                    gridState = animeGridState,
                                    onContentLoaded = { animeTips = null },
                                    onEmptyResult = { animeTips = emptyResultTips },
                                    onLoadError = { error -> if (error != null) animeTips = null },
                                    onAnimeInfo = { name, pathword ->
                                        if (index == tab) {
                                            cancelHistoryUndo()
                                            onAnimeInfo(name, pathword)
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 番剧搜索结果：卡片与漫画 / 轻小说同一套（名字 + 制作公司 + 热度 + 封面），
 * 三个标签页看起来才是一套东西。
 */
@Composable
private fun AnimeSearchList(
    active: Boolean,
    header: @Composable (Int) -> Unit,
    poster: Boolean,
    selectedResult: SearchResultSelection?,
    items: LazyPagingItems<SearchResult>?,
    awaitingItems: Boolean,
    sort: SearchSort,
    ascending: Boolean,
    times: Map<SearchTimeKey, SearchTime?>,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onEmptyResult: () -> Unit,
    onLoadError: (String?) -> Unit,
    onAnimeInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        SearchInitialList(header = header, poster = poster, gridState = gridState, loading = awaitingItems)
        return
    }
    SearchPagingList(
        active = active,
        hasFilterRow = false,
        lazyItems = items,
        header = header,
        poster = poster,
        selectedPath = selectedResult?.takeIf { it.tab == 2 }?.pathword,
        pathWord = { it.mPathWord },
        popularity = { it.mPopular.takeIf { value -> value > 0 } },
        updated = { times[SearchTimeKey(2, it.mPathWord)]?.millis },
        sort = sort,
        ascending = ascending,
        gridState = gridState,
        onContentLoaded = onContentLoaded,
        onEmptyResult = onEmptyResult,
        onFirstLoadError = onLoadError,
    ) { item, cancelAppend, maxCoverWidth ->
        SearchListItem(
            maxCoverWidth = maxCoverWidth,
            poster = poster,
            selected = selectedResult == SearchResultSelection(2, item.mPathWord),
            state =
                SearchCardUiState(
                    name = item.mName,
                    author = item.mCompany.mName,
                    creatorLabel = R.string.home_search_company,
                    alias = item.mAlias.orEmpty(),
                    categories =
                        item.mTheme
                            .mapNotNull { element ->
                                when (element) {
                                    is JsonPrimitive -> element.takeIf { it.isString }?.contentOrNull
                                    is JsonObject -> (element["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                                    else -> null
                                }
                            }.filter { it.isNotBlank() }
                            .joinToString(),
                    year = item.mYears,
                    hot =
                        item.mPopular
                            .takeIf { it > 0 }
                            ?.let { formatHotValue(it) }
                            .orEmpty(),
                    cover = item.mCover,
                    updated = times[SearchTimeKey(2, item.mPathWord)]?.text.orEmpty(),
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
                    cancelAppend()
                    onAnimeInfo(item.mName, item.mPathWord)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 漫画筛选条件：value 直接当接口的 type 参数，空串表示不限字段 */
private fun comicFilters(): List<SearchFilter> =
    listOf(
        SearchFilter("", R.string.home_all),
        SearchFilter("name", R.string.home_name),
        SearchFilter("author", R.string.home_author),
        SearchFilter("local", R.string.home_local),
    )

/** 轻小说筛选条件：没有汉化组这个维度 */
private fun novelFilters(): List<SearchFilter> =
    listOf(
        SearchFilter("", R.string.home_all),
        SearchFilter("name", R.string.home_name),
        SearchFilter("author", R.string.home_author),
    )

/** 顶栏：返回键 + 搜索输入框 + 提交按钮 + 更多选项菜单 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    historyEnabled: Boolean,
    onHistoryEnabledChange: (Boolean) -> Unit,
) {
    // 菜单展开状态留在顶栏内部，避免开关菜单时重组整页内容
    var menuExpanded by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            SearchQueryField(
                query = query,
                onQueryChange = onQueryChange,
                onSubmit = onSearch,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.home_navigate_back),
                )
            }
        },
        actions = {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.home_search_more),
                    )
                }
                // 菜单浮层覆盖内容区，不占用搜索结果列表空间，沿用本页 MaterialTheme 动态配色
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.home_search_history_option),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = { onHistoryEnabledChange(!historyEnabled) },
                        trailingIcon = {
                            // 开关只负责展示，整行点击统一触发一次，避免行与开关重复回调
                            Switch(
                                checked = historyEnabled,
                                onCheckedChange = null,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        },
                        modifier =
                            Modifier.semantics {
                                role = Role.Switch
                                toggleableState = if (historyEnabled) ToggleableState.On else ToggleableState.Off
                            },
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

/**
 * 搜索输入框。
 *
 * 回车与放大镜走同一个提交入口。
 */
@Composable
private fun SearchQueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                text = stringResource(R.string.home_search),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            IconButton(onClick = onSubmit) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.home_search))
            }
        },
        trailingIcon =
            if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(baseR.string.base_action_clear))
                    }
                }
            } else {
                null
            },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        shape = RoundedCornerShape(50),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 漫画结果列表。
 *
 * 分页数据与滚动状态都由 [SearchRoute] 持有，这里只做「条目 → 卡片」的映射：
 * 本函数随标签页进出组合，但分页流不会被重新收集，滚动位置也不会被重置。
 * [items] 为 null 表示这个标签页还没搜过。
 */
@Composable
private fun ComicSearchList(
    active: Boolean,
    header: @Composable (Int) -> Unit,
    poster: Boolean,
    selectedResult: SearchResultSelection?,
    items: LazyPagingItems<SearchComicResult>?,
    awaitingItems: Boolean,
    sort: SearchSort,
    ascending: Boolean,
    times: Map<SearchTimeKey, SearchTime?>,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onEmptyResult: () -> Unit,
    onLoadError: (String?) -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        SearchInitialList(header = header, poster = poster, gridState = gridState, loading = awaitingItems)
        return
    }
    SearchPagingList(
        active = active,
        hasFilterRow = true,
        hasAuthor = true,
        lazyItems = items,
        header = header,
        poster = poster,
        selectedPath = selectedResult?.takeIf { it.tab == 0 }?.pathword,
        pathWord = { it.mPathWord },
        popularity = { it.mPopular?.takeIf { value -> value > 0 } },
        updated = { times[SearchTimeKey(0, it.mPathWord)]?.millis },
        sort = sort,
        ascending = ascending,
        gridState = gridState,
        onContentLoaded = onContentLoaded,
        onEmptyResult = onEmptyResult,
        onFirstLoadError = onLoadError,
    ) { item, cancelAppend, maxCoverWidth ->
        SearchListItem(
            maxCoverWidth = maxCoverWidth,
            poster = poster,
            selected = selectedResult == SearchResultSelection(0, item.mPathWord),
            // 与旧 SearchAdapterComicRvAdapter 一致：书名 + 作者 + 热度 + 封面
            state =
                SearchCardUiState(
                    name = item.mName,
                    author =
                        workNames(item.mAuthor) { it.mName },
                    alias = item.mAlias,
                    hot =
                        item.mPopular
                            ?.takeIf { it > 0 }
                            ?.let { formatHotValue(it) }
                            .orEmpty(),
                    cover = item.mImageUrl,
                    updated = times[SearchTimeKey(0, item.mPathWord)]?.text.orEmpty(),
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
                    cancelAppend()
                    onComicInfo(item.mName, item.mPathWord)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 轻小说结果列表：卡片带作者、热度、封面 */
@Composable
private fun NovelSearchList(
    active: Boolean,
    header: @Composable (Int) -> Unit,
    poster: Boolean,
    selectedResult: SearchResultSelection?,
    items: LazyPagingItems<SearchNovelResult>?,
    awaitingItems: Boolean,
    sort: SearchSort,
    ascending: Boolean,
    times: Map<SearchTimeKey, SearchTime?>,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onEmptyResult: () -> Unit,
    onLoadError: (String?) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        SearchInitialList(header = header, poster = poster, gridState = gridState, loading = awaitingItems)
        return
    }
    SearchPagingList(
        active = active,
        hasFilterRow = true,
        hasAuthor = true,
        lazyItems = items,
        header = header,
        poster = poster,
        selectedPath = selectedResult?.takeIf { it.tab == 1 }?.pathword,
        pathWord = { it.mPathWord },
        popularity = { it.mPopular?.takeIf { value -> value > 0 } },
        updated = { times[SearchTimeKey(1, it.mPathWord)]?.millis },
        sort = sort,
        ascending = ascending,
        gridState = gridState,
        onContentLoaded = onContentLoaded,
        onEmptyResult = onEmptyResult,
        onFirstLoadError = onLoadError,
    ) { item, cancelAppend, maxCoverWidth ->
        SearchListItem(
            maxCoverWidth = maxCoverWidth,
            poster = poster,
            selected = selectedResult == SearchResultSelection(1, item.mPathWord),
            state =
                SearchCardUiState(
                    name = item.mName,
                    author =
                        workNames(item.mAuthor) { it.mName },
                    hot =
                        item.mPopular
                            ?.takeIf { it > 0 }
                            ?.let { formatHotValue(it) }
                            .orEmpty(),
                    cover = item.mImageUrl,
                    updated = times[SearchTimeKey(1, item.mPathWord)]?.text.orEmpty(),
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
                    cancelAppend()
                    onNovelInfo(item.mName, item.mPathWord)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 漫画与轻小说共用的分页网格外壳。
 *
 * - 列表状态由调用方传入：切标签时网格会离开组合，状态留在宿主层才能保住滚动位置；
 * - 首屏刷新（refresh Loading 且没有内容）时网格中央转圈，旧内容先淡出；
 * - 首屏失败给整屏重试按钮，追加页失败给页脚重试，两条路都走 pagingItems.retry()；
 * - 内容变化时淡入，避免提交新搜索后旧数据一闪而过；
 * - 占位槽按卡片等高渲染：否则末页刷新后网格会在一帧内组合前面所有空槽，连续触发 Prepend；
 * - 向前加载失败时在占位槽里给重试按钮；
 * - [onFirstLoadError] 把首屏失败原因上抛（null 表示恢复），宿主据此让位提示文案：
 *   限流 / 超时的具体原因与重试按钮在列表中央展示，而不是显示「查无结果」。
 * - 已有内容时刷新失败不隐藏列表，只在列表上方给轻量重试提示；刷新中给细进度条，
 *   避免覆盖卡片或改变网格索引，滚动位置由调用方持有的 gridState 保留。
 */
@Composable
private fun <T : Any> SearchPagingList(
    active: Boolean,
    hasFilterRow: Boolean,
    hasAuthor: Boolean = false,
    lazyItems: LazyPagingItems<T>,
    header: @Composable (Int) -> Unit,
    poster: Boolean,
    selectedPath: String?,
    pathWord: (T) -> String,
    popularity: (T) -> Int?,
    updated: (T) -> Long?,
    sort: SearchSort,
    ascending: Boolean,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit = {},
    onEmptyResult: () -> Unit = {},
    onFirstLoadError: (String?) -> Unit = {},
    itemContent: @Composable (T, () -> Unit, Dp) -> Unit,
) {
    val refreshState = lazyItems.loadState.refresh
    val refreshLoading = refreshState is LoadState.Loading
    val refreshFailed = refreshState is LoadState.Error
    val itemCount = lazyItems.itemCount
    val uiState =
        resolveSearchPagingUiState(
            itemCount = itemCount,
            refreshLoading = refreshLoading,
            refreshFailed = refreshFailed,
        )
    val refreshing = uiState.firstLoading
    val firstLoadFailed = uiState.firstError
    // 回调里不写带标签 return：fun interface SAM lambda 的非局部返回会生成
    // NON_LOCAL_RETURN 合成类，R8 转 dex 失败（onFirstLoadError 是普通函数类型，
    // 这里只是沿用同样的写法习惯）
    val errorMessage =
        if (firstLoadFailed) {
            val error = (refreshState as LoadState.Error).error
            error.networkHint()
                ?: stringResource(mangaR.string.mangax_loading_error)
        } else {
            null
        }
    LaunchedEffect(errorMessage) { onFirstLoadError(errorMessage) }

    // 以分页真实状态驱动空结果提示：refresh 成功且 append 到末页、无条目才提示，
    // 不依赖中间观察状态，快速返回或切标签错过加载帧也能显示；初始帧与失败不会误报。
    val appendState = lazyItems.loadState.append
    LaunchedEffect(lazyItems, refreshState, appendState, itemCount) {
        if (itemCount > 0) {
            onContentLoaded()
        } else if (shouldShowEmptyResult(itemCount = itemCount, refresh = refreshState, append = appendState)) {
            onEmptyResult()
        }
    }

    val snapshot = lazyItems.itemSnapshotList
    val rawRows = remember(snapshot) { searchRows(snapshot, pathWord) }
    val rows =
        remember(rawRows, sort, ascending, updated) {
            sortSearchRows(
                rows = rawRows,
                sort = sort,
                popularity = popularity,
                updated = updated,
                ascending = ascending,
            )
        }
    val explicitAppend = usesExplicitSearchAppend(sort, ascending)
    val firstLoaded = remember(rawRows) { rawRows.indexOfFirst { it.item != null } }
    var pendingAppend by remember(lazyItems, sort, ascending, active, selectedPath) {
        mutableStateOf<SearchAppendRequest?>(null)
    }
    // 用户滚动或离开结果时取消定位，避免异步追加抢走当前阅读位置。
    LaunchedEffect(pendingAppend) {
        val request = pendingAppend ?: return@LaunchedEffect
        snapshotFlow { gridState.isScrollInProgress }.first { it }
        if (pendingAppend == request) pendingAppend = null
    }
    LaunchedEffect(rawRows, pendingAppend, active, selectedPath, refreshState, appendState) {
        val request = pendingAppend ?: return@LaunchedEffect
        if (!active || refreshState is LoadState.Loading) {
            pendingAppend = null
            return@LaunchedEffect
        }
        if (appendState is LoadState.Error) return@LaunchedEffect
        val target = searchAppendTargetIndex(rawRows, rows, request.lastKey)
        if (target != null) {
            pendingAppend = null
            val visibleKeys = gridState.layoutInfo.visibleItemsInfo.map { it.key }
            if (isSearchAppendPosition(request, visibleKeys, gridState.isScrollInProgress)) {
                val preceding =
                    1 + (if (uiState.refreshingWithContent || refreshing) 1 else 0) +
                        (if (uiState.refreshErrorWithContent) 1 else 0)
                gridState.requestScrollToItem(target + preceding)
            }
        } else if (appendState is LoadState.NotLoading && appendState.endOfPaginationReached) {
            pendingAppend = null
        }
    }
    val requestAppend: () -> Unit = {
        val last = rawRows.indexOfLast { it.item != null }
        if (active && last >= 0 && (pendingAppend == null || appendState is LoadState.Error) && appendState !is LoadState.Loading) {
            pendingAppend =
                SearchAppendRequest(
                    lastKey = rawRows[last].key,
                    firstKey =
                        gridState.layoutInfo.visibleItemsInfo
                            .firstOrNull {
                                it.index == gridState.firstVisibleItemIndex
                            }?.key,
                )
            if (appendState is LoadState.Error) {
                lazyItems.retry()
            } else if (lazyItems.itemSnapshotList === snapshot) {
                // 只在用户请求时提示原始分页末项，排序后的索引不能作为分页访问提示。
                lazyItems[last]
            } else {
                pendingAppend = null
            }
        }
    }
    LaunchedEffect(selectedPath) {
        if (selectedPath != null) {
            val index = rows.indexOfFirst { it.item?.let(pathWord) == selectedPath }
            if (index >= 0) {
                val preceding =
                    1 +
                        (if (uiState.refreshingWithContent || refreshing) 1 else 0) +
                        (if (uiState.refreshErrorWithContent) 1 else 0)
                val target = index + preceding
                if (gridState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                    gridState.requestScrollToItem(target)
                }
            }
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxCoverWidth =
            resolveSearchCoverWidth(
                viewportHeight = maxHeight.value,
                fontScale = LocalDensity.current.fontScale,
                coverPoster = MangaXPreferencesConfig.mPosterCover,
                hasFilterRow = hasFilterRow,
                normalMaxWidth = workGridCoverMaxWidth().value,
                hasAuthor = hasAuthor,
            ).dp
        LazyVerticalGrid(
            columns = searchColumns(poster, maxWidth.value),
            state = rememberLoadingGridState(gridState, refreshing),
            userScrollEnabled = !refreshing,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = SEARCH_GRID_HORIZONTAL_PADDING_DP.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(SEARCH_GRID_SPACING_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(SEARCH_GRID_SPACING_DP.dp),
        ) {
            item(key = "search-controls", span = { GridItemSpan(maxLineSpan) }) { header(snapshot.items.size) }
            if (uiState.refreshingWithContent || refreshing) {
                item(key = "search-refresh", span = { GridItemSpan(maxLineSpan) }) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (refreshing) loadingSkeletonItems(grid = poster)
            if (uiState.refreshErrorWithContent) {
                item(key = "search-refresh-error", span = { GridItemSpan(maxLineSpan) }) {
                    BrowseInlineError(onRetry = { lazyItems.retry() })
                }
            }
            if (firstLoadFailed) {
                item(key = "search-error", span = { GridItemSpan(maxLineSpan) }) {
                    BrowseMessage(
                        icon = Icons.Outlined.Warning,
                        message = errorMessage ?: stringResource(mangaR.string.mangax_loading_error),
                        onRetry = { lazyItems.retry() },
                    )
                }
            }
            items(count = rows.size, key = { "result:${rows[it].key}" }) { index ->
                val item = rows[index].item
                if (lazyItems.itemSnapshotList === snapshot &&
                    (!explicitAppend || (item == null && (firstLoaded < 0 || index < firstLoaded)))
                ) {
                    lazyItems[index]
                }
                if (item != null) {
                    itemContent(item, { pendingAppend = null }, maxCoverWidth)
                } else {
                    SearchItemPlaceholder(paging = lazyItems, poster = poster, maxCoverWidth = maxCoverWidth)
                }
            }
            when (lazyItems.loadState.append) {
                is LoadState.Loading ->
                    item(key = "search-append", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        }
                    }
                is LoadState.Error ->
                    item(key = "search-append-error", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            BrowsePageRetry { if (explicitAppend) requestAppend() else lazyItems.retry() }
                        }
                    }
                is LoadState.NotLoading -> {
                    if (explicitAppend && active && firstLoaded >= 0 && !appendState.endOfPaginationReached) {
                        item(key = "search-append-action", span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                TextButton(onClick = requestAppend) {
                                    Text(stringResource(R.string.home_search_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 初始状态与结果共用同一滚动容器。 */
@Composable
private fun SearchInitialList(
    header: @Composable (Int) -> Unit,
    poster: Boolean,
    gridState: LazyGridState,
    loading: Boolean,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = searchColumns(poster, maxWidth.value),
            state = rememberLoadingGridState(gridState, loading),
            userScrollEnabled = !loading,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = SEARCH_GRID_HORIZONTAL_PADDING_DP.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(SEARCH_GRID_SPACING_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(SEARCH_GRID_SPACING_DP.dp),
        ) {
            item(key = "search-controls", span = { GridItemSpan(maxLineSpan) }) { header(0) }
            if (loading) {
                item(key = "search-loading", span = { GridItemSpan(maxLineSpan) }) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                loadingSkeletonItems(grid = poster)
            }
        }
    }
}

@Composable
private fun searchColumns(
    poster: Boolean,
    availableWidth: Float,
): GridCells {
    val layout =
        resolveSearchGridLayout(
            poster = poster,
            fixed = MangaXPreferencesConfig.mGridColumns,
            fontScale = LocalDensity.current.fontScale,
            availableWidth = availableWidth,
            windowWidth = LocalConfiguration.current.screenWidthDp.toFloat(),
        )
    return GridCells.Fixed(layout.fixedColumns)
}

/** 占位保持与当前卡片一致的比例，避免一次组合全部空槽。 */
@Composable
private fun SearchItemPlaceholder(
    paging: LazyPagingItems<*>,
    poster: Boolean,
    maxCoverWidth: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        if (poster) {
            WorkGridPlaceholder(Modifier.wrapContentWidth().widthIn(max = maxCoverWidth))
        } else {
            WorkListCardPlaceholder()
        }
        if (paging.loadState.prepend is LoadState.Error) {
            BrowsePageRetry { paging.retry() }
        } else {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        }
    }
}
