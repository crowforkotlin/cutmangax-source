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
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.view.MangaXScrollingRecyclerView
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.adapter.DiscoverComicAdapter
import com.crow.module_discover.ui.compose.DiscoverComicScreen
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import com.scwang.smart.refresh.header.MaterialHeader
import com.scwang.smart.refresh.layout.SmartRefreshLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.navigation.koinNavGraphViewModel
import org.koin.androidx.viewmodel.ext.android.getViewModel
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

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

    /** 漫画适配器 */
    private val mAdapter by lazy {
        DiscoverComicAdapter { navigateComicInfo(it.mName.orEmpty(), it.mPathWord.orEmpty()) }
    }

    /** 列表本体：底栏双击要滚回顶部，只能拿到 RecyclerView 实例 */
    private var mList: MangaXScrollingRecyclerView? = null

    /** 副标题两段：对应顶栏"类别 / 地区"，默认都是"全部" */
    private var mSubtitlePrefix by mutableStateOf(app.applicationContext.getString(mangaR.string.mangax_all))
    private var mSubtitleSuffix by mutableStateOf(app.applicationContext.getString(mangaR.string.mangax_all))

    private var mRefreshing by mutableStateOf(false)
    private var mError by mutableStateOf(false)

    /** 刷新兜底计时器；每次开始刷新重建，正常收尾时取消 */
    private var mRefreshTimeout: Job? = null

    /** 下拉刷新容器：手势与指示器都在 View 层，不依赖 Compose 嵌套滚动 */
    private var mRefresh: SmartRefreshLayout? = null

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
     * 列表宿主。
     *
     * 用 AndroidView 而不是 Compose 列表：分页页脚（[MangaXLoadStateAdapter]）、
     * GridLayoutManager 的 spanSize 规则和"双击底栏滚回顶部"都依附于 RecyclerView。
     *
     * 下拉刷新放在 View 层：SmartRefreshLayout 直接包住 RecyclerView，两者之间是原生嵌套滚动。
     * 换成 Compose 的 PullToRefreshBox 时手势要跨 AndroidView → Compose 的嵌套滚动桥，
     * 实测收不到 RecyclerView 的滚动余量，表现就是"下拉没反应"。
     */
    @Composable
    private fun ResultList() {
        val refreshing = mRefreshing
        // 成功 / 失败 / 超时都会把 mRefreshing 置回 false，这里负责把头部收回去。
        // LaunchedEffect 只在状态真的变化时执行，不会打断正在跟手的手势。
        LaunchedEffect(refreshing) { if (!refreshing) mRefresh?.finishRefresh() }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SmartRefreshLayout(ctx).apply {
                    setRefreshHeader(MaterialHeader(ctx))
                    setEnableLoadMore(false)
                    // 刷新期间锁住列表：否则用户继续滑动会和头部的回弹动画打架
                    setDisableContentWhenRefresh(true)
                    setOnRefreshListener { refreshComic() }
                    addView(
                        createGridList(ctx),
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                    )
                    mRefresh = this
                    // 首次进入的转圈：只播头部动画，不触发刷新监听（否则会多拉一次）
                    if (refreshing) doOnLayout { autoRefreshAnimationOnly() }
                }
            },
        )
    }

    /** 漫画网格：列数、分页页脚与"双击滚回顶部"都挂在它上面 */
    private fun createGridList(ctx: Context): MangaXScrollingRecyclerView {
        val columns = MangaXGrid.resolveColumns(ctx)
        return MangaXScrollingRecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, columns).apply {
                // 加载页脚独占一整行，卡片每行 columns 个
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int {
                        val itemCount = mAdapter.itemCount
                        return if (position == itemCount && itemCount > 0) columns else 1
                    }
                }
            }
            adapter = mAdapter.withLoadStateFooter(MangaXLoadStateAdapter { mAdapter.retry() })
            overScrollMode = View.OVER_SCROLL_NEVER
            val padding = resources.getDimensionPixelSize(baseR.dimen.base_dp1)
            setPadding(padding, 0, padding, 0)
            isVerticalScrollBarEnabled = true
            mList = this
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
                                if (mAdapter.itemCount == 0) {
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
                    mList?.scrollToTop()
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
        mVm.mDiscoverComicHomeFlowPager?.onCollect(this) {
            mAdapter.submitData(it)
        }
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
        mAdapter.refresh()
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
        mRefresh = null
        mList = null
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
            mAdapter.submitData(PagingData.empty())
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
        mList?.stopScroll()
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
