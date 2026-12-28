package com.crow.module_bookshelf.ui.compose

import android.os.SystemClock
import androidx.annotation.DimenRes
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.module_bookshelf.R
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.ui.viewmodel.BookshelfViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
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
 * 底栏双击回顶由外壳传入请求号，这里只分发给当前可见的漫画或小说网格。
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
    readingAccount: String = MangaXPreferencesConfig.mCopyName,
    recent: @Composable (isNovel: Boolean) -> Unit = {},
    retopRequest: Int = 0,
) {
    val vm: BookshelfViewModel = koinViewModel()
    val context = LocalContext.current

    // 标签页与排序都要跨返回/重建保留
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(BookshelfSort.UPDATED) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var comicError by remember { mutableStateOf(false) }
    var novelError by remember { mutableStateOf(false) }
    var comicEmpty by remember { mutableStateOf(isLoggedIn && vm.mComicFlowPager != null && vm.mComicTotal == 0) }
    var novelEmpty by remember { mutableStateOf(isLoggedIn && vm.mNovelFlowPager != null && vm.mNovelTotal == 0) }
    var comicItemCount by remember { mutableStateOf(0) }
    var novelItemCount by remember { mutableStateOf(0) }
    var lastContextKey by rememberSaveable { mutableStateOf<String?>(null) }
    val comicGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val novelGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    // 请求号直接分发给当前可见标签的网格；切换标签不改变请求号，不会重放回顶
    RetopOnRequest(retopRequest, if (tabIndex == 0) comicGridState else novelGridState)

    val comicItems = vm.mComicFlowPager?.collectAsLazyPagingItems()
    val novelItems = vm.mNovelFlowPager?.collectAsLazyPagingItems()
    val currentItems = if (tabIndex == 0) comicItems else novelItems

    // 条目数写进 Compose 状态：错误判断在回包里读它，直接读局部 val 会永远拿到 0
    SideEffect {
        comicItemCount = comicItems?.itemCount ?: 0
        novelItemCount = novelItems?.itemCount ?: 0
    }

    // 登录态、账号、排序变化才重建分页流；从详情页返回时这几个值不变，直接复用缓存
    LaunchedEffect(isLoggedIn, readingAccount, sort, ascending) {
        val contextKey = "$isLoggedIn|$readingAccount"
        if (lastContextKey != contextKey) {
            lastContextKey = contextKey
            comicError = false
            novelError = false
            comicEmpty = false
            novelEmpty = false
        }
        vm.ensureLoaded(isLoggedIn, readingAccount, sort.order(ascending))
    }

    fun canPullRefresh(isComic: Boolean): Boolean {
        // 未登录时刷新接口必然 401，直接说明原因，不要转一圈再报错
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            return false
        }
        if (isComic) {
            comicError = false
            comicEmpty = false
        } else {
            novelError = false
            novelEmpty = false
        }
        return true
    }

    fun onLoadError(isComic: Boolean) {
        // 未登录时接口一律 401：说明原因比给一个必然失败的重试更有用
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            if (isComic) {
                if (comicItemCount == 0) comicEmpty = true
            } else if (novelItemCount == 0) {
                novelEmpty = true
            }
            return
        }
        if (isComic) {
            if (comicItemCount == 0) comicError = true
        } else if (novelItemCount == 0) {
            novelError = true
        }
    }

    // 观察回包：漫画与轻小说的错误 / 空态分开维护，后台回包不会覆盖另一个标签的状态
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is BookshelfIntent.GetComic ->
                    intent.mViewState
                        .doOnSuccess {
                            comicError = false
                            comicEmpty = (intent.bookshelfComicResp?.mTotal ?: 0) == 0
                        }.doOnError { _, _ -> onLoadError(true) }

                is BookshelfIntent.GetNovel ->
                    intent.mViewState
                        .doOnSuccess {
                            novelError = false
                            novelEmpty = (intent.bookshelfNovelResp?.mTotal ?: 0) == 0
                        }.doOnError { _, _ -> onLoadError(false) }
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
        recent = { recent(tabIndex == 1) },
        isEmpty = if (tabIndex == 0) comicEmpty else novelEmpty,
        isError = if (tabIndex == 0) comicError else novelError,
        isLoggedIn = isLoggedIn,
        onRetry = {
            val isComic = tabIndex == 0
            if (!canPullRefresh(isComic)) {
                if (isComic) {
                    if (comicItemCount == 0) comicEmpty = true
                } else if (novelItemCount == 0) {
                    novelEmpty = true
                }
            } else if (currentItems != null) {
                currentItems.retry()
            } else {
                vm.reloadBookshelf(sort.order(ascending))
            }
        },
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
                gridState = comicGridState,
                localReadNames = vm.mLocalReadNames,
                sortKey = "${sort.name}|$ascending",
                onPullRefreshCheck = { canPullRefresh(true) },
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
        novelContent = {
            BookshelfList(
                isComic = false,
                items = novelItems,
                gridState = novelGridState,
                localReadNames = vm.mLocalReadNames,
                sortKey = "${sort.name}|$ascending",
                onPullRefreshCheck = { canPullRefresh(false) },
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
    gridState: LazyGridState,
    localReadNames: Map<String, String>,
    sortKey: String,
    onPullRefreshCheck: () -> Boolean,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    // 切换排序后回到顶部（仅当 sortKey 实际变化时执行，避免从详情页返回时误滚动）
    var lastSortKey by rememberSaveable { mutableStateOf(sortKey) }
    LaunchedEffect(sortKey) {
        if (lastSortKey != sortKey) {
            lastSortKey = sortKey
            gridState.scrollToItem(0)
        }
    }

    // 只有"用户下拉"才显示顶部指示器：下拉时调用 items.refresh() 保留现有列表（无白屏闪烁），
    // 等待 loadState.refresh 真正经历 Loading 并完成后再收起，同时保证最短显示时长让用户看到反馈。
    var userRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(userRefreshing) {
        if (!userRefreshing) return@LaunchedEffect
        val startMs = SystemClock.elapsedRealtime()
        withTimeoutOrNull(1200L) {
            snapshotFlow { items.loadState.refresh }.first { it is LoadState.Loading }
        }
        if (items.loadState.refresh is LoadState.Loading) {
            withTimeoutOrNull(15000L) {
                snapshotFlow { items.loadState.refresh }.first { it !is LoadState.Loading }
            }
        }
        val remain = 450L - (SystemClock.elapsedRealtime() - startMs)
        if (remain > 0L) delay(remain)
        userRefreshing = false
    }
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            if (!onPullRefreshCheck()) return@PullToRefreshBox
            userRefreshing = true
            items.refresh()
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
                items(
                    count = items.itemCount,
                    key =
                        items.itemKey { item ->
                            val id =
                                item.mUuid?.takeIf { it.isNotBlank() }
                                    ?: item.mPathword?.takeIf { it.isNotBlank() }
                                    ?: item.hashCode().toString()
                            "bookshelf-$id"
                        },
                ) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item, localReadNames["${if (item.mIsComic == true) 1 else 2}:${item.mUuid}"].orEmpty()) {
                            openDetail(onComicInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    } else {
                        BookshelfPlaceholder(items)
                    }
                }
                // 页内加载：首屏 / 切排序时在列表里转圈
                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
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
                items(
                    count = items.itemCount,
                    key =
                        items.itemKey { item ->
                            val id =
                                item.mUuid?.takeIf { it.isNotBlank() }
                                    ?: item.mPathword?.takeIf { it.isNotBlank() }
                                    ?: item.hashCode().toString()
                            "bookshelf-$id"
                        },
                ) { index ->
                    val item = items[index]
                    if (item != null) {
                        BookshelfItem(item, localReadNames["${if (item.mIsComic == true) 1 else 2}:${item.mUuid}"].orEmpty()) {
                            openDetail(onNovelInfo, item.mName.orEmpty(), item.mPathword.orEmpty())
                        }
                    } else {
                        BookshelfPlaceholder(items)
                    }
                }
                // 页内加载：首屏 / 切排序时在列表里转圈
                if (items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier =
                                Modifier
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

/**
 * 与 [BookshelfCard] 等高的占位卡片。
 *
 * 空槽高度和真实卡片一致才能避免网格一次性组合全部占位、连续触发 Prepend。
 * 向前加载失败时在占位中央给出重试按钮。
 */
@Composable
private fun BookshelfPlaceholder(
    items: LazyPagingItems<MangaAdapterBean>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 7.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            BookshelfPlaceholderText(
                fontSize = bookshelfMatchedSp(baseR.dimen.base_sp12),
                maxLines = 2,
                minLines = 2,
                modifier = Modifier.padding(2.5.dp),
            )
            BookshelfPlaceholderText(
                fontSize = bookshelfMatchedSp(baseR.dimen.base_sp12),
                maxLines = 1,
            )
        }
        if (items.loadState.prepend is LoadState.Error) {
            TextButton(onClick = { items.retry() }) {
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

@Composable
private fun BookshelfPlaceholderText(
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

@Composable
private fun bookshelfMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}

/** 书架卡片：未登录没有「已读」信息，角标一律不显示；登录后读过最新话的也不显示 */
@Composable
private fun BookshelfItem(
    item: MangaAdapterBean,
    localReadName: String,
    onClick: () -> Unit,
) {
    // NEW = 「读过、但还没读到最新那一卷 / 话」。
    // 本地进度优先：阅读器写进本地章节表后角标立刻消失，不必等下一次拉收藏列表。
    val latest = item.mLastChapterName.orEmpty()
    val readName = localReadName.ifEmpty { item.mLastBrowerName.orEmpty() }
    val showNew = showUpdateBadge(MangaXPreferencesConfig.mCopyToken.isNotEmpty(), latest, readName)
    BookshelfCard(
        state =
            BookshelfCardUiState(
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
                TextButton(onClick = { items.retry() }) {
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

internal fun showUpdateBadge(
    loggedIn: Boolean,
    latest: String,
    read: String,
): Boolean = loggedIn && latest.isNotEmpty() && read.isNotEmpty() && read != latest
