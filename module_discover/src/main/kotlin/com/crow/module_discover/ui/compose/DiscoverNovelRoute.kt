package com.crow.module_discover.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 发现页（轻小说）目的地。
 *
 * 对应原来的 [com.crow.module_discover.ui.fragment.DiscoverNovelFragment]：刷新 / 错误标记与
 * 意图观察搬进 Compose，视图部分原样复用 [DiscoverNovelScreen]，分页列表由本文件的
 * [NovelResultList] 承载。
 *
 * 打开详情不再用类名启动 `NovelActivity`：那个写法是为了绕开 module_discover 不依赖 module_book，
 * 现在由外壳通过 [onNovelInfo] 导航，模块依赖关系不需要进到页面层。
 */
@Composable
fun DiscoverNovelRoute(
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val vm: DiscoverViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    /** 当前已加载条数：整屏错误只在该为 0 时显示 */
    var itemCount by remember { mutableStateOf(0) }

    /** 刷新兜底计时器；每次开始刷新重建，正常收尾时取消 */
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    // pager 由 ViewModel 在首次请求后建好，这里跟着收集
    val pager = vm.mDiscoverNovelHomeFlowPager
    val lazyItems: LazyPagingItems<DiscoverNovelHomeResult>? = if (pager != null) {
        pager.collectAsLazyPagingItems()
    } else {
        null
    }

    // 观察者只随 vm 启动一次，直接捕获 itemCount 会一直读到进入时的 0，
    // 所以把分页条目数同步进状态，由观察者在回调时读取当前值。
    SideEffect { itemCount = lazyItems?.itemCount ?: 0 }

    fun finishRefresh() {
        refreshJob?.cancel()
        refreshJob = null
        refreshing = false
    }

    /**
     * 标记刷新开始并挂兜底计时器。
     *
     * 复位不能只依赖回包：分页请求可能被替换、协程可能异常退出、网络可能一直挂着，
     * 那时成功 / 失败回调一个都不会来。计时器到点无条件收尾，等价于 finally。
     */
    fun startRefresh() {
        refreshing = true
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(NOVEL_REFRESH_TIMEOUT_MS)
            finishRefresh()
        }
    }

    /** 下拉刷新 / 点击错误提示重试：让分页源重拉第一页，收尾统一走 [finishRefresh] */
    fun refreshNovel() {
        // 先撤掉错误提示：正在重试却还挂着"加载失败"会让人以为没点上
        error = false
        startRefresh()
        lazyItems?.refresh()
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mDiscoverVM.output，协程随组合树起落
    LaunchedEffect(vm) {
        vm.output { intent ->
            if (intent !is DiscoverIntent.GetNovelHome) return@output
            intent.mViewState
                .doOnError { _, msg ->
                    finishRefresh()
                    // 一条数据都没有时才整屏报错；已有内容就保留列表，只提示这次没拉到
                    if (itemCount == 0) {
                        error = true
                    } else {
                        toast(msg ?: context.getString(mangaR.string.mangax_loading_error_need_refresh))
                    }
                }
                .doOnSuccess {
                    // 空结果同样走 Success：成功 / 失败 / 空数据三条路径都在这里收尾
                    finishRefresh()
                    error = false
                }
        }
    }

    // 首次进入：只有还没拿到过数据才请求（Fragment 在 onCreate 里用 mNovelHomeData 判空）。
    // 放在观察者注册之后，先发的意图不能依赖 SharedFlow 的 replay 兜住。
    LaunchedEffect(vm) {
        if (vm.mNovelHomeData == null) {
            startRefresh()
            vm.input(DiscoverIntent.GetNovelHome())
        }
    }

    // 离开本页时停掉兜底计时器，否则下次进入会带着上一次的刷新状态
    DisposableEffect(Unit) {
        onDispose { refreshJob?.cancel() }
    }

    DiscoverNovelScreen(
        title = stringResource(R.string.discover_novel),
        isError = error,
        onRetry = { refreshNovel() },
        onOpenSearch = onOpenSearch,
        list = {
            NovelResultList(
                items = lazyItems,
                refreshing = refreshing,
                onRefresh = { refreshNovel() },
                onNovelClick = onNovelInfo,
            )
        },
    )
}

/**
 * 列表宿主：LazyVerticalGrid + PullToRefreshBox。
 *
 * 分页流由调用方收集后传进来，卡片与页脚沿用 Fragment 版的写法；
 * pager 还没建好时只画一块空容器，与 Fragment 的早退一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NovelResultList(
    items: LazyPagingItems<DiscoverNovelHomeResult>?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onNovelClick: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            columns = MangaXGrid.resolveCells(LocalContext.current),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            items(count = items.itemCount) { index ->
                val item = items[index]
                if (item != null) {
                    ComicListCard(
                        state = ComicCardUiState(
                            name = item.mName.orEmpty(),
                            hot = formatHotValue(item.mPopular),
                            time = item.mDatetimeUpdated.orEmpty(),
                            cover = item.mImageUrl.orEmpty(),
                        ),
                        onClick = { onNovelClick(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // 分页页脚：加载中 / 出错重试，独占一整行
            val append = items.loadState.append
            if (append is LoadState.Loading || append is LoadState.Error) {
                item(span = { GridItemSpan(maxLineSpan) }) {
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
            }
        }
    }
}

/**
 * 刷新兜底时长。
 *
 * 分页回包可能永远不来（分页源被替换、协程异常退出、网络挂起），
 * 那时没有任何回调会复位指示器，所以到点无条件收回。
 */
private const val NOVEL_REFRESH_TIMEOUT_MS = 6000L
