package com.crow.module_discover.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.application.app
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.compose.DiscoverComicScreen
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.navigation.koinNavGraphViewModel
import org.koin.androidx.viewmodel.ext.android.getViewModel
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.module_discover.ui.compose.ComicCardUiState
import com.crow.module_discover.ui.compose.ComicListCard
import androidx.compose.runtime.rememberCoroutineScope

/**
 * 发现页（漫画）。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [DiscoverViewModel.output]。
 * 列表仍然是 RecyclerView + PagingDataAdapter（分页、回收交给 paging），
 * 顶栏、筛选弹窗、刷新容器与错误提示由 [DiscoverComicScreen] 绘制。
 */
class DiscoverComicFragment : Fragment() {

    companion object {

        const val COMIC = "Discover_Comic"

        /** Argument the drawer uses to ask for the novel side of this screen. */
        const val NOVEL_SECTION_ARG = "novel_section"

        /**
         * 刷新兜底时长。
         *
         * 分页回包可能永远不来（分页源被替换、协程异常退出、网络挂起），
         * 那时没有任何回调会复位指示器，所以到点无条件收回。
         */
        private const val REFRESH_TIMEOUT_MS = 6000L
    }

    /** (Activity级别) 发现页VM */
    private val mVm by koinNavGraphViewModel<DiscoverViewModel>(mangaR.id.app_main_fragment_nav)

    /** 全局VM：底栏双击事件、退出确认都挂在这里 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    /** 列表滚动状态：底栏双击要滚回顶部（由 Compose 侧注册） */
    private var mGridState: LazyGridState? = null

    /** 分页数据刷新入口（由 Compose 侧注册） */
    private var mRefreshAction: (() -> Unit)? = null

    /** 当前已加载条数：整屏错误提示只在该为 0 时显示 */
    private var mItemCount = 0

    /** 回到顶部（Compose 侧注册，必须用带帧时钟的作用域执行动画） */
    private var mScrollToTop: (() -> Unit)? = null

    /** 副标题两段：对应顶栏"类别 / 地区"，默认都是"全部" */
    private var mSubtitlePrefix by mutableStateOf(app.applicationContext.getString(mangaR.string.mangax_all))
    private var mSubtitleSuffix by mutableStateOf(app.applicationContext.getString(mangaR.string.mangax_all))

    private var mRefreshing by mutableStateOf(false)
    private var mError by mutableStateOf(false)

    /** 刷新兜底计时器；每次开始刷新重建，正常收尾时取消 */
    private var mRefreshTimeout: Job? = null

    /** 筛选弹窗：标题为空表示不显示 */
    private var mDialogTitle by mutableStateOf<String?>(null)
    private var mDialogType by mutableStateOf(0)
    private var mDialogItems by mutableStateOf<List<String>>(emptyList())
    private var mDialogPaths by mutableStateOf<List<String>>(emptyList())
    private var mDialogSelected by mutableStateOf(0)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    DiscoverComicScreen(
                        title = stringResource(R.string.discover_comic),
                        subtitle = stringResource(R.string.discover_subtitle, mSubtitlePrefix, mSubtitleSuffix),
                        isError = mError,
                        onRetry = { refreshComic() },
                        onSelectTag = { onSelectMenu(R.string.discover_tag) },
                        onSelectRegion = { onSelectMenu(R.string.discover_location) },
                        onSortByUpdate = { toggleOrder(isUpdate = true) },
                        onSortByPopular = { toggleOrder(isUpdate = false) },
                        list = { ResultList() },
                        dialogTitle = mDialogTitle,
                        dialogItems = mDialogItems,
                        dialogSelected = mDialogSelected,
                        onDialogPick = { onDialogPick(it) },
                        onDialogDismiss = { mDialogTitle = null },
                    )
                }
            }
        }
    }

    /**
     * 列表宿主：Compose 的 LazyVerticalGrid + PullToRefreshBox。
     *
     * 迁移前这里是 AndroidView 包 RecyclerView + SmartRefreshLayout：卡片本身已经是 Compose，
     * 列表容器却还是 View，下拉刷新只能靠 View 的头部，颜色跟 Compose 主题脱节。
     * 换成 Compose 列表后，刷新指示器与主页同一套（跟随主题），双击回顶部也改用 LazyGridState。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ResultList() {
        val pager = mVm.mDiscoverComicHomeFlowPager
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val gridState = rememberLazyGridState()
        val columns = MangaXGrid.resolveColumns(LocalContext.current)

        // 把滚动状态与刷新入口交给 Fragment 侧使用（底栏双击、错误重试）。
        // 滚动动画必须在带 MonotonicFrameClock 的作用域里跑，用组合内的 rememberCoroutineScope；
        // 用 viewLifecycleOwner.lifecycleScope 会抛「A MonotonicFrameClock is not available」。
        val scope = rememberCoroutineScope()
        SideEffect {
            mGridState = gridState
            mRefreshAction = { lazyItems.refresh() }
            mItemCount = lazyItems.itemCount
            mScrollToTop = { scope.launch { gridState.animateScrollToItem(0) } }
        }

        PullToRefreshBox(
            isRefreshing = mRefreshing,
            onRefresh = { refreshComic() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = lazyItems.itemCount) { index ->
                    val item = lazyItems[index]
                    if (item != null) {
                        ComicListCard(
                            state = ComicCardUiState(
                                name = item.mName.orEmpty(),
                                hot = formatHotValue(item.mPopular),
                                time = item.mDatetimeUpdated.orEmpty(),
                                cover = item.mImageUrl.orEmpty(),
                            ),
                            onClick = { navigateComicInfo(item.mName.orEmpty(), item.mPathWord.orEmpty()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 分页页脚：加载中 / 出错重试，独占一整行
                val append = lazyItems.loadState.append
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
                                is LoadState.Error -> TextButton(onClick = { lazyItems.retry() }) {
                                    Text(text = stringResource(mangaR.string.mangax_loading_error_need_refresh))
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 返回键：发现页是底栏第一层，连按两次才退出
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            appEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                    toast(getString(baseR.string.base_exit_app))
                }

                override fun onIntervalFailure(gapTime: Long) {
                    requireActivity().finish()
                    exitProcess(0)
                }
            })
        }

        // 意图观察者
        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    is DiscoverIntent.GetComicHome -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                finishRefresh()
                                // 一条数据都没有时才整屏报错；已有内容就只提示，不盖掉列表
                                if (mItemCount == 0) {
                                    mError = true
                                } else {
                                    toast(getString(mangaR.string.mangax_loading_error_need_refresh))
                                }
                            }
                            .doOnSuccess {
                                // 空结果同样走 Success：三条路径（成功 / 失败 / 空数据）
                                // 都在这里或 doOnError 里收尾，指示器不会留在屏幕上。
                                finishRefresh()
                                mError = false
                            }
                    }

                    is DiscoverIntent.GetComicTag -> {
                        if (intent.showDialog) {
                            intent.mViewState
                                .doOnError { _, _ -> toast(getString(mangaR.string.mangax_loading_error)) }
                                .doOnSuccess { onSelectMenu(intent.type) }
                        }
                    }

                    else -> {}
                }
            }
        }

        // 双击底栏回到列表顶部
        repeatOnLifecycle {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP &&
                    event.second is Int &&
                    event.second == mangaR.id.main_menu_discovery_comic
                ) {
                    mScrollToTop?.invoke()
                    refreshComic()
                }
            }
        }

        // 抽屉的"轻小说"入口：先切到本页，再由本页把轻小说那一半推上去
        if (arguments?.getBoolean(NOVEL_SECTION_ARG) == true) {
            view.post { showNovelSide() }
        }

        // 放在观察者注册之后：首次进入的请求与分页流的收集都要有人接住
        toCollectViewModelState()
    }

    /** 收集状态 */
    private fun toCollectViewModelState() {
        if (mVm.mTotals == 0 && mVm.mDiscoverComicHomeFlowPager == null) {
            // 首次进入：直接转圈，等第一条数据或错误回包再停
            startRefresh()
            mVm.input(DiscoverIntent.GetComicTag()) // 获取标签
            mVm.input(DiscoverIntent.GetComicHome()) // 获取发现主页
        }
        // 分页流由 Compose 侧的 collectAsLazyPagingItems 收集，这里不再手动 submitData
    }

    /**
     * 下拉刷新 / 点击错误提示重试。
     *
     * 手势由 SmartRefreshLayout 接管，这里只负责把分页源重新拉一遍；
     * 这次加载同样会走 [DiscoverIntent.GetComicHome] 的回包（成功 / 失败），
     * 所以收尾（收起头部）只有 [finishRefresh] 一处。
     */
    private fun refreshComic() {
        // 先撤掉错误提示：正在重试却还挂着"加载失败"会让人以为没点上；
        // 如果这次也失败，doOnError 会把它重新置回来。
        mError = false
        startRefresh()
        mRefreshAction?.invoke()
    }

    /**
     * 标记刷新开始并挂兜底计时器。
     *
     * 复位不能只依赖回包：分页请求可能被替换、协程可能异常退出、网络可能一直挂着，
     * 那时三条路径一个都不会走。计时器到点无条件收尾，等价于 finally。
     */
    private fun startRefresh() {
        mRefreshing = true
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            finishRefresh()
        }
    }

    /** 收尾：成功 / 失败 / 超时三条路径共用；头部由列表宿主的 LaunchedEffect 收回 */
    private fun finishRefresh() {
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        mRefreshing = false
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // mRefreshing 挂在 Fragment 上而不是视图上：视图重建时它会原样留着。
        // 这里顺手收尾，否则离开页面时正在转的头部会带到下一次进入。
        finishRefresh()
        mGridState = null
        mRefreshAction = null
        mScrollToTop = null
        mItemCount = 0
        MangaXProgressFactory.clear()
        BaseEvent.getSIngleInstance().remove("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER")
        BaseEvent.getSIngleInstance().remove("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER")
    }

    /**
     * Opens the novel half of the discover screen.
     *
     * `appNovelDiscoverFragment` is a destination of the activity graph, and this
     * fragment sits in the nested one, so the activity's controller performs the
     * navigation.
     */
    fun showNovelSide() {
        runCatching {
            requireActivity().navigate(mangaR.id.appNovelDiscoverFragment, null)
        }
    }

    /** 导航至漫画页 */
    private fun navigateComicInfo(name: String, pathword: String) {
        if (name.isEmpty() || pathword.isEmpty()) return
        requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
        )
    }

    /** 更新时间 / 热度两个排序在正序与倒序之间来回切，顺序状态记在全局事件里 */
    private fun toggleOrder(isUpdate: Boolean) {
        val instance = BaseEvent.getSIngleInstance()
        if (isUpdate) {
            val descending = instance.getBoolean("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER") == true
            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER", !descending)
            mVm.setOrder(if (descending) "datetime_updated" else "-datetime_updated")
        } else {
            val descending = instance.getBoolean("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER") == true
            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER", !descending)
            mVm.setOrder(if (descending) "popular" else "-popular")
        }
        updateComic()
    }

    /**
     * 更新漫画
     *
     * 换筛选条件 / 换排序都要把旧分页清掉，否则新旧数据会在同一个列表里交替出现。
     */
    private fun updateComic() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 换条件时 ViewModel 会重建 Pager，Compose 侧的 collectAsLazyPagingItems
            // 监听到新的 Flow 后自动重新收集，不需要手动清空旧数据
            mVm.input(DiscoverIntent.GetComicHome())
            toCollectViewModelState()
        }
    }

    /** 顶栏"类别 / 地区"：标签还没拿到就先请求，拿到后由意图回调再打开弹窗 */
    private fun onSelectMenu(type: Int) {
        if (mVm.mComicTagResp == null) {
            mVm.input(DiscoverIntent.GetComicTag(showDialog = true, type = type))
            return
        }
        openFilterDialog(type)
    }

    private fun openFilterDialog(type: Int) {
        val resp = mVm.mComicTagResp ?: return
        val all = getString(mangaR.string.mangax_all)
        when (type) {
            R.string.discover_tag -> {
                val themes = resp.theme.take(25)
                mDialogItems = listOf(all) + themes.map { it.mName }
                mDialogPaths = listOf("") + themes.map { it.mPathWord.orEmpty() }
            }

            R.string.discover_location -> {
                val tops = resp.top.take(25)
                mDialogItems = listOf(all) + tops.map { it.mName }
                mDialogPaths = listOf("") + tops.map { it.mPathWord.orEmpty() }
            }

            else -> error("Unknow menu type!")
        }
        mDialogType = type
        mDialogSelected = 0
        mDialogTitle = getString(type)
    }

    private fun onDialogPick(index: Int) {
        val path = mDialogPaths.getOrNull(index) ?: return
        val label = mDialogItems.getOrNull(index) ?: return
        val type = mDialogType
        mDialogTitle = null
        when (type) {
            R.string.discover_tag -> {
                mVm.setTheme(path)
                viewLifecycleOwner.lifecycleScope.tryConvert(label) { mSubtitlePrefix = it }
            }

            R.string.discover_location -> {
                mVm.setRegion(path)
                viewLifecycleOwner.lifecycleScope.tryConvert(label) { mSubtitleSuffix = it }
            }

            else -> return
        }
        updateComic()
    }
}
