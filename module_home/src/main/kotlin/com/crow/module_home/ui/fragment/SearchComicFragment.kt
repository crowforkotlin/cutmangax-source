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
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult
import com.crow.module_home.ui.adapter.SearchAdapterComicRvAdapter
import com.crow.module_home.ui.compose.SearchFilter
import com.crow.module_home.ui.compose.SearchScreen
import com.crow.module_home.ui.viewmodel.HomeViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 漫画搜索结果页。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [HomeViewModel.output]。
 * 列表仍然是 RecyclerView + PagingDataAdapter（分页、回收交给 paging），
 * 只是条目内容换成 Compose 渲染，外壳（筛选芯片 / 提示文案）由 [SearchScreen] 绘制。
 */
class SearchComicFragment : Fragment() {

    /** 搜索页的 ViewModel 挂在 HomeFragment 上：关键词、分页流都在父页面手里。 */
    private val mVm by lazy { requireParentFragment().viewModel<HomeViewModel>().value }

    /** 芯片切换后要按 1 秒间隔防抖，不能每次点都立刻重查。 */
    private val mBaseEvent = BaseEvent.newInstance()

    private val mFilters = listOf(
        SearchFilter("", R.string.home_all),
        SearchFilter("name", R.string.home_name),
        SearchFilter("author", R.string.home_author),
        SearchFilter("local", R.string.home_local),
    )

    private var mSelected by mutableStateOf(mFilters.first())

    /** 非空时覆盖显示在列表中央；空表示列表内容才是主角 */
    private var mTips by mutableStateOf<String?>(null)

    /** 是否已经发起过搜索：视图重建后不该把"查无结果"的提示换回引导文案 */
    private var mSearched by mutableStateOf(false)

    private val mAdapter by lazy {
        SearchAdapterComicRvAdapter { item -> openComicInfo(item) }
    }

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
                                parentFragmentManager.setFragmentResult("HOME_SEARCH_VALUE", bundleOf("args" to 0))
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
     * 列表宿主。
     *
     * 用 AndroidView 而不是 Compose 列表：分页页脚（[MangaXLoadStateAdapter]）和
     * GridLayoutManager 的 spanSize 规则都依附于 RecyclerView，改成 Compose 列表要重写一遍，
     * 与"列表仍用 RecyclerView"的约定也不一致。
     */
    @Composable
    private fun ResultList() {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val columns = MangaXGrid.resolveColumns(ctx)
                RecyclerView(ctx).apply {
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
                }
            },
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        parentFragmentManager.setFragmentResultListener("HOME_SEARCH_RESULT_0", viewLifecycleOwner) { _, bundle ->
            if (bundle.getBoolean(MangaXStrings.VALUE)) {
                if (mVm.mSearching) return@setFragmentResultListener
                mVm.mSearching = true
                mSearched = true
                val keyword = bundle.getString("args") ?: return@setFragmentResultListener
                mVm.input(HomeIntent.SearchComic(keyword, mSelected.value))
                // 首屏数据到达才撤掉引导文案：请求期间留着它，列表不会先空一下
                mVm.mComicSearchFlowPage?.onCollect(this) {
                    if (mTips != null) mTips = null
                    mAdapter.submitData(it)
                }
            } else {
                // 关键词被清空：回到引导文案，保留上一次的结果列表不动
                mSearched = false
                mTips = getString(R.string.home_search_tips)
            }
        }

        repeatOnLifecycle {
            mVm.output { intent ->
                if (intent !is HomeIntent.SearchComic) return@output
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
                        mTips = if ((intent.searchComicResp?.mTotal ?: 0) == 0) {
                            getString(R.string.home_saerch_null_result)
                        } else {
                            null
                        }
                    }
            }
        }
    }

    /** 结果卡片点击：导航由父页面所在的 Activity 导航图执行，本页不持有自己的 NavController。 */
    private fun openComicInfo(item: SearchComicResult) {
        if (item.mName.isEmpty() || item.mPathWord.isEmpty()) return
        requireParentFragment().requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.NAME to item.mName, MangaXStrings.PATH_WORD to item.mPathWord),
            navOptions = buildDefaultNavOption(),
        )
    }
}
