package com.crow.module_discover.ui.fragment

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.adapter.DiscoverNovelAdapterAdapter
import com.crow.module_discover.ui.compose.DiscoverNovelScreen
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import com.scwang.smart.refresh.header.MaterialHeader
import com.scwang.smart.refresh.layout.SmartRefreshLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/**
 * 发现页（轻小说）。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [DiscoverViewModel.output]。
 * 列表仍然是 RecyclerView + PagingDataAdapter，顶栏与错误提示由
 * [DiscoverNovelScreen] 绘制；下拉刷新由列表宿主里的 SmartRefreshLayout（View 层）接管。
 */
class DiscoverNovelFragment : Fragment() {

    companion object {

        /** Fully-qualified name of the novel detail screen. */
        private const val NOVEL_ACTIVITY = "com.crow.module_book.ui.activity.NovelActivity"

        /** 刷新兜底时长：回包一直不来时也要把头部收回去 */
        private const val REFRESH_TIMEOUT_MS = 6000L

        fun newInstance() = DiscoverNovelFragment()
    }

    // 共享 发现VM
    private val mDiscoverVM by viewModel<DiscoverViewModel>()

    // 轻小说适配器
    private val mAdapter by lazy {
        DiscoverNovelAdapterAdapter { navigateBookNovelInfo(it.mPathWord.orEmpty(), it.mName.orEmpty()) }
    }

    private var mRefreshing by mutableStateOf(false)
    private var mError by mutableStateOf(false)

    /** 刷新兜底计时器 */
    private var mRefreshTimeout: Job? = null

    /** 下拉刷新容器：手势与指示器都在 View 层 */
    private var mRefresh: SmartRefreshLayout? = null

    private fun navigateBookNovelInfo(pathword: String, name: String) {
        // The detail is opened as its own screen. Navigating to it through the graph
        // returned without changing anything: the caller lives in the nested fragment
        // graph while the destination belongs to the activity graph.
        // Launched by class name: this module does not depend on module_book, and the
        // detail screen belongs to it.
        startActivity(
            Intent().apply {
                setClassName(requireContext(), NOVEL_ACTIVITY)
                putExtra(MangaXStrings.PATH_WORD, pathword)
                // `BookInfoFragment.mName` calls navigateBack() when the title argument
                // is missing, and that needs a NavController — which a standalone
                // screen does not have. Passing the title keeps that path unused.
                putExtra(MangaXStrings.NAME, name)
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (mDiscoverVM.mNovelHomeData != null) return

        // 首次进入也要有转圈：头部动画由列表宿主在创建时点亮
        mRefreshing = true
        mDiscoverVM.input(DiscoverIntent.GetNovelHome()) // 获取发现主页
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    DiscoverNovelScreen(
                        title = stringResource(R.string.discover_novel),
                        isError = mError,
                        onRetry = { refreshNovel() },
                        list = { ResultList() },
                    )
                }
            }
        }
    }

    /**
     * 列表宿主：分页页脚与 GridLayoutManager 的 spanSize 规则都依附于 RecyclerView。
     *
     * 下拉刷新放在 View 层（SmartRefreshLayout 包 RecyclerView），与漫画发现页一致：
     * Compose 的 PullToRefreshBox 收不到 AndroidView 里 RecyclerView 的嵌套滚动。
     */
    @Composable
    private fun ResultList() {
        val refreshing = mRefreshing
        // 成功 / 失败 / 超时都会把 mRefreshing 置回 false，这里负责把头部收回去
        LaunchedEffect(refreshing) { if (!refreshing) mRefresh?.finishRefresh() }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SmartRefreshLayout(ctx).apply {
                    setRefreshHeader(MaterialHeader(ctx))
                    setEnableLoadMore(false)
                    setDisableContentWhenRefresh(true)
                    setOnRefreshListener { refreshNovel() }
                    addView(
                        createGridList(ctx),
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                    )
                    mRefresh = this
                    // 首次进入的转圈：只播头部动画，不触发刷新监听
                    if (refreshing) doOnLayout { autoRefreshAnimationOnly() }
                }
            },
        )
    }

    /** 小说网格 */
    private fun createGridList(ctx: Context): RecyclerView {
        return RecyclerView(ctx).apply {
            // 列数跟随窗口宽度：写死 3 列时，平板横屏会把卡片拉成巨幅
            val columns = MangaXGrid.resolveColumns(ctx)
            layoutManager = GridLayoutManager(ctx, columns).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int {
                        val itemCount = mAdapter.itemCount
                        return if (position == itemCount && itemCount > 0) columns else 1
                    }
                }
            }
            adapter = mAdapter.withLoadStateFooter(MangaXLoadStateAdapter { mAdapter.retry() })
            overScrollMode = View.OVER_SCROLL_NEVER
        }
    }

    /** 下拉刷新 / 点击错误提示重试：让分页源重拉第一页 */
    private fun refreshNovel() {
        mError = false
        mRefreshing = true
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mRefreshing = false
        }
        mAdapter.refresh()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        mRefresh = null
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mRefreshing = false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 意图观察者
        repeatOnLifecycle {
            mDiscoverVM.output { intent ->
                if (intent !is DiscoverIntent.GetNovelHome) return@output
                intent.mViewState
                    .doOnError { code, msg ->
                        mRefreshTimeout?.cancel()
                        mRefreshTimeout = null
                        mRefreshing = false
                        // 解析地址失败 且 Resumed的状态才提示
                        if (code == BaseViewState.Error.UNKNOW_HOST && isResumed) {
                            view.showSnackBar(msg ?: getString(mangaR.string.mangax_loading_error))
                        }
                        // 一条数据都没有时才整屏报错；已有内容就保留列表
                        if (mAdapter.itemCount == 0) mError = true
                    }
                    .doOnSuccess {
                        mRefreshTimeout?.cancel()
                        mRefreshTimeout = null
                        mRefreshing = false
                        mError = false
                    }
            }
        }

        // 收集状态 通知适配器
        repeatOnLifecycle {
            mDiscoverVM.mDiscoverNovelHomeFlowPager?.collect {
                // A pager created on an earlier visit still emits before this view has
                // built its adapter, so the collect waits for the view instead of
                // touching a lateinit that is not ready yet.
                mAdapter.submitData(it)
            }
        }
    }
}
