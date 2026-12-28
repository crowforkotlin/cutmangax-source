package com.crow.module_home.ui.compose

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.application.networkHint
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.appDp10
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.animation.TabSlideContent
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.resp.search.SearchResult
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.ui.helper.SearchHistoryStore
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_anime.R as animeR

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
) {
    val vm: HomeViewModel = koinViewModel()
    // 番剧搜索在番剧模块自己的 ViewModel 上（mSearchPageFlow），三个标签共用这一个搜索页
    val animeVm: AnimeViewModel = koinViewModel()
    val context = LocalContext.current

    // 关键词、当前 Tab、筛选条件都要跨进程/返回恢复：从详情页返回时页面会重建，
    // 用 remember 会让「在轻小说 Tab 点进详情、返回后跳回漫画 Tab」，输入的关键词也会丢
    var keyword by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var comicFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    var novelFilterIndex by rememberSaveable { mutableIntStateOf(0) }
    val comicSelected = comicFilters()[comicFilterIndex.coerceIn(0, comicFilters().lastIndex)]
    val novelSelected = novelFilters()[novelFilterIndex.coerceIn(0, novelFilters().lastIndex)]
    // 最近搜索只存本机并按账号分区；以 historyAccount 为 key，登录/登出切换账号时立即重建状态
    // 并读取新账号分区。旧组合里的回调捕获的是旧账号与旧状态对象，不会写入新账号或覆盖新界面。
    var history by remember(historyAccount) { mutableStateOf(SearchHistoryStore.load(historyAccount)) }
    // 开关同样按账号分区读取，切换账号时与历史列表一起重建，界面立即同步
    var historyEnabled by remember(historyAccount) { mutableStateOf(SearchHistoryStore.isHistoryEnabled(historyAccount)) }

    // 提示文案：null 表示不显示；首次进入给引导文案，查无结果换成空结果文案
    val guideTips = stringResource(R.string.home_search_tips)
    var comicTips by remember { mutableStateOf<String?>(null) }
    var novelTips by remember { mutableStateOf<String?>(null) }
    var animeTips by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // 从详情返回时 VM 里可能已经有结果，这时不能再盖上引导文案，否则结果被挡住
        if (vm.mComicSearchFlowPage == null) comicTips = guideTips
        if (vm.mNovelSearchFlowPage == null) novelTips = guideTips
        if (animeVm.mSearchPageFlow == null) animeTips = guideTips
    }

    // 「这一次搜索」的门：Pager 每页加载成功都会发一次意图结果，没有这个门
    // 后续页会覆盖提示文案，与旧 Fragment 的 mSearching 门同一个作用
    var comicSearched by remember { mutableStateOf(false) }
    var novelSearched by remember { mutableStateOf(false) }
    var animeSearched by remember { mutableStateOf(false) }

    // 搜索序号：每次提交 +1。列表宿主用它做 key —— 换一次搜索就重建收集器、
    // 并把网格滚回顶部；切 Tab 时序号不变，配合 VM 分页流的 cachedIn 缓存，
    // 切回来只是重放已加载的页，既不会重新请求也不会闪
    var comicSearchSeq by remember { mutableIntStateOf(0) }
    var novelSearchSeq by remember { mutableIntStateOf(0) }
    var animeSearchSeq by remember { mutableIntStateOf(0) }

    // 滚动位置留在宿主层：列表随 Tab 离开组合时位置还在
    val comicGridState = rememberLazyGridState()
    val novelGridState = rememberLazyGridState()
    val animeGridState = rememberLazyGridState()
    LaunchedEffect(comicSearchSeq) { if (comicSearchSeq > 0) comicGridState.scrollToItem(0) }
    LaunchedEffect(novelSearchSeq) { if (novelSearchSeq > 0) novelGridState.scrollToItem(0) }
    LaunchedEffect(animeSearchSeq) { if (animeSearchSeq > 0) animeGridState.scrollToItem(0) }

    // 每个 Tab 最后一次真正发出去的关键词：切 Tab 时用它判断要不要把同一个词自动搜一遍。
    // 必须 rememberSaveable：从详情页返回时页面会重建，用 remember 会变成 null，
    // 于是「搜索 → 进详情 → 返回 → 切另一个 Tab」就不会自动搜了
    var comicLastKeyword by rememberSaveable { mutableStateOf<String?>(null) }
    var novelLastKeyword by rememberSaveable { mutableStateOf<String?>(null) }
    var animeLastKeyword by rememberSaveable { mutableStateOf<String?>(null) }

    // 限流（HTTP 200 + code 210）不会走 Error：信封里 mResults 为空、mTotal 为 0，
    // 只看总数会把「服务器拒绝」显示成「查无结果」。列表宿主盯第一页的加载状态，
    // 出错时上报原因：提示文案让位，错误消息和重试按钮由列表中央展示。
    var comicLoadError by remember { mutableStateOf<String?>(null) }
    var novelLoadError by remember { mutableStateOf<String?>(null) }
    var animeLoadError by remember { mutableStateOf<String?>(null) }
    // 节流记录：只在同一查询签名的 800ms 连点内拦截，改词后立即回车不吞请求
    var lastSubmitAt by remember { mutableLongStateOf(0L) }
    var lastSubmittedSignature by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is HomeIntent.SearchComic ->
                    intent.mViewState
                        .doOnError { _, msg ->
                            // 撤掉搜索中的门，否则下一次提交的首个结果会被吞掉；
                            // 提示优先用服务器原话（限流 / 超时的具体原因），没有再退回通用文案
                            comicSearched = false
                            comicTips = null
                            (intent.mViewState as? BaseViewState.Error)?.showOnce {
                                toast(msg?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_unknow_error))
                            }
                        }.doOnSuccess {
                            // doOnSuccess 在每次页面加载都会触发，用 searched 标记只认第一次；
                            // 不能在这里写 return@doOnSuccess：fun interface SAM lambda 里的
                            // 带标签 return 会让 Kotlin 生成 NON_LOCAL_RETURN 合成类，R8 转 dex 失败。
                            // loadError 非空说明第一页实际是错误（如限流），提示文案由
                            // onLoadError 回调设置，这里不再用空结果文案覆盖它。
                            if (comicSearched) {
                                comicSearched = false
                                if (comicLoadError == null) {
                                    comicTips =
                                        if ((intent.searchComicResp?.mTotal ?: 0) == 0) {
                                            context.getString(R.string.home_saerch_null_result)
                                        } else {
                                            null
                                        }
                                }
                            }
                        }

                is HomeIntent.SearchNovel ->
                    intent.mViewState
                        .doOnError { _, msg ->
                            novelSearched = false
                            novelTips = null
                            (intent.mViewState as? BaseViewState.Error)?.showOnce {
                                toast(msg?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_unknow_error))
                            }
                        }.doOnSuccess {
                            // 同漫画：searched 标记只认第一次页面加载
                            if (novelSearched) {
                                novelSearched = false
                                if (novelLoadError == null) {
                                    novelTips =
                                        if ((intent.searchNovelResp?.mTotal ?: 0) == 0) {
                                            context.getString(R.string.home_saerch_null_result)
                                        } else {
                                            null
                                        }
                                }
                            }
                        }

                else -> Unit
            }
        }
    }

    LaunchedEffect(animeVm) {
        animeVm.output { intent ->
            when (intent) {
                is AnimeIntent.AnimeSearchIntent ->
                    intent.mViewState
                        .doOnError { _, msg ->
                            animeSearched = false
                            animeTips = null
                            (intent.mViewState as? BaseViewState.Error)?.showOnce {
                                toast(msg?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_unknow_error))
                            }
                        }.doOnSuccess {
                            // 同漫画 / 轻小说：searched 门只认首次成功回包，后续分页不覆盖提示
                            if (animeSearched) {
                                animeSearched = false
                                if (animeLoadError == null) {
                                    animeTips =
                                        if ((intent.searchResp?.mTotal ?: 0) == 0) {
                                            context.getString(R.string.home_saerch_null_result)
                                        } else {
                                            null
                                        }
                                }
                            }
                        }

                else -> Unit
            }
        }
    }

    /**
     * 漫画搜索：空关键词不发请求，与旧版一致。
     *
     * 筛选条件作为参数传进来，而不是在函数里读 `comicSelected`：点芯片时先改索引、
     * 同一帧里再提交，用状态读到的还是旧值（会搜成上一个字段）。
     */
    fun runComicSearch(type: String) {
        if (keyword.isEmpty()) return
        history = SearchHistoryStore.add(historyAccount, keyword)
        lastSubmitAt = SystemClock.elapsedRealtime()
        lastSubmittedSignature = "0|$keyword|$type"
        comicSearched = true
        comicTips = null
        // 清掉上一次搜索的第一页错误状态，否则这次真查无结果时
        // doOnSuccess 会因为 loadError 残留而不显示空结果文案
        comicLoadError = null
        comicLastKeyword = keyword
        vm.input(HomeIntent.SearchComic(keyword, type))
        // 序号 +1 让列表宿主重建收集器并回到顶部；分页流本身直接从 VM 读，不经过本页状态
        comicSearchSeq++
    }

    /** 轻小说搜索：同漫画，筛选条件显式传入 */
    fun runNovelSearch(type: String) {
        if (keyword.isEmpty()) return
        history = SearchHistoryStore.add(historyAccount, keyword)
        lastSubmitAt = SystemClock.elapsedRealtime()
        lastSubmittedSignature = "1|$keyword|$type"
        novelSearched = true
        novelTips = null
        novelLoadError = null
        novelLastKeyword = keyword
        vm.input(HomeIntent.SearchNovel(keyword, type))
        novelSearchSeq++
    }

    /** 番剧搜索：接口只有关键词，没有字段筛选 */
    fun runAnimeSearch() {
        if (keyword.isEmpty()) return
        history = SearchHistoryStore.add(historyAccount, keyword)
        lastSubmitAt = SystemClock.elapsedRealtime()
        lastSubmittedSignature = "2|$keyword|"
        animeSearched = true
        animeTips = null
        animeLoadError = null
        animeLastKeyword = keyword
        animeVm.input(AnimeIntent.AnimeSearchIntent(keyword))
        animeSearchSeq++
    }

    val submitComic: () -> Unit = { runComicSearch(comicSelected.value) }
    val submitNovel: () -> Unit = { runNovelSearch(novelSelected.value) }
    val submitAnime: () -> Unit = { runAnimeSearch() }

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
        val leavingTabSearched =
            when (tab) {
                0 -> comicLastKeyword == keyword
                1 -> novelLastKeyword == keyword
                else -> animeLastKeyword == keyword
            }
        // 目标页还没有这次关键词的结果（从没搜过 / VM 被回收后重建）时，即使离开页没搜过也补一次
        val targetHasNoResult =
            when (target) {
                0 -> vm.mComicSearchFlowPage == null
                1 -> vm.mNovelSearchFlowPage == null
                else -> animeVm.mSearchPageFlow == null
            }
        tab = target
        if (keyword.isEmpty() || !(leavingTabSearched || targetHasNoResult)) return
        // 目标标签已经用同一个词搜过就保留现有结果，不重复请求
        when (target) {
            0 -> if (comicLastKeyword != keyword) runComicSearch(comicSelected.value)
            1 -> if (novelLastKeyword != keyword) runNovelSearch(novelSelected.value)
            else -> if (animeLastKeyword != keyword) runAnimeSearch()
        }
    }

    // 提交节流：只拦 800ms 内重复提交同一查询签名的连点、连按回车。
    // 不用 BaseEvent.getSIngleInstance() 那套全局间隔：它被全应用共用，别的页面点一下就会刷新
    // 它的时间戳，把本页的提交直接吞掉（实机表现就是「搜索按钮点了没反应」）
    val throttleSubmit: (() -> Unit) -> Unit = { action ->
        val signature =
            when (tab) {
                0 -> "0|$keyword|${comicSelected.value}"
                1 -> "1|$keyword|${novelSelected.value}"
                else -> "2|$keyword|"
            }
        val now = SystemClock.elapsedRealtime()
        if (lastSubmittedSignature != signature || now - lastSubmitAt > 800L) {
            action()
        }
    }

    /** 点最近搜索：填回输入框并按当前标签提交 */
    val submitHistory: (String) -> Unit = { entry ->
        keyword = entry
        throttleSubmit(submitCurrent)
    }
    val removeHistory: (String) -> Unit = { entry ->
        history = SearchHistoryStore.remove(historyAccount, entry)
    }
    val clearHistory: () -> Unit = {
        history = SearchHistoryStore.clear(historyAccount)
    }
    val changeHistoryEnabled: (Boolean) -> Unit = { enabled ->
        historyEnabled = SearchHistoryStore.setHistoryEnabled(historyAccount, enabled)
        // 重新读取当前分区：关闭时立即隐藏，开启时恢复保留的旧记录
        history = SearchHistoryStore.load(historyAccount)
    }

    // 收集器必须挂在标签页之外：三个标签共用一个搜索路由，切标签不换分页流，
    // 在分支内部收集会随标签离场销毁，切回来重新请求并闪一下。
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

    Scaffold(
        topBar = {
            SearchTopBar(
                query = keyword,
                onQueryChange = { keyword = it },
                onBack = onBack,
                onSearch = { throttleSubmit(submitCurrent) },
                historyEnabled = historyEnabled,
                onHistoryEnabledChange = changeHistoryEnabled,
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
            TabRow(selectedTabIndex = tab) {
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
                        selected = comicSelected,
                        onSelect = { filter ->
                            if (filter != comicSelected) {
                                comicFilterIndex = comicFilters().indexOf(filter)
                                // 换筛选条件等于换查询：立即发包并更新查询签名，不能被 800ms 吞掉
                                runComicSearch(filter.value)
                            }
                        },
                        tips = if (keyword.isEmpty()) guideTips else comicTips,
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = {
                            Box(modifier = Modifier.fillMaxSize()) {
                                ComicSearchList(
                                    items = comicItems,
                                    gridState = comicGridState,
                                    onContentLoaded = { comicTips = null },
                                    // 第一页实际是错误（限流 / 超时）时撤掉提示文案：
                                    // 错误原因和重试按钮由列表中央展示，避免两层文字叠在一起
                                    onLoadError = { error ->
                                        comicLoadError = error
                                        if (error != null) comicTips = null
                                    },
                                    onComicInfo = { name, pathword ->
                                        if (index == tab) onComicInfo(name, pathword)
                                    },
                                )
                            }
                        },
                    )
                } else if (index == 1) {
                    SearchScreen(
                        filters = novelFilters(),
                        selected = novelSelected,
                        onSelect = { filter ->
                            if (filter != novelSelected) {
                                novelFilterIndex = novelFilters().indexOf(filter)
                                runNovelSearch(filter.value)
                            }
                        },
                        tips = if (keyword.isEmpty()) guideTips else novelTips,
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = {
                            Box(modifier = Modifier.fillMaxSize()) {
                                NovelSearchList(
                                    items = novelItems,
                                    gridState = novelGridState,
                                    onContentLoaded = { novelTips = null },
                                    onLoadError = { error ->
                                        novelLoadError = error
                                        if (error != null) novelTips = null
                                    },
                                    onNovelInfo = { name, pathword ->
                                        if (index == tab) onNovelInfo(name, pathword)
                                    },
                                )
                            }
                        },
                    )
                } else {
                    SearchScreen(
                        // 番剧接口只有关键词，没有字段筛选：不渲染筛选行
                        filters = emptyList(),
                        selected = SearchFilter("", R.string.home_all),
                        onSelect = { },
                        tips = if (keyword.isEmpty()) guideTips else animeTips,
                        history = if (keyword.isEmpty() && historyEnabled) history else emptyList(),
                        onHistoryClick = submitHistory,
                        onHistoryRemove = removeHistory,
                        onHistoryClear = clearHistory,
                        list = {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AnimeSearchList(
                                    items = animeItems,
                                    gridState = animeGridState,
                                    onContentLoaded = { animeTips = null },
                                    onLoadError = { error ->
                                        animeLoadError = error
                                        if (error != null) animeTips = null
                                    },
                                    onAnimeInfo = { name, pathword ->
                                        if (index == tab) onAnimeInfo(name, pathword)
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
    items: LazyPagingItems<SearchResult>?,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onLoadError: (String?) -> Unit,
    onAnimeInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    LaunchedEffect(items.itemCount) { if (items.itemCount > 0) onContentLoaded() }
    SearchPagingList(lazyItems = items, pathWord = { it.mPathWord }, gridState = gridState, onFirstLoadError = onLoadError) { item ->
        SearchListItem(
            state =
                SearchCardUiState(
                    name = item.mName,
                    author = item.mCompany.mName,
                    hot = formatHotValue(item.mPopular),
                    cover = item.mCover,
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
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
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.home_navigate_back))
            }
        },
        actions = {
            IconButton(onClick = onSearch) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.home_search),
                )
            }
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
 * 聚焦时轻微放大作为输入反馈；回车（ImeAction.Search）与放大镜走同一个提交入口。
 */
@Composable
private fun SearchQueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val fieldScale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "searchFieldScale",
    )

    TextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                text = stringResource(R.string.home_search),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .scale(fieldScale)
                .onFocusChanged { focused = it.isFocused },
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
    items: LazyPagingItems<SearchComicResult>?,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onLoadError: (String?) -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    LaunchedEffect(items.itemCount) { if (items.itemCount > 0) onContentLoaded() }

    SearchPagingList(lazyItems = items, pathWord = { it.mPathWord }, gridState = gridState, onFirstLoadError = onLoadError) { item ->
        SearchListItem(
            // 与旧 SearchAdapterComicRvAdapter 一致：书名 + 作者 + 热度 + 封面
            state =
                SearchCardUiState(
                    name = item.mName,
                    author = item.mAuthor.joinToString { it.mName },
                    hot = formatHotValue(item.mPopular ?: 0),
                    cover = item.mImageUrl,
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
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
    items: LazyPagingItems<SearchNovelResult>?,
    gridState: LazyGridState,
    onContentLoaded: () -> Unit,
    onLoadError: (String?) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    LaunchedEffect(items.itemCount) { if (items.itemCount > 0) onContentLoaded() }

    SearchPagingList(lazyItems = items, pathWord = { it.mPathWord }, gridState = gridState, onFirstLoadError = onLoadError) { item ->
        SearchListItem(
            state =
                SearchCardUiState(
                    name = item.mName,
                    author = item.mAuthor.joinToString { it.mName },
                    hot = formatHotValue(item.mPopular ?: 0),
                    cover = item.mImageUrl,
                ),
            onClick = {
                if (item.mName.isNotEmpty() && item.mPathWord.isNotEmpty()) {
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
 */
@Composable
private fun <T : Any> SearchPagingList(
    lazyItems: LazyPagingItems<T>,
    pathWord: (T) -> String,
    gridState: LazyGridState,
    onFirstLoadError: (String?) -> Unit = {},
    itemContent: @Composable (T) -> Unit,
) {
    val refreshState = lazyItems.loadState.refresh
    val refreshing = refreshState is LoadState.Loading && lazyItems.itemCount == 0
    val firstLoadFailed = refreshState is LoadState.Error && lazyItems.itemCount == 0
    // 回调里不写带标签 return：fun interface SAM lambda 的非局部返回会生成
    // NON_LOCAL_RETURN 合成类，R8 转 dex 失败（onFirstLoadError 是普通函数类型，
    // 这里只是沿用同样的写法习惯）
    val errorMessage =
        if (firstLoadFailed) {
            val error = (refreshState as LoadState.Error).error
            error.networkHint()
                ?: (error as? IllegalStateException)?.message?.takeIf { it.isNotBlank() }
                ?: stringResource(mangaR.string.mangax_loading_error)
        } else {
            null
        }
    LaunchedEffect(errorMessage) { onFirstLoadError(errorMessage) }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = !refreshing,
            enter = fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = fadeOut(animationSpec = tween(durationMillis = 120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val snapshot = lazyItems.itemSnapshotList
            val rows = remember(snapshot) { searchRows(snapshot, pathWord) }
            LazyVerticalGrid(
                columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                // 网格可能在下一批数据到达后才测量，数量、标识和点击对象必须来自同一批。
                items(count = rows.size, key = { rows[it].key }) { index ->
                    // 仅向当前分页发送访问提示，避免刷新缩短列表后读取旧索引。
                    if (lazyItems.itemSnapshotList === snapshot) lazyItems[index]
                    val item = rows[index].item
                    if (item != null) {
                        itemContent(item)
                    } else {
                        SearchItemPlaceholder(paging = lazyItems)
                    }
                }

                // 追加页脚：加载中转圈，失败可重试；独占一整行
                when (val append = lazyItems.loadState.append) {
                    is LoadState.Loading ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                                    strokeWidth = dimensionResource(baseR.dimen.base_dp3),
                                )
                            }
                        }

                    is LoadState.Error ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = { lazyItems.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }
                            }
                        }

                    else -> Unit
                }
            }
        }

        if (refreshing) {
            CircularProgressIndicator(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .size(dimensionResource(baseR.dimen.base_dp36)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }

        if (firstLoadFailed) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                    )
                }
                TextButton(onClick = { lazyItems.retry() }) {
                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                }
            }
        }
    }
}

/**
 * 卡片占位：与 [SearchListItem] 相同的外边距、卡片宽度与封面比例，并保留底部四行文字高度。
 *
 * 高度必须和真实卡片一致，否则 LazyVerticalGrid 会认为空槽高度为 0，一帧内把它们全部组合出来。
 * 向前加载失败时在占位中央给重试按钮，成功重试后占位会被真实条目替换。
 */
@Composable
private fun SearchItemPlaceholder(
    paging: LazyPagingItems<*>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val cardWidth = with(density) { (appComicCardWidth - appDp10).toDp() }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp5),
                    vertical = dimensionResource(baseR.dimen.base_dp12_5),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(cardWidth)
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            SearchPlaceholderText(
                fontSize = dimensionSp(baseR.dimen.base_sp12),
                maxLines = 2,
                minLines = 2,
                modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp2_5)),
            )
            SearchPlaceholderText(
                fontSize = dimensionSp(baseR.dimen.base_sp10),
                maxLines = 1,
                modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
            )
            SearchPlaceholderText(
                fontSize = dimensionSp(baseR.dimen.base_sp10),
                maxLines = 1,
            )
        }
        if (paging.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { paging.retry() }) {
                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
            }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

/** 透明文字只用来撑出与 [SearchListItem] 一致的行高，不显示内容。 */
@Composable
private fun SearchPlaceholderText(
    fontSize: TextUnit,
    maxLines: Int,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
) {
    Text(
        text = uiString(UiR.string.base_ui_placeholder),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        color = Color.Transparent,
        modifier = modifier.fillMaxWidth(),
    )
}
