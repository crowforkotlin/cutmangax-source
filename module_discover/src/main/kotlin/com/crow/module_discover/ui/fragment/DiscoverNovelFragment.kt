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
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_discover.R
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.ui.adapter.DiscoverNovelAdapterAdapter
import com.crow.module_discover.ui.compose.DiscoverNovelScreen
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.base.R as baseR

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

    private var mRefreshing by mutableStateOf(false)
    private var mError by mutableStateOf(false)

    /** 刷新兜底计时器 */
    private var mRefreshTimeout: Job? = null

    /** 分页刷新入口（Compose 侧注册） */
    private var mRefreshAction: (() -> Unit)? = null

    /** 已加载条数：整屏错误判断用 */
    private var mItemCount = 0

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
     * 列表宿主：Compose 的 LazyVerticalGrid + PullToRefreshBox。
     *
     * 迁移前是 AndroidView 包 RecyclerView + SmartRefreshLayout：卡片读 XML 固定色、
     * 下拉刷新走 View 头部，颜色与 Compose 主题脱节。现在与漫画/番剧页同一套写法。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ResultList() {
        val pager = mDiscoverVM.mDiscoverNovelHomeFlowPager
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val gridState = rememberLazyGridState()
        val columns = MangaXGrid.resolveColumns(LocalContext.current)

        SideEffect {
            mRefreshAction = { lazyItems.refresh() }
            mItemCount = lazyItems.itemCount
        }

        PullToRefreshBox(
            isRefreshing = mRefreshing,
            onRefresh = { refreshNovel() },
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
                            onClick = {
                                navigateBookNovelInfo(item.mPathWord.orEmpty(), item.mName.orEmpty())
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 分页页脚：加载中 / 失败重试，独占一整行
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

    /** 下拉刷新 / 点击错误提示重试：让分页源重拉第一页 */
    private fun refreshNovel() {
        mError = false
        mRefreshing = true
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mRefreshing = false
        }
        mRefreshAction?.invoke()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
        mRefreshAction = null
        mItemCount = 0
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
                        if (mItemCount == 0) mError = true
                    }
                    .doOnSuccess {
                        mRefreshTimeout?.cancel()
                        mRefreshTimeout = null
                        mRefreshing = false
                        mError = false
                    }
            }
        }

        // 分页流由 Compose 侧的 collectAsLazyPagingItems 收集，这里不再手动 submitData

    }
}
