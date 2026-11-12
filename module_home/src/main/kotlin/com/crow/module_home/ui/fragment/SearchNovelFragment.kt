package com.crow.module_home.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXGrid
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.ui.adapter.SearchAdapterNovelRvAdapter
import com.crow.module_home.ui.compose.SearchFilter
import com.crow.module_home.ui.compose.SearchScreen
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.module_home.ui.compose.SearchCardUiState
import com.crow.module_home.ui.compose.SearchListItem

/**
 * 轻小说搜索结果页。
 *
 * 与漫画搜索页同构：外壳是 Compose（[SearchScreen]），列表仍是 RecyclerView + PagingDataAdapter。
 * 轻小说没有"汉化组"这一维度，所以筛选芯片只有三个。
 */
class SearchNovelFragment : Fragment() {

    /** 搜索页的 ViewModel 挂在 HomeFragment 上：关键词、分页流都在父页面手里。 */
    private val mVm by lazy { requireParentFragment().viewModel<HomeViewModel>().value }

    /** 芯片切换后要按 1 秒间隔防抖，不能每次点都立刻重查。 */
    private val mBaseEvent = BaseEvent.getSIngleInstance()

    private val mFilters = listOf(
        SearchFilter("", R.string.home_all),
        SearchFilter("name", R.string.home_name),
        SearchFilter("author", R.string.home_author),
    )

    private var mSelected by mutableStateOf(mFilters.first())

    /** 非空时覆盖显示在列表中央；空表示列表内容才是主角 */
    private var mTips by mutableStateOf<String?>(null)

    /** 是否已经发起过搜索：视图重建后不该把"查无结果"的提示换回引导文案 */
    private var mSearched by mutableStateOf(false)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        if (!mSearched && mTips == null) mTips = getString(R.string.home_search_tips)
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    SearchScreen(
                        filters = mFilters,
                        selected = mSelected,
                        onSelect = { filter ->
                            mSelected = filter
                            // 换筛选条件等于换查询：让 HomeFragment 用当前关键词重发一次意图
                            mBaseEvent.interval {
                                parentFragmentManager.setFragmentResult("HOME_SEARCH_VALUE", bundleOf("args" to 1))
                            }
                        },
                        tips = mTips,
                        list = { ResultList() },
                    )
                }
            }
        }
    }

    /**
     * 列表宿主：Compose 的 LazyVerticalGrid + collectAsLazyPagingItems。
     *
     * 迁移前是 AndroidView 包 RecyclerView + GridLayoutManager：卡片已经是 Compose 画的，
     * 容器却是 View，加载页脚也只能靠 View 适配器。现在与其它列表页一致。
     */
    @Composable
    private fun ResultList() {
        val pager = mVm.mNovelSearchFlowPage
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()
        val columns = MangaXGrid.resolveColumns(LocalContext.current)
        // 首屏数据到达才撤掉引导文案
        LaunchedEffect(lazyItems.itemCount) { if (lazyItems.itemCount > 0 && mTips != null) mTips = null }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            items(count = lazyItems.itemCount) { index ->
                val item = lazyItems[index]
                if (item != null) {
                    SearchListItem(
                        state = SearchCardUiState(
                            name = item.mName,
                            author = item.mAuthor.joinToString { it.mName },
                            hot = formatHotValue(item.mPopular ?: 0),
                            cover = item.mImageUrl,
                        ),
                        onClick = { openNovelInfo(item) },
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
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        parentFragmentManager.setFragmentResultListener("HOME_SEARCH_RESULT_1", viewLifecycleOwner) { _, bundle ->
            if (bundle.getBoolean(MangaXStrings.VALUE)) {
                if (mVm.mSearching) return@setFragmentResultListener
                mVm.mSearching = true
                mSearched = true
                val keyword = bundle.getString("args") ?: return@setFragmentResultListener
                mVm.input(HomeIntent.SearchNovel(keyword, mSelected.value))
                // 首屏数据到达才撤掉引导文案：请求期间留着它，列表不会先空一下
            } else {
                mSearched = false
                mTips = getString(R.string.home_search_tips)
            }
        }

        repeatOnLifecycle {
            mVm.output { intent ->
                if (intent !is HomeIntent.SearchNovel) return@output
                intent.mViewState
                    .doOnError { _, _ ->
                        mVm.mSearching = false
                        parentFragmentManager.setFragmentResult("HOME_SEARCH_REFRESH_COMPLETE", bundleOf())
                        toast(getString(mangaR.string.mangax_unknow_error))
                    }
                    .doOnSuccess {
                        parentFragmentManager.setFragmentResult("HOME_SEARCH_REFRESH_COMPLETE", bundleOf())
                        // 只有"这一次搜索"才需要处理结果：分页的后续回调不该覆盖提示文案
                        if (!mVm.mSearching) return@doOnSuccess
                        mVm.mSearching = false
                        mTips = if ((intent.searchNovelResp?.mTotal ?: 0) == 0) {
                            getString(R.string.home_saerch_null_result)
                        } else {
                            null
                        }
                    }
            }
        }
    }

    /** 结果卡片点击：导航由父页面所在的 Activity 导航图执行，本页不持有自己的 NavController。 */
    private fun openNovelInfo(item: SearchNovelResult) {
        if (item.mName.isEmpty() || item.mPathWord.isEmpty()) return
        requireParentFragment().requireActivity().navigate(
            resId = mangaR.id.appNovelInfoFragment,
            args = bundleOf(MangaXStrings.NAME to item.mName, MangaXStrings.PATH_WORD to item.mPathWord),
            navOptions = buildDefaultNavOption(),
        )
    }
}
