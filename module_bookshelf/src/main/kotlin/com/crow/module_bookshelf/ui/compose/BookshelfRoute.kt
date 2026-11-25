package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.module_bookshelf.R
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.ui.viewmodel.BookshelfViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.mangax.tools.extensions.StabilizeGridScroll

/**
 * 书架目的地。
 *
 * 对应原来的 [com.crow.module_bookshelf.ui.fragment.BookshelfFragment]：漫画 / 小说共用一页，
 * 外层框架由 [BookshelfScreen] 绘制，这里负责「状态 + ViewModel 输出 + 分页列表宿主」。
 *
 * 与 Fragment 版的差别只在宿主形态：
 * - 生命周期作用域由 LaunchedEffect 承担（原来靠 repeatOnLifecycle），
 * - 原来通过 SideEffect 把「刷新入口 / 条数 / 滚动状态」注册回 Fragment 的写法不再需要：
 *   分页条目、刷新与错误判断都在同一个组合树里，直接读 `lazyItems` 即可；
 * - 顶栏三段文案（标题 / 总数 / 切换按钮）在组合时按当前模式算，不再写回 Fragment 状态。
 *
 * 施工说明第 6 步才处理返回键与底栏双击，这里不做「连按退出」和「双击回顶部」。
 */
@Composable
fun BookshelfRoute(
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onSearch: () -> Unit,
    /** 顶栏头像按钮：与主页同款，点击仍打开侧滑栏（登录功能还没迁移） */
    avatar: android.graphics.drawable.Drawable? = null,
    onAvatarClick: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** 顶栏的下载入口 */
    onOpenDownload: () -> Unit = {},
    /** 顶栏的历史入口 */
    onOpenHistory: () -> Unit = {},
    /** 登录态由外壳按账号对象传入（token 可能残留，不能只看 token） */
    isLoggedIn: Boolean = false,
) {
    val vm: BookshelfViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 标签页与排序都要跨返回/重建保留
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(BookshelfSort.UPDATED) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var isEmpty by remember { mutableStateOf(false) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    val comicItems = vm.mComicFlowPager?.collectAsLazyPagingItems()
    val novelItems = vm.mNovelFlowPager?.collectAsLazyPagingItems()
    val currentItems = if (tabIndex == 0) comicItems else novelItems

    // 列表数据变化、或从详情 / 阅读器返回时刷新本地已读章节名：
    // NEW 角标依赖它，读完最新一卷后要立刻消失
    LaunchedEffect(comicItems?.itemCount ?: 0, novelItems?.itemCount ?: 0, tabIndex) {
        val loaded = buildList {
            comicItems?.let { list ->
                for (index in 0 until list.itemCount) list.peek(index)?.let { add(it) }
            }
            novelItems?.let { list ->
                for (index in 0 until list.itemCount) list.peek(index)?.let { add(it) }
            }
        }
        vm.refreshLocalReadNames(loaded)
    }
    // 条目数写进 Compose 状态：空态判断在回包里读它，直接读局部 val 会永远拿到 0
    var itemCount by remember { mutableStateOf(0) }
    SideEffect { itemCount = currentItems?.itemCount ?: 0 }

    DisposableEffect(Unit) {
        onDispose { refreshJob?.cancel() }
    }

    // 只有「排序真的变了」或「分页流还没建立」才重建：
    // 从详情页返回时本页会重建，无条件重跑会重新拉一遍书架（列表闪一下、滚动位置丢失）
    LaunchedEffect(sort, ascending) {
        val order = sort.order(ascending)
        val needRebuild = vm.mComicFlowPager == null || vm.mNovelFlowPager == null || vm.currentOrder != order
        if (needRebuild) {
            isRefreshing = true
            vm.sendGetBookshelfInent(order)
            vm.input(BookshelfIntent.GetNovel())
        }
    }

    // 登录态刚变化时，旧的回包状态（401 造成的 isError、未收藏的 isEmpty）已经过期：
    // 先清空再重新拉，否则会和"登录后可查看书架"同时画出来
    LaunchedEffect(isLoggedIn) {
        isError = false
        isEmpty = false
        if (isLoggedIn) {
            isRefreshing = true
            vm.input(BookshelfIntent.GetComic())
            vm.input(BookshelfIntent.GetNovel())
        }
    }
    // 切标签时按当前收藏总数决定空态（另一半还没收集，拿不到条目数）
    LaunchedEffect(tabIndex) {
        val total = if (tabIndex == 0) vm.mComicTotal else vm.mNovelTotal
        isEmpty = total == 0
        isError = false
    }

    fun refresh() {
        // 未登录时刷新接口必然 401，直接说明原因，不要转一圈再报错
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            isRefreshing = false
            return
        }
        isRefreshing = true
        isError = false
        isEmpty = false
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(BaseEvent.BASE_FLAG_TIME_1000 shl 2)
            isRefreshing = false
        }
        // 与漫画 / 轻小说 tab 一致：重建分页源，让列表整体重来一遍（用户要的就是这种重建反馈）
        vm.sendGetBookshelfInent(sort.order(ascending))
        vm.input(BookshelfIntent.GetNovel())
    }

    fun retry() {
        isError = false
        isEmpty = false
        refresh()
    }

    fun onLoadError() {
        refreshJob?.cancel()
        isRefreshing = false
        // 未登录时接口一律 401：说明原因比给一个必然失败的重试更有用
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            if (itemCount == 0) isEmpty = true
            return
        }
        if (itemCount == 0) isError = true
    }

    // 观察回包：只更新当前标签页相关的状态
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is BookshelfIntent.GetComic -> intent.mViewState
                    .doOnSuccess {
                        refreshJob?.cancel()
                        isRefreshing = false
                        isError = false
                        isEmpty = (intent.bookshelfComicResp?.mTotal ?: 0) == 0 && itemCount == 0
                    }
                    .doOnError { _, _ -> onLoadError() }

                is BookshelfIntent.GetNovel -> intent.mViewState
                    .doOnSuccess {
                        refreshJob?.cancel()
                        isRefreshing = false
                        isError = false
                        isEmpty = (intent.bookshelfNovelResp?.mTotal ?: 0) == 0 && itemCount == 0
                    }
                    .doOnError { _, _ -> onLoadError() }
            }
        }
    }

    BookshelfScreen(
        tabIndex = tabIndex,
        onTabSelect = { tabIndex = it },
        sort = sort,
        ascending = ascending,
        onSortSelect = { sort = it },
        onToggleDirection = { ascending = !ascending },
        isComicTab = tabIndex == 0,
        isEmpty = isEmpty,
        isError = isError,
        isLoggedIn = isLoggedIn,
        onRetry = { retry() },
        onSearch = onSearch,
        avatar = avatar,
        onAvatarClick = onAvatarClick,
        onOpenSettings = onOpenSettings,
        onOpenDownload = onOpenDownload,
        onOpenHistory = onOpenHistory,
        comicContent = {
            BookshelfList(
                isComic = true,
                items = comicItems,
                localReadNames = vm.mLocalReadNames,
                sortKey = "${sort.name}|$ascending",
                isRefreshing = isRefreshing,
                onRefresh = { refresh() },
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
        novelContent = {
            BookshelfList(
                isComic = false,
                items = novelItems,
                localReadNames = vm.mLocalReadNames,
                sortKey = "${sort.name}|$ascending",
                isRefreshing = isRefreshing,
                onRefresh = { refresh() },
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
    )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookshelfList(
    isComic: Boolean,
    items: LazyPagingItems<MangaAdapterBean>?,
    localReadNames: Map<String, String>,
    sortKey: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val gridState = rememberLazyGridState()
    StabilizeGridScroll(
        state = gridState,
        itemCount = items?.itemCount ?: 0,
        keyAt = { index -> items?.peek(index)?.mPathword },
        resetKey = sortKey,
    )
    val listState = rememberLazyListState()

    // 只有"用户下拉"才显示顶部指示器；切排序 / 首屏加载走页内转圈，
    // 与其他列表页一致（下拉指示器会先出现再被列表撑回去，看起来像"闪一下"）
    var userRefreshing by remember { mutableStateOf(false) }
    // 刷新收尾：给一个最短显示时间，否则数据一帧就回来、指示器一闪而过像"没反馈"
    LaunchedEffect(items.loadState.refresh) {
        when (items.loadState.refresh) {
            is LoadState.NotLoading -> {
                if (userRefreshing) {
                    delay(350)
                    userRefreshing = false
                }
            }

            is LoadState.Error -> userRefreshing = false
            else -> Unit
        }
    }
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            userRefreshing = true
            onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        if (isComic) {
            LazyVerticalGrid(
                columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = items.itemCount, key = { index -> items.peek(index)?.mPathword ?: "placeholder-$index" }) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item, localReadNames[item.mUuid].orEmpty()) {
                            openDetail(onComicInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    }
                }
                // 页内加载：首屏 / 切排序时在列表里转圈
                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = dimensionResource(baseR.dimen.base_dp48)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { BookshelfFooter(items) }
            }
        } else {
            // 小说与漫画用同一套网格规则：列数按窗口分档，避免小说页出现整屏单列的超大卡片
            LazyVerticalGrid(
                columns = MangaXGrid.resolveCells(LocalConfiguration.current),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = items.itemCount, key = { index -> items.peek(index)?.mPathword ?: "placeholder-$index" }) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item, localReadNames[item.mUuid].orEmpty()) {
                            openDetail(onNovelInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    }
                }
                // 页内加载：首屏 / 切排序时在列表里转圈
                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = dimensionResource(baseR.dimen.base_dp48)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { BookshelfFooter(items) }
            }
        }
    }
}

/** 书架卡片：未登录没有「已读」信息，角标一律不显示；登录后读过最新话的也不显示 */
@Composable
private fun BookshelfItem(item: MangaAdapterBean, localReadName: String, onClick: () -> Unit) {
    // NEW = 「读过、但还没读到最新那一卷 / 话」。
    // 本地进度优先：阅读器写进本地章节表后角标立刻消失，不必等下一次拉收藏列表。
    val latest = item.mLastChapterName.orEmpty()
    val readName = localReadName.ifEmpty { item.mLastBrowerName.orEmpty() }
    val showNew = MangaXPreferencesConfig.mCopyToken.isNotEmpty() &&
        latest.isNotEmpty() && readName.isNotEmpty() && readName != latest
    BookshelfCard(
        state = BookshelfCardUiState(
            name = item.mName.orEmpty(),
            time = item.mDatetimeUpdated.orEmpty(),
            cover = item.mCover.orEmpty(),
            showNew = showNew,
        ),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 分页页脚：加载中转圈 / 失败重试；没有加载中或失败时什么都不画 */
@Composable
private fun BookshelfFooter(items: LazyPagingItems<MangaAdapterBean>) {
    val append = items.loadState.append
    if (append !is LoadState.Loading && append !is LoadState.Error) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
        contentAlignment = Alignment.Center,
    ) {
        when (append) {
            is LoadState.Loading -> CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
            )
            is LoadState.Error -> TextButton(onClick = { items.retry() }) {
                Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
            }
        }
    }
}

/** 名称或 pathword 为空时详情页没有可展示的内容，直接不跳 */
private fun openDetail(
    onOpen: (name: String, pathword: String) -> Unit,
    name: String,
    pathword: String,
) {
    if (name.isEmpty() || pathword.isEmpty()) return
    onOpen(name, pathword)
}
