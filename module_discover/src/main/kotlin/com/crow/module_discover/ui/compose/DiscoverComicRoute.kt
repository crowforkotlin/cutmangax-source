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
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 发现页（漫画）目的地。
 *
 * 对应原来的 [com.crow.module_discover.ui.fragment.DiscoverComicFragment]：把刷新 / 错误标记、
 * 筛选弹窗的取值逻辑和意图观察从 Fragment 搬进 Compose，视图部分原样复用
 * [DiscoverComicScreen]，分页列表由本文件的 [ComicResultList] 承载。
 *
 * 与 Fragment 版的差别只有宿主形态：原来靠 repeatOnLifecycle 观察输出，现在由 LaunchedEffect
 * 承担，协程随组合树起落；列表滚动状态不再对外暴露（底栏双击回顶部属于施工说明第 6 步），
 * 返回键也不在这里注册（第 6 步统一处理）。
 */
@Composable
fun DiscoverComicRoute(onComicInfo: (name: String, pathword: String) -> Unit) {
    val vm: DiscoverViewModel = koinViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    /** 当前已加载条数：整屏错误只在该为 0 时显示 */
    var itemCount by remember { mutableStateOf(0) }

    /** 刷新兜底计时器；每次开始刷新重建，正常收尾时取消 */
    var refreshJob by remember { mutableStateOf<Job?>(null) }

    // 副标题两段对应顶栏"类别 / 地区"，未选择时都是"全部"
    val allLabel = stringResource(mangaR.string.mangax_all)
    var subtitlePrefix by remember { mutableStateOf(allLabel) }
    var subtitleSuffix by remember { mutableStateOf(allLabel) }

    // 筛选弹窗：标题为空表示不显示，与 Fragment 用同一个判定
    var dialogTitle by remember { mutableStateOf<String?>(null) }
    var dialogType by remember { mutableStateOf(0) }
    var dialogItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var dialogPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var dialogSelected by remember { mutableStateOf(0) }

    // 换筛选条件 / 换排序时 ViewModel 会重建 Pager，这里跟着换成新的分页流
    val pager = vm.mDiscoverComicHomeFlowPager
    val lazyItems: LazyPagingItems<DiscoverComicHomeResult>? = if (pager != null) {
        pager.collectAsLazyPagingItems()
    } else {
        null
    }

    // 观察者只随 vm 启动一次，直接捕获 itemCount 会一直读到进入时的 0，
    // 所以把分页条目数同步进状态，由观察者在回调时读取当前值。
    SideEffect { itemCount = lazyItems?.itemCount ?: 0 }

    /** 副标题存转换后的文案：筛选芯片与副标题要显示同一套字形。转换是 suspend 的，放进组合作用域。 */
    fun convertSubtitle(text: String, onConverted: (String) -> Unit) {
        if (MangaXPreferencesConfig.mChineseConvert) {
            scope.launch { onConverted(MangaXChineseConverter.convert(text)) }
        } else {
            onConverted(text)
        }
    }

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
            delay(REFRESH_TIMEOUT_MS)
            finishRefresh()
        }
    }

    /**
     * 首次进入：标签和主页分页流都还没有才请求。
     *
     * 两个条件缺一不可——换筛选条件时 ViewModel 会重建 Pager 但 mTotals 仍为 0，
     * 只看 mTotals 会把标签再拉一遍。
     */
    fun loadFirstPageIfNeeded() {
        if (vm.mTotals == 0 && vm.mDiscoverComicHomeFlowPager == null) {
            startRefresh()
            vm.input(DiscoverIntent.GetComicTag())
            vm.input(DiscoverIntent.GetComicHome())
        }
    }

    /** 换条件 / 换排序都重建 Pager，旧数据不会留在新列表里 */
    fun updateComic() {
        vm.input(DiscoverIntent.GetComicHome())
        loadFirstPageIfNeeded()
    }

    fun openFilterDialog(type: Int) {
        val resp = vm.mComicTagResp ?: return
        val all = context.getString(mangaR.string.mangax_all)
        when (type) {
            R.string.discover_tag -> {
                val themes = resp.theme.take(25)
                dialogItems = listOf(all) + themes.map { it.mName }
                dialogPaths = listOf("") + themes.map { it.mPathWord.orEmpty() }
            }

            R.string.discover_location -> {
                val tops = resp.top.take(25)
                dialogItems = listOf(all) + tops.map { it.mName }
                dialogPaths = listOf("") + tops.map { it.mPathWord.orEmpty() }
            }

            else -> throw IllegalStateException("Unknow menu type!")
        }
        dialogType = type
        dialogSelected = 0
        dialogTitle = context.getString(type)
    }

    /** 顶栏"类别 / 地区"：标签还没拿到就先请求，回包里带着 type，成功后再打开弹窗 */
    fun onSelectMenu(type: Int) {
        if (vm.mComicTagResp == null) {
            vm.input(DiscoverIntent.GetComicTag(showDialog = true, type = type))
            return
        }
        openFilterDialog(type)
    }

    fun onDialogPick(index: Int) {
        val path = dialogPaths.getOrNull(index) ?: return
        val label = dialogItems.getOrNull(index) ?: return
        val type = dialogType
        dialogTitle = null
        when (type) {
            R.string.discover_tag -> {
                vm.setTheme(path)
                convertSubtitle(label) { subtitlePrefix = it }
            }

            R.string.discover_location -> {
                vm.setRegion(path)
                convertSubtitle(label) { subtitleSuffix = it }
            }

            else -> return
        }
        updateComic()
    }

    /** 更新时间 / 热度两个排序在正序与倒序之间来回切，方向记在全局事件表里 */
    fun toggleOrder(isUpdate: Boolean) {
        val instance = BaseEvent.getSIngleInstance()
        if (isUpdate) {
            val descending = instance.getBoolean(UPDATE_ORDER_KEY) == true
            instance.setBoolean(UPDATE_ORDER_KEY, !descending)
            vm.setOrder(if (descending) "datetime_updated" else "-datetime_updated")
        } else {
            val descending = instance.getBoolean(POPULAR_ORDER_KEY) == true
            instance.setBoolean(POPULAR_ORDER_KEY, !descending)
            vm.setOrder(if (descending) "popular" else "-popular")
        }
        updateComic()
    }

    /** 下拉刷新 / 点击错误提示重试：让分页源重拉第一页，收尾统一走 [finishRefresh] */
    fun refreshComic() {
        // 先撤掉错误提示：正在重试却还挂着"加载失败"会让人以为没点上；
        // 这次也失败时 doOnError 会把它重新置回来。
        error = false
        startRefresh()
        lazyItems?.refresh()
    }

    // 观察 ViewModel 输出：等价于 Fragment 里的 mVm.output，协程随组合树起落
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is DiscoverIntent.GetComicHome -> intent.mViewState
                    .doOnError { _, _ ->
                        finishRefresh()
                        // 一条数据都没有时才整屏报错；已有内容就只提示，不盖掉列表
                        if (itemCount == 0) {
                            error = true
                        } else {
                            toast(context.getString(mangaR.string.mangax_loading_error_need_refresh))
                        }
                    }
                    .doOnSuccess {
                        // 空结果同样走 Success：成功 / 失败 / 空数据三条路径都在这里收尾
                        finishRefresh()
                        error = false
                    }

                is DiscoverIntent.GetComicTag -> if (intent.showDialog) {
                    intent.mViewState
                        .doOnError { _, _ -> toast(context.getString(mangaR.string.mangax_loading_error)) }
                        .doOnSuccess { onSelectMenu(intent.type) }
                }

                else -> Unit
            }
        }
    }

    // 放在观察者注册之后：先发的意图不能依赖 SharedFlow 的 replay 兜住
    LaunchedEffect(vm) {
        loadFirstPageIfNeeded()
    }

    // 离开本页要做的两件清理：停掉兜底计时器（否则指示器状态会带到下一次进入），
    // 以及清掉排序方向（存在全局表里，不清会沿用上次的方向）。Fragment 版在 onDestroyView 做。
    DisposableEffect(Unit) {
        onDispose {
            refreshJob?.cancel()
            val instance = BaseEvent.getSIngleInstance()
            instance.remove(UPDATE_ORDER_KEY)
            instance.remove(POPULAR_ORDER_KEY)
        }
    }

    DiscoverComicScreen(
        title = stringResource(R.string.discover_comic),
        subtitle = stringResource(R.string.discover_subtitle, subtitlePrefix, subtitleSuffix),
        isError = error,
        onRetry = { refreshComic() },
        onSelectTag = { onSelectMenu(R.string.discover_tag) },
        onSelectRegion = { onSelectMenu(R.string.discover_location) },
        onSortByUpdate = { toggleOrder(isUpdate = true) },
        onSortByPopular = { toggleOrder(isUpdate = false) },
        list = {
            ComicResultList(
                items = lazyItems,
                refreshing = refreshing,
                onRefresh = { refreshComic() },
                onComicClick = onComicInfo,
            )
        },
        dialogTitle = dialogTitle,
        dialogItems = dialogItems,
        dialogSelected = dialogSelected,
        onDialogPick = { onDialogPick(it) },
        onDialogDismiss = { dialogTitle = null },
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
private fun ComicResultList(
    items: LazyPagingItems<DiscoverComicHomeResult>?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onComicClick: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val columns = MangaXGrid.resolveColumns(LocalContext.current)

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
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
                        onClick = { onComicClick(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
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
private const val REFRESH_TIMEOUT_MS = 6000L

/** 排序方向存在 BaseEvent 的布尔表里；键名沿用 Fragment 的，保证迁移前后记的是同一份状态 */
private const val UPDATE_ORDER_KEY = "DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER"
private const val POPULAR_ORDER_KEY = "DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER"
