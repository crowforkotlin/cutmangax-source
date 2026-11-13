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
) {
    val vm: BookshelfViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(BookshelfUiState()) }

    /** 刷新兜底计时器：请求迟迟不回时把下拉圈收起来，否则会一直转 */
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    val isComic = state.isComic
    val pager = if (isComic) vm.mComicFlowPager else vm.mNovelFlowPager
    val lazyItems: LazyPagingItems<MangaAdapterBean>? = if (pager != null) {
        pager.collectAsLazyPagingItems()
    } else {
        null
    }
    // 条目数写进 Compose 状态：错误 / 空态判断在 ViewModel 回包里读它，
    // 直接读局部 val 会拿到首次组合时的值（永远是 0）
    var itemCount by remember { mutableStateOf(0) }
    SideEffect { itemCount = lazyItems?.itemCount ?: 0 }

    DisposableEffect(Unit) {
        onDispose { refreshJob?.cancel() }
    }

    // 首次进入 / 换排序后重新绑定分页流：已有数据就不再重复请求
    fun collectBookshelfState() {
        val isComicFlowPageEmpty = vm.mComicFlowPager == null
        val isNovelFlowPageEmpty = vm.mNovelFlowPager == null
        if (isComicFlowPageEmpty || vm.mComicTotal == 0) vm.input(BookshelfIntent.GetComic())
        if (isNovelFlowPageEmpty || vm.mNovelTotal == 0) vm.input(BookshelfIntent.GetNovel())
        if (isComicFlowPageEmpty || isNovelFlowPageEmpty) state = state.copy(isRefreshing = true)
    }

    LaunchedEffect(vm) { collectBookshelfState() }

    fun refresh() {
        // 尚未登录时刷新接口必然 401，直接说明原因，不要转一圈再报错
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            state = state.copy(isRefreshing = false)
            return
        }
        state = state.copy(isRefreshing = true, isError = false, isEmpty = false)
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(BaseEvent.BASE_FLAG_TIME_1000 shl 2)
            state = state.copy(isRefreshing = false)
        }
        lazyItems?.refresh()
    }

    fun retry() {
        state = state.copy(isError = false, isEmpty = false)
        refresh()
    }

    fun onLoadDataSuccess(comicTotal: Int? = null, novelTotal: Int? = null) {
        refreshJob?.cancel()
        state = state.copy(
            comicTotal = comicTotal ?: state.comicTotal,
            novelTotal = novelTotal ?: state.novelTotal,
            isRefreshing = false,
            isError = false,
            isEmpty = false,
        )
        // 收藏为空时不显示空列表，改为说明「还没有收藏」
        val total = if (state.isComic) state.comicTotal else state.novelTotal
        if (total == 0 && itemCount == 0) state = state.copy(isEmpty = true)
    }

    fun onLoadDataError() {
        refreshJob?.cancel()
        state = state.copy(isRefreshing = false)
        // 未登录时接口一律 401：这不是「加载失败」，说明原因比给一个必然失败的重试更有用
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            if (itemCount == 0) state = state.copy(isError = false, isEmpty = true)
            return
        }
        // 已有内容时保留列表，只在一条数据都没有时整屏报错
        if (itemCount == 0) state = state.copy(isError = true, isEmpty = false)
    }

    fun toggleMode() {
        BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                val nextIsComic = !state.isComic
                // 空态直接用收藏总数判断：切换瞬间新的一半还没被收集，拿不到它的条目数
                val total = if (nextIsComic) vm.mComicTotal else vm.mNovelTotal
                state = state.copy(
                    isComic = nextIsComic,
                    isEmpty = total == 0,
                    isError = false,
                )
            }

            override fun onIntervalFailure(gapTime: Long) = Unit
        })
    }

    fun changeOrder(order: String) {
        BaseEvent.getSIngleInstance().interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                vm.sendGetBookshelfInent(order)
                scope.launch {
                    // 等动画让出一帧再清数据，否则列表会先白一下再重新出现
                    delay(BASE_ANIM_100L)
                    collectBookshelfState()
                }
            }

            override fun onIntervalFailure(gapTime: Long) = Unit
        })
    }

    // 观察 ViewModel 输出：成功 / 失败都只影响当前模式对应的那个列表
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is BookshelfIntent.GetComic -> if (state.isComic) {
                    intent.mViewState
                        .doOnSuccess { onLoadDataSuccess(comicTotal = intent.bookshelfComicResp?.mTotal ?: 0) }
                        .doOnError { _, _ -> onLoadDataError() }
                }

                is BookshelfIntent.GetNovel -> if (!state.isComic) {
                    intent.mViewState
                        .doOnSuccess { onLoadDataSuccess(novelTotal = intent.bookshelfNovelResp?.mTotal ?: 0) }
                        .doOnError { _, _ -> onLoadDataError() }
                }
            }
        }
    }

    // 顶栏三段文案都由「当前模式 + 两个总数」决定，集中在这里算，避免各处手拼出不一致的标题
    val shelfName = stringResource(R.string.bookshelf_name)
    val comicLabel = stringResource(R.string.bookshelf_comic)
    val novelLabel = stringResource(R.string.bookshelf_novel)
    val total = if (isComic) state.comicTotal else state.novelTotal

    BookshelfScreen(
        state = state.copy(
            title = shelfName + "x" + if (isComic) comicLabel else novelLabel,
            subtitle = "$total / 999",
            switchLabel = if (isComic) novelLabel else comicLabel,
        ),
        onRetry = { retry() },
        onToggleMode = { toggleMode() },
        onSortByAdd = { changeOrder("-datetime_modifier") },
        onSortByUpdate = { changeOrder("-datetime_updated") },
        onSortByRead = { changeOrder("-datetime_browse") },
        list = {
            BookshelfList(
                isComic = isComic,
                items = lazyItems,
                isRefreshing = state.isRefreshing,
                onRefresh = { refresh() },
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
    )
}

/**
 * 列表宿主：漫画用网格、小说用单列，共用一份分页数据。
 *
 * 两种模式各用一份滚动状态，切回来位置还在（与旧实现一致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookshelfList(
    isComic: Boolean,
    items: LazyPagingItems<MangaAdapterBean>?,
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
    val listState = rememberLazyListState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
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
                items(count = items.itemCount) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item) {
                            openDetail(onComicInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { BookshelfFooter(items) }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = items.itemCount) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item) {
                            openDetail(onNovelInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    }
                }
                item { BookshelfFooter(items) }
            }
        }
    }
}

/** 书架卡片：未登录没有「已读」信息，角标一律不显示；登录后读过最新话的也不显示 */
@Composable
private fun BookshelfItem(item: MangaAdapterBean, onClick: () -> Unit) {
    val showNew = MangaXPreferencesConfig.mCopyToken.isNotEmpty() &&
        item.mLastBrowerName != item.mLastChapterName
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
