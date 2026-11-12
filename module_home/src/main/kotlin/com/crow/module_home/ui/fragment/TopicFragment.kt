package com.crow.module_home.ui.fragment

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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.compose.TopicScreen
import com.crow.module_home.ui.compose.TopicUiState
import com.crow.module_home.ui.viewmodel.TopicViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard

/**
 * 专题页。
 *
 * 外层框架（顶栏、简介、下拉刷新、错误提示）由 [TopicScreen] 绘制；列表仍然是
 * RecyclerView + PagingDataAdapter，用 AndroidView 承载，分页与卡片回收留在原来的位置。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [TopicViewModel.output]。
 */
class TopicFragment : Fragment() {

    private companion object {

        /** 刷新兜底时长：回包一直不来时也要把头部收回去 */
        const val REFRESH_TIMEOUT_MS = 6000L
    }

    /** 专题信息由导航参数带进来（一段 JSON），解析失败就退出本页 */
    private var mTopic: Topices? = null
    private var mExited = false

    private val mVm by viewModel<TopicViewModel>()

    private var mState by mutableStateOf(TopicUiState())

    /** 分页刷新入口（Compose 侧注册） */
    private var mRefreshAction: (() -> Unit)? = null

    /** 已加载条数 */
    private var mItemCount = 0

    /** 刷新兜底计时器 */
    private var mRefreshTimeout: Job? = null

    /** 下拉刷新容器：手势与指示器都在 View 层，不依赖 Compose 嵌套滚动 */

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val topic = runCatching { toTypeEntity<Topices>(arguments?.getString(MangaXStrings.VALUE)) }.getOrNull()
        if (topic == null) {
            mExited = true
            toast(getString(mangaR.string.mangax_unknow_error))
            navigateBack()
            return
        }
        mTopic = topic
        // 标题与日期来自参数，第一帧就该有；等接口回来再补会先闪一下空标题
        mState = mState.copy(
            title = "${topic.mJournal} ${topic.mPeriod}".trim(),
            subtitle = topic.mDatetimeCreated,
        )
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // 参数解析失败时页面正在被弹出，别再去组合一棵没有数据的视图树
        if (mExited) return View(requireContext())
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    TopicScreen(
                        state = mState,
                        onBack = { goBack() },
                        onRetry = { refresh() },
                        list = { ListHost() },
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (mExited) return

        // 本页挂在 Activity 级导航图上，系统栏内边距没有外层容器负责，只能自己加
        immersionPadding(view)

        // 首帧直接转圈，等第一条数据或错误回包再停
        mState = mState.copy(isRefreshing = true)

        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    is TopicIntent.GetTopic -> {
                        intent.mViewState
                            .doOnError { _, _ ->
                                finishRefresh()
                                mState = mState.copy(isRefreshing = false, isError = true)
                            }
                            .doOnSuccess {
                                finishRefresh()
                                mState = mState.copy(isRefreshing = false, isError = false)
                            }
                    }

                    is TopicIntent.GetTopicInfo -> {
                        intent.mViewState.doOnSuccess {
                            val brief = intent.result?.let { element ->
                                runCatching { element.jsonObject["brief"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                            }.orEmpty()
                            if (brief.isEmpty() || mState.isBriefVisible) return@doOnSuccess
                            viewLifecycleOwner.lifecycleScope.launch {
                                // 简介可能是繁体：开了简繁转换就转一次（转换是 suspend 的，只能放协程里）
                                val text = if (MangaXPreferencesConfig.mChineseConvert) {
                                    MangaXChineseConverter.convert(brief)
                                } else {
                                    brief
                                }
                                mState = mState.copy(brief = text, isBriefVisible = true)
                            }
                        }
                    }
                }
            }
        }

        // 首屏 3 秒后无论如何收起转圈：请求卡住时不能让页面一直转
        viewLifecycleOwner.lifecycleScope.launch {
            delay(3_000L)
            mState = mState.copy(isRefreshing = false)
        }

        toLoadData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        finishRefresh()
        mRefreshAction = null
        mItemCount = 0
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mState = mState.copy(isRefreshing = false)
    }

    /**
     * 列表宿主：Compose 的 LazyColumn + PullToRefreshBox。
     *
     * 迁移前是 AndroidView 包 RecyclerView + SmartRefreshLayout：卡片已经是 Compose 画的，
     * 容器却是 View，下拉刷新只能靠 View 头部、配色与卡片不一致。
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ListHost() {
        val pager = mVm.mTopicFlowPage
        if (pager == null) {
            Box(modifier = Modifier.fillMaxSize())
            return
        }
        val lazyItems = pager.collectAsLazyPagingItems()

        SideEffect {
            mRefreshAction = { lazyItems.refresh() }
            mItemCount = lazyItems.itemCount
        }

        PullToRefreshBox(
            isRefreshing = mState.isRefreshing,
            onRefresh = { refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp1)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                items(count = lazyItems.itemCount) { index ->
                    val item = lazyItems[index]
                    if (item != null) {
                        ComicListCard(
                            state = ComicCardUiState(
                                name = item.mName,
                                hot = formatHotValue(item.mPopular),
                                time = item.mAuthor.joinToString { it.mName },
                                cover = item.mCover,
                            ),
                            onClick = { openComic(item.mName, item.mPathWord) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // 分页页脚：加载中 / 失败重试
                val append = lazyItems.loadState.append
                if (append is LoadState.Loading || append is LoadState.Error) {
                    item {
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
    private fun toLoadData() {
        val topic = mTopic ?: return
        mVm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
        // GetTopic 只实现带 lambda 的 dispatcher 重载：不带 lambda 会直接抛
        // 「Please use an overloaded function with a lambda」。分页流由 Compose 侧的
        // collectAsLazyPagingItems 收集，这里的 lambda 只需空实现。
        mVm.input(TopicIntent.GetTopic(topic.mPathWord)) { }
    }

    private fun refresh() {
        mState = mState.copy(isRefreshing = true, isError = false)
        // 兜底：回包一直不来也要把头部收回去
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mState = mState.copy(isRefreshing = false)
        }
        mRefreshAction?.invoke()
        mTopic?.let { mVm.input(TopicIntent.GetTopicInfo(it.mPathWord)) }
    }

    /** 收尾：取消兜底计时器（状态由调用点负责置 false，列表宿主的 LaunchedEffect 收回头部） */
    private fun finishRefresh() {
        mRefreshTimeout?.cancel()
        mRefreshTimeout = null
    }

    private fun goBack() {
        navigateBack()
    }

    private fun openComic(name: String, pathword: String) {
        if (name.isEmpty() || pathword.isEmpty()) return
        requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.NAME to name, MangaXStrings.PATH_WORD to pathword),
            navOptions = buildDefaultNavOption(),
        )
    }
}
