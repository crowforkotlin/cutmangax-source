package com.crow.module_main.ui.compose.history

import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingSync
import com.crow.module_main.R
import com.crow.module_main.model.intent.MainIntent
import com.crow.module_main.model.resp.comic_history.ComicHistoryResult
import com.crow.module_main.model.resp.novel_history.NovelHistoryResult
import com.crow.module_main.ui.viewmodel.HistoryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.util.Locale
import java.util.TimeZone
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_book.R as bookR

/**
 * 浏览历史页的路由基串。
 *
 * 本页不接收参数（漫画 / 小说是同页内的两个 Tab，不是两套目的地），所以只有 BASE 没有 PATTERN：
 * NavHost 建图与导航用同一串。AppRoot 若同时引入了别的模块导出的 BASE，请用全限定名引用，
 * 避免几个 `BASE` 在同一个 import 列表里重名。
 */
const val BASE = "history"

/** 刷新兜底时长：回包一直不来时也要把头部收回去 */
private const val REFRESH_TIMEOUT_MS = 6000L

private class HistoryTabState {
    var refreshing by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var timeout: Job? = null

    fun finish(error: Boolean = false) {
        timeout?.cancel()
        timeout = null
        refreshing = false
        failed = error
    }
}

/**
 * 浏览历史页的 Compose Route：接管 [com.crow.module_main.ui.fragment.HistoryFragment] 的宿主职责，
 * 渲染交给 [HistoryScreen]。
 *
 * 数据仍是两处合并展示，分页与卡片都不重写：
 * - 服务端分页：漫画和轻小说复用分页规则，各自保留独立的数据流；
 * - 本机两张表：`comic_reader_table` 精确到页，`book_chapter_table` 是章级记录。
 *
 * 与 Fragment 版相比只换了宿主形态：
 * - 生命周期作用域由 [LaunchedEffect] / rememberCoroutineScope 承担（原来靠 repeatOnLifecycle + viewLifecycleOwner）；
 * - 原来通过 SideEffect 把「刷新入口 / 条目数」注册回 Fragment 的写法不再需要：两条分页流都在本函数里
 *   收集，刷新与判空直接读它们；判空用的条目数仍要落到 Compose 状态，否则错误回包里读到的是首次组合时的 0；
 * - 系统栏内边距不在这里加：本页挂在 [com.crow.cutmangax.ui.compose.AppRoot] 的 NavHost 上，
 *   外层 Scaffold 已经把 innerPadding 交给 NavHost 了。
 *
 * @param onLogin token 失效弹窗确认后的去向（旧实现跳 appMineLoginFragment）。登录页尚未迁成 Route，
 *   所以把跳转交回宿主；不传时确认只关弹窗，本页其余功能不受影响。
 */
@Composable
fun HistoryRoute(
    onBack: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onLogin: () -> Unit = {},
) {
    val account = MangaXPreferencesConfig.mCopyName
    androidx.compose.runtime.key(account) {
        val vm: HistoryViewModel = koinViewModel(key = "history:$account")
        AccountHistory(vm, account, onBack, onComicInfo, onNovelInfo, onLogin)
    }
}

@Composable
private fun AccountHistory(
    vm: HistoryViewModel,
    account: String,
    onBack: () -> Unit,
    onComicInfo: (String, String) -> Unit,
    onNovelInfo: (String, String) -> Unit,
    onLogin: () -> Unit,
) {
    val context = LocalContext.current
    // token 失效弹窗与兜底 SnackBar 都挂在宿主 View 上（旧实现用的 requireView()）
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    // 回到前台时重算自然日戳；时区/日期变化会更新标题，但不重排本机记录
    val configuration = LocalConfiguration.current
    val dayStamp = rememberHistoryDayStamp()
    val dateLabeler =
        remember(dayStamp.timeZoneId, configuration) {
            HistoryDateLabeler(
                timeZone = TimeZone.getTimeZone(dayStamp.timeZoneId),
                locale = Locale.getDefault(),
            )
        }

    // 页面状态：只有 Tab 要跨配置变更保留（Fragment 版存 onSaveInstanceState 的也是这一个值）。
    // 刷新 / 错误态刻意不保留：恢复成「正在刷新」会让下拉圈一直转下去
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val comicState = remember { HistoryTabState() }
    val novelState = remember { HistoryTabState() }
    val currentState = if (selectedTab == 0) comicState else novelState
    val comicListState = rememberLazyListState()
    val novelListState = rememberLazyListState()

    // 本机记录直接由 Compose 渲染（旧实现同样不走 adapter：没有作者 / 热度 / 封面，套服务端卡片会留白）
    var local by remember(vm) { mutableStateOf(vm.localSnapshot) }
    val localComicItems = local?.mComics.orEmpty()
    val localNovelItems = local?.mNovels.orEmpty()
    var localBusy by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<LocalDeleteRequest?>(null) }
    var pendingClearTab by remember { mutableStateOf<Int?>(null) }

    // 两条服务端分页流。HistoryViewModel 里它们是普通字段而不是 State，
    // 所以意图处理完必须写回 Compose 状态，否则分页流就绪后不会触发重新组合
    var comicPager by remember(vm) { mutableStateOf(vm.mComicHistoryFlowPager) }
    var novelPager by remember(vm) { mutableStateOf(vm.mNovelHistoryFlowPager) }

    // 已加载的服务端条目数：错误回包要靠它判断「是不是真的一条数据都没有」
    var comicCount by remember { mutableStateOf(0) }
    var novelCount by remember { mutableStateOf(0) }

    // 两条分页流都在这里收集。切 Tab 只换「画哪一个列表」，分页的已加载页不会被重来一遍
    val comicFlow = comicPager
    val comicItems: LazyPagingItems<ComicHistoryResult>? =
        if (comicFlow != null) comicFlow.collectAsLazyPagingItems() else null
    val novelFlow = novelPager
    val novelItems: LazyPagingItems<NovelHistoryResult>? =
        if (novelFlow != null) novelFlow.collectAsLazyPagingItems() else null

    SideEffect {
        comicCount = comicItems?.itemCount ?: 0
        novelCount = novelItems?.itemCount ?: 0
    }

    /**
     * 开两条服务端分页流。
     *
     * 两个意图一起投递：Tab 顺序无关，两边都先开好，切 Tab 时不必再等一次网络往返。
     *
     * 旧实现在 onEndAction 里还写了一次「按本机 uuid 过滤服务端记录」的 map，但那个 lambda 的返回值
     * 被 `dispatcher(intent, onEndAction: () -> Unit)` 丢掉了，过滤从未生效：同一本书本机一条、
     * 服务端一条，会重复出现。这里保持现状不接过滤——接上等于改分页行为，要去重得单独改分页层。
     */
    fun startPaging() {
        vm.input(MainIntent.GetComicHistory()) {
            comicPager = vm.mComicHistoryFlowPager
        }
        vm.input(MainIntent.GetNovelHistory()) {
            novelPager = vm.mNovelHistoryFlowPager
        }
    }

    /**
     * 读本机阅读记录并刷新本机段。
     *
     * @param startPagingAfter 首次进入时为 true：本机记录就绪后才开分页。本机段在列表上方，
     *   晚一步出现会把用户正在看的内容整体下推，所以顺序不能反。
     */
    var localRead by remember { mutableStateOf<Job?>(null) }

    fun loadLocalRecords(
        startPagingAfter: Boolean = false,
        returning: Boolean = false,
    ) {
        localRead?.cancel()
        localRead =
            scope.launch {
                // 读库失败不该让整页停在下拉刷新状态，退化成「没有本机记录」
                val snapshot =
                    withContext(Dispatchers.IO) {
                        runCatching { readLocalRecords(account) }.getOrNull()
                    }
                if (account != MangaXPreferencesConfig.mCopyName) return@launch
                val previous = local
                if (snapshot != null) {
                    vm.localSnapshot = snapshot
                    local = snapshot
                }
                if (returning) {
                    if (needsHistoryRefresh(previous?.mComics, snapshot?.mComics, comicItems?.itemCount ?: 0)) {
                        comicItems?.refresh()
                    }
                    if (needsHistoryRefresh(previous?.mNovels, snapshot?.mNovels, novelItems?.itemCount ?: 0)) {
                        novelItems?.refresh()
                    }
                }
                if (startPagingAfter) startPaging()
            }
    }

    /**
     * 删除一条本机阅读记录。
     *
     * 本机历史就是阅读进度本身（漫画是页级表 + 章表，小说是章表 + MMKV 里的卷内位置），
     * 所以三处一起删；待同步的进度也要撤掉，否则下次同步会把旧进度重新写回服务端。
     * 服务端历史没有删除接口，这里只动本机数据。
     */
    fun deleteLocalRecord(request: LocalDeleteRequest) {
        if (localBusy) return
        localBusy = true
        scope.launch {
            val ok =
                runLocalHistoryAction {
                    val item = request.item
                    val path = item.mPathWord.orEmpty()
                    if (request.novel) {
                        ReadingSync.clearBook(account, novel = true, path = path)
                        val guestPaths = if (account.isEmpty()) localNovelItems.mapNotNull { it.mPathWord } else emptyList()
                        NovelProgressStore.clearBook(account, path, guestPaths)
                        appMangaXDatabase.mChapterDao.deleteByBook(account, item.mUuid, BookType.NOVEL)
                    } else {
                        ReadingSync.clearBook(account, novel = false, path = path)
                        appMangaXDatabase.mComicDao.deleteByComic(account, item.mUuid)
                        appMangaXDatabase.mChapterDao.deleteByBook(account, item.mUuid, BookType.COMIC)
                    }
                }
            localBusy = false
            if (account != MangaXPreferencesConfig.mCopyName) return@launch
            if (!ok) {
                toast(context.getString(R.string.main_history_local_clear_failed))
                return@launch
            }
            toast(context.getString(R.string.main_history_local_deleted))
            loadLocalRecords()
        }
    }

    /** 清空当前类型在本机的全部阅读记录；与设置页「清除本地阅读缓存」共用同一组表与同步状态。 */
    fun clearLocalRecords(novel: Boolean) {
        if (localBusy) return
        localBusy = true
        scope.launch {
            val ok =
                runLocalHistoryAction {
                    ReadingSync.clear(account, novel = novel)
                    if (novel) {
                        NovelProgressStore.clearAccount(account)
                        appMangaXDatabase.mChapterDao.clearByType(account, BookType.NOVEL)
                    } else {
                        appMangaXDatabase.mComicDao.clearForAccount(account)
                        appMangaXDatabase.mChapterDao.clearByType(account, BookType.COMIC)
                    }
                }
            localBusy = false
            if (account != MangaXPreferencesConfig.mCopyName) return@launch
            if (!ok) {
                toast(context.getString(R.string.main_history_local_clear_failed))
                return@launch
            }
            toast(context.getString(R.string.main_history_local_cleared))
            loadLocalRecords()
        }
    }

    /**
     * 下拉刷新 / 错误重试。
     *
     * 用 refresh() 而不是 retry()：retry() 只在分页源处于失败态时才重拉，
     * 列表正常时下拉会被静默忽略（只能等兜底计时器收圈，内容并没有刷新）。
     */
    fun beginRefresh(state: HistoryTabState) {
        state.timeout?.cancel()
        state.refreshing = true
        state.failed = false
        state.timeout =
            scope.launch {
                delay(REFRESH_TIMEOUT_MS)
                state.refreshing = false
            }
    }

    fun refresh() {
        beginRefresh(currentState)
        if (selectedTab == 0) comicItems?.refresh() else novelItems?.refresh()
        loadLocalRecords(startPagingAfter = comicPager == null || novelPager == null)
    }

    fun onLoadError(
        state: HistoryTabState,
        code: Int,
        msg: String?,
    ) {
        // 回包归属由发起请求的分页源确定，不随当前选中的标签变化。
        val empty =
            if (state === comicState) {
                comicCount + local?.mComics.orEmpty().size == 0
            } else {
                novelCount + local?.mNovels.orEmpty().size == 0
            }
        state.finish(error = empty)
        hostView.processTokenError(code, msg) { onLogin() }
    }

    var lookup by remember { mutableStateOf<Job?>(null) }

    fun selectTab(index: Int) {
        if (selectedTab == index) return
        lookup?.cancel()
        selectedTab = index
    }

    fun openLocal(
        item: LocalHistoryItem,
        page: Int,
    ) {
        if (page != selectedTab || item.mAccount != MangaXPreferencesConfig.mCopyName) return
        lookup?.cancel()
        val appContext = context.applicationContext
        val known =
            resolveHistoryPath(item.mPathWord, item.mUuid) {
                if (page == 0) {
                    comicItems
                        ?.itemSnapshotList
                        ?.items
                        .orEmpty()
                        .asSequence()
                        .map { it.mComic.mUUID to it.mComic.mPathWord }
                } else {
                    novelItems
                        ?.itemSnapshotList
                        ?.items
                        .orEmpty()
                        .asSequence()
                        .map { it.mBook.mUUID to it.mBook.mPathWord }
                }
            }
        lookup =
            scope.launch {
                val path =
                    known ?: withContext(Dispatchers.IO) {
                        val cached =
                            if (page == 0) {
                                ComicDownloadStore.readPathWord(appContext, item.mUuid)
                            } else {
                                NovelDownloadStore.findPathWordByUuid(appContext, item.mUuid)
                            }
                        historyPath(cached)
                    }
                if (page != selectedTab || item.mAccount != MangaXPreferencesConfig.mCopyName) return@launch
                when {
                    path == null -> toast(context.getString(UiR.string.base_ui_no_link, item.mName))
                    page == 0 -> onComicInfo(item.mName, path)
                    else -> onNovelInfo(item.mName, path)
                }
            }
    }

    // 刷新计时器挂在组合上：离开页面时把还在跑的兜底协程停掉
    DisposableEffect(Unit) {
        onDispose {
            comicState.timeout?.cancel()
            novelState.timeout?.cancel()
        }
    }

    // 意图输出分发（对应 Fragment 的 onOutput）：漫画 / 小说两个意图都要接。
    // 两个分页源并行加载，各自结束刷新。
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is MainIntent.GetComicHistory ->
                    intent.mViewState
                        .doOnError { code, msg -> onLoadError(comicState, code, msg) }
                        .doOnSuccess { comicState.finish() }

                is MainIntent.GetNovelHistory ->
                    intent.mViewState
                        .doOnError { code, msg -> onLoadError(novelState, code, msg) }
                        .doOnSuccess { novelState.finish() }
            }
        }
    }

    // 首次进入：首帧直接转圈，等第一条数据或错误回包再停（对应 onViewCreated 里的 mState 赋值）
    LaunchedEffect(vm) {
        if (comicPager == null || novelPager == null) {
            beginRefresh(comicState)
            beginRefresh(novelState)
            loadLocalRecords(startPagingAfter = true)
        } else {
            // 返回时先展示同一份分页和本机快照，避免首帧空列表重置滚动位置。
            loadLocalRecords(returning = true)
        }
    }

    HistoryScreen(
        state =
            HistoryUiState(
                selectedTab = selectedTab,
                isRefreshing = currentState.refreshing,
                isError = currentState.failed,
                canClearLocal =
                    !localBusy &&
                        (if (selectedTab == 0) localComicItems.isNotEmpty() else localNovelItems.isNotEmpty()),
            ),
        onBack = onBack,
        onTabSelected = { selectTab(it) },
        onRetry = { refresh() },
        onClearLocal = { pendingClearTab = selectedTab },
        list = {
            // 漫画 / 小说两页按左右滑动切换，方向随标签下标
            TabSlideContent(selectedIndex = selectedTab, modifier = Modifier.fillMaxSize()) { page ->
                HistoryList(
                    selectedTab = page,
                    listState = if (page == 0) comicListState else novelListState,
                    dayStamp = dayStamp,
                    dateLabeler = dateLabeler,
                    comicPaging = comicItems,
                    novelPaging = novelItems,
                    localComicItems = localComicItems,
                    localNovelItems = localNovelItems,
                    isRefreshing = if (page == 0) comicState.refreshing else novelState.refreshing,
                    onRefresh = { if (page == selectedTab) refresh() },
                    onLocalComic = { openLocal(it, page) },
                    onLocalNovel = { openLocal(it, page) },
                    onLocalDeleteComic = { item ->
                        if (!localBusy) pendingDelete = LocalDeleteRequest(item, novel = false)
                    },
                    onLocalDeleteNovel = { item ->
                        if (!localBusy) pendingDelete = LocalDeleteRequest(item, novel = true)
                    },
                    onComic = { name, path ->
                        if (page == selectedTab && account == MangaXPreferencesConfig.mCopyName) {
                            lookup?.cancel()
                            onComicInfo(name, path)
                        }
                    },
                    onNovel = { name, path ->
                        if (page == selectedTab && account == MangaXPreferencesConfig.mCopyName) {
                            lookup?.cancel()
                            onNovelInfo(name, path)
                        }
                    },
                )
            }
        },
    )

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.main_history_delete_local)) },
            text = { Text(text = stringResource(R.string.main_history_delete_local_ask, target.item.mName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        deleteLocalRecord(target)
                    },
                ) {
                    Text(text = stringResource(baseR.string.base_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(baseR.string.base_action_cancel))
                }
            },
        )
    }
    pendingClearTab?.let { tab ->
        val novel = tab == 1
        AlertDialog(
            onDismissRequest = { pendingClearTab = null },
            title = {
                Text(
                    text =
                        stringResource(
                            if (novel) R.string.main_history_clear_local_novel else R.string.main_history_clear_local_comic,
                        ),
                )
            },
            text = {
                Text(
                    text =
                        stringResource(
                            if (novel) baseR.string.base_ui_clear_novel_ask else baseR.string.base_ui_clear_comic_ask,
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingClearTab = null
                        clearLocalRecords(novel)
                    },
                ) {
                    Text(text = stringResource(baseR.string.base_action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearTab = null }) {
                    Text(text = stringResource(baseR.string.base_action_cancel))
                }
            },
        )
    }
}

/**
 * 窗口重新获得焦点（重返前台）时重算今天/昨天，系统时区或日期变化后分组标题随之刷新。
 * 只更新状态，不扫描列表；用 ViewTreeObserver 避免依赖额外生命周期组件，兼容 API 23。
 */
@Composable
private fun rememberHistoryDayStamp(): HistoryDayStamp {
    val view = LocalView.current
    var stamp by remember {
        mutableStateOf(historyDayStamp(System.currentTimeMillis(), TimeZone.getDefault()))
    }
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener =
            ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                if (hasFocus) {
                    val next = historyDayStamp(System.currentTimeMillis(), TimeZone.getDefault())
                    if (next != stamp) stamp = next
                }
            }
        observer.addOnWindowFocusChangeListener(listener)
        onDispose {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
        }
    }
    return stamp
}

/**
 * 列表宿主：漫画 / 小说两个 Tab 各一套 LazyColumn，共用同一份卡片与页脚。
 *
 * 两份滚动状态在动画容器外 remember：切 Tab 只是换「画哪一个 LazyColumn」，[LazyListState] 对象一直活着，
 * 位置不会被重置（书架页 BookshelfRoute 的网格 / 单列也是这个做法）。两份分页数据在 Route 里同时收集，
 * 所以切换时也不会重新拉第一页。
 *
 * 下拉刷新仍用 [PullToRefreshBox]：列表本身是 Compose 的 LazyColumn，嵌套滚动能正常传上来；
 * 换成 View 层 SmartRefreshLayout 反而要把列表退回到 AndroidView + RecyclerView。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryList(
    selectedTab: Int,
    listState: LazyListState,
    dayStamp: HistoryDayStamp,
    dateLabeler: HistoryDateLabeler,
    comicPaging: LazyPagingItems<ComicHistoryResult>?,
    novelPaging: LazyPagingItems<NovelHistoryResult>?,
    localComicItems: List<LocalHistoryItem>,
    localNovelItems: List<LocalHistoryItem>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLocalComic: (LocalHistoryItem) -> Unit,
    onLocalNovel: (LocalHistoryItem) -> Unit,
    onLocalDeleteComic: (LocalHistoryItem) -> Unit,
    onLocalDeleteNovel: (LocalHistoryItem) -> Unit,
    onComic: (name: String, pathword: String) -> Unit,
    onNovel: (name: String, pathword: String) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (selectedTab == 0) {
            ComicHistoryList(
                paging = comicPaging,
                listState = listState,
                dayStamp = dayStamp,
                dateLabeler = dateLabeler,
                localItems = localComicItems,
                onLocalClick = onLocalComic,
                onLocalDelete = onLocalDeleteComic,
                onComic = onComic,
            )
        } else {
            NovelHistoryList(
                paging = novelPaging,
                listState = listState,
                dayStamp = dayStamp,
                dateLabeler = dateLabeler,
                localItems = localNovelItems,
                onLocalClick = onLocalNovel,
                onLocalDelete = onLocalDeleteNovel,
                onNovel = onNovel,
            )
        }
    }
}

/**
 * 漫画 Tab：本机记录在上、服务端分页在下。
 *
 * 服务端流还没就绪时（首帧本机记录刚读完、分页刚开）只画本机那一段，
 * 不整屏占位：本机记录本身就是可点的内容。
 */
@Composable
private fun ComicHistoryList(
    paging: LazyPagingItems<ComicHistoryResult>?,
    listState: LazyListState,
    dayStamp: HistoryDayStamp,
    dateLabeler: HistoryDateLabeler,
    localItems: List<LocalHistoryItem>,
    onLocalClick: (LocalHistoryItem) -> Unit,
    onLocalDelete: (LocalHistoryItem) -> Unit,
    onComic: (name: String, pathword: String) -> Unit,
) {
    val groups = rememberLocalHistoryGroups(localItems, dayStamp.timeZoneId)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
    ) {
        localHistorySection(
            groups = groups,
            stamp = dayStamp,
            dateLabeler = dateLabeler,
            onLocalClick = onLocalClick,
            onLocalDelete = onLocalDelete,
        )
        if (paging != null) {
            cloudHistoryHeader(paging)
            items(
                count = paging.itemCount,
                key =
                    paging.itemKey { item ->
                        val comic = item.mComic
                        val id = comic.mPathWord.ifBlank { comic.mUUID.orEmpty() }
                        "comic-${id.ifBlank { comic.hashCode().toString() }}"
                    },
            ) { index ->
                val item = paging[index]
                if (item != null) {
                    val comic = item.mComic
                    HistoryCard(
                        state =
                            HistoryCardUiState(
                                name = comic.mName,
                                author =
                                    stringResource(
                                        bookR.string.book_author,
                                        comic.mAuthor.joinToString { it.mName },
                                    ),
                                hot =
                                    stringResource(
                                        bookR.string.book_hot,
                                        formatHotValue(comic.mPopular),
                                    ),
                                time =
                                    stringResource(
                                        bookR.string.book_update,
                                        comic.mDatetimeUpdated.orEmpty(),
                                    ),
                                readed =
                                    stringResource(
                                        bookR.string.book_readed_chapter,
                                        fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                                    ),
                                lastest =
                                    stringResource(
                                        bookR.string.book_new_chapter,
                                        comic.mLastChapterName.orEmpty(),
                                    ),
                                cover = comic.mCover.orEmpty(),
                            ),
                        onClick = { onComic(comic.mName, comic.mPathWord) },
                    )
                } else {
                    HistoryPlaceholder(paging)
                }
            }
            item { HistoryFooter(paging) }
        }
    }
}

/** 小说 Tab：与本机小说段（章级记录）拼在一起，与漫画 Tab 同构 */
@Composable
private fun NovelHistoryList(
    paging: LazyPagingItems<NovelHistoryResult>?,
    listState: LazyListState,
    dayStamp: HistoryDayStamp,
    dateLabeler: HistoryDateLabeler,
    localItems: List<LocalHistoryItem>,
    onLocalClick: (LocalHistoryItem) -> Unit,
    onLocalDelete: (LocalHistoryItem) -> Unit,
    onNovel: (name: String, pathword: String) -> Unit,
) {
    val groups = rememberLocalHistoryGroups(localItems, dayStamp.timeZoneId)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
    ) {
        localHistorySection(
            groups = groups,
            stamp = dayStamp,
            dateLabeler = dateLabeler,
            onLocalClick = onLocalClick,
            onLocalDelete = onLocalDelete,
        )
        if (paging != null) {
            cloudHistoryHeader(paging)
            items(
                count = paging.itemCount,
                key =
                    paging.itemKey { item ->
                        val book = item.mBook
                        val id = book.mPathWord.ifBlank { book.mUUID.orEmpty() }
                        "novel-${id.ifBlank { book.hashCode().toString() }}"
                    },
            ) { index ->
                val item = paging[index]
                if (item != null) {
                    val novel = item.mBook
                    HistoryCard(
                        state =
                            HistoryCardUiState(
                                name = novel.mName.orEmpty(),
                                author =
                                    stringResource(
                                        bookR.string.book_author,
                                        novel.mAuthor.joinToString { it.mName },
                                    ),
                                hot =
                                    stringResource(
                                        bookR.string.book_hot,
                                        formatHotValue(novel.mPopular),
                                    ),
                                time =
                                    stringResource(
                                        bookR.string.book_update,
                                        novel.mDatetimeUpdated.orEmpty(),
                                    ),
                                readed =
                                    stringResource(
                                        bookR.string.book_readed_chapter,
                                        fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                                    ),
                                lastest =
                                    stringResource(
                                        bookR.string.book_new_chapter,
                                        novel.mLastChapterName.orEmpty(),
                                    ),
                                cover = novel.mCover.orEmpty(),
                            ),
                        onClick = { onNovel(novel.mName.orEmpty(), novel.mPathWord) },
                    )
                } else {
                    HistoryPlaceholder(paging)
                }
            }
            item { HistoryFooter(paging) }
        }
    }
}

// 空行也要占用卡片高度，否则 LazyColumn 会一次组合所有空行并连续请求到首页。
@Composable
private fun HistoryPlaceholder(paging: LazyPagingItems<*>) {
    val cover = with(LocalDensity.current) { appComicCardWidth.toDp() }
    Box(
        Modifier.fillMaxWidth().height(cover * (4f / 3f) + 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (paging.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { paging.retry() }) {
                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
            }
        } else {
            CircularProgressIndicator(Modifier.size(24.dp))
        }
    }
}

/** 分页页脚：加载中转圈 / 失败重试；既没加载中也没失败时什么都不画 */
@Composable
private fun HistoryFooter(paging: LazyPagingItems<*>) {
    val append = paging.loadState.append
    if (append !is LoadState.Loading && append !is LoadState.Error) return
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
        contentAlignment = Alignment.Center,
    ) {
        when (append) {
            is LoadState.Loading ->
                CircularProgressIndicator(
                    modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                )
            is LoadState.Error ->
                TextButton(onClick = { paging.retry() }) {
                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                }
        }
    }
}

/** 本机记录的一次读取结果 */
internal data class LocalHistorySnapshot(
    val mComics: List<LocalHistoryItem>,
    val mNovels: List<LocalHistoryItem>,
)

/** 待确认删除的本机记录；novel 决定删哪一套表。 */
private data class LocalDeleteRequest(
    val item: LocalHistoryItem,
    val novel: Boolean,
)

/** 本机历史写库失败时返回 false；协程取消必须继续抛出，不能当成普通失败。 */
private suspend fun runLocalHistoryAction(block: () -> Unit): Boolean =
    withContext(Dispatchers.IO) {
        try {
            block()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

/**
 * 读本机阅读记录。必须在 IO 线程调用：Room 这里是同步接口。
 *
 * 漫画用 `comic_reader_table`（页级 + 精确时间），书名 / 章节名从章表补；
 * 小说只有章表（阅读器不写 reader_table），时间用章表的 `update_at`。
 * 不在这里逐行去下载目录反查 pathword：那要扫每本书的每章目录，行数一多整页都会卡，跳转时再查一次就够。
 */
private fun readLocalRecords(account: String): LocalHistorySnapshot {
    // 章表里既有书名也有章节名，reader_table 只有 uuid，展示时要靠它补
    val chapters = appMangaXDatabase.mChapterDao.forAccount(account)
    val comicChapters = chapters.filter { it.mChapterType == BookType.COMIC }.associateBy { it.mBookUuid }
    val comics =
        appMangaXDatabase.mComicDao
            .getComicsByAccountOrdered(account)
            .map { reader ->
                val book = comicChapters[reader.mComicUUID]
                // 章名只有在本机章表记的正是这一章时才对得上；对不上就只显示页码，
                // 免得把「第 N 页」配到别的章节名上
                val chapterName =
                    if (book != null && book.mChapterCurrentUuid == reader.mChapterUUID) {
                        book.mChapterName
                    } else {
                        ""
                    }
                LocalHistoryItem(
                    mUuid = reader.mComicUUID,
                    mPathWord = book?.mPathWord,
                    mAccount = account,
                    mName = book?.mBookName?.takeIf { it.isNotBlank() } ?: shortUuid(reader.mComicUUID),
                    mChapterName = chapterName,
                    mPage = reader.mChapterPagePosition,
                    mUpdatedAt = reader.mUpdatedAt.time,
                )
            }
    val novels =
        chapters
            .filter { it.mChapterType == BookType.NOVEL }
            .sortedByDescending { it.mUpdatedAt.time }
            .map { chapter ->
                LocalHistoryItem(
                    mUuid = chapter.mBookUuid,
                    mPathWord = chapter.mPathWord,
                    mAccount = account,
                    mName = chapter.mBookName.ifBlank { shortUuid(chapter.mBookUuid) },
                    mChapterName = chapter.mChapterName,
                    // 小说只有章级记录，没有页级进度
                    mPage = -1,
                    mUpdatedAt = chapter.mUpdatedAt.time,
                )
            }
    return LocalHistorySnapshot(mComics = comics, mNovels = novels)
}

/** 书名缺失时退化用 uuid 前几位，不让整行消失 */
private fun shortUuid(uuid: String): String = if (uuid.length > 8) "${uuid.take(8)}…" else uuid
