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
import com.crow.module_home.ui.adapter.TopicListAdapter
import com.crow.module_home.ui.compose.TopicScreen
import com.crow.module_home.ui.compose.TopicUiState
import com.crow.module_home.ui.viewmodel.TopicViewModel
import com.scwang.smart.refresh.header.MaterialHeader
import com.scwang.smart.refresh.layout.SmartRefreshLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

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

    private var mAdapter: TopicListAdapter? = null

    /** 刷新兜底计时器 */
    private var mRefreshTimeout: Job? = null

    /** 下拉刷新容器：手势与指示器都在 View 层，不依赖 Compose 嵌套滚动 */
    private var mRefresh: SmartRefreshLayout? = null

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

        // 适配器要在 AndroidView 的 factory 之前建好：它需要视图生命周期作用域来做简繁转换
        mAdapter = TopicListAdapter(viewLifecycleOwner.lifecycleScope) { name, pathword -> openComic(name, pathword) }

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
        mRefresh = null
        // 刷新状态挂在 Fragment 上：离开时正在转的话，回来会一直转
        mState = mState.copy(isRefreshing = false)
        mAdapter = null
    }

    /**
     * 列表宿主。
     *
     * 分页、页脚重试都依附于 RecyclerView，所以列表仍然用 AndroidView 承载，
     * 只有外层框架换成了 Compose。
     *
     * 下拉刷新放在 View 层（SmartRefreshLayout 包住 RecyclerView）：RecyclerView 在 AndroidView
     * 里发不出 Compose 侧的嵌套滚动，PullToRefreshBox 收不到手势。
     */
    @Composable
    private fun ListHost() {
        val refreshing = mState.isRefreshing
        // 成功 / 失败 / 超时都会把 isRefreshing 置回 false，这里负责把头部收回去
        LaunchedEffect(refreshing) { if (!refreshing) mRefresh?.finishRefresh() }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val list = RecyclerView(ctx).apply {
                    layoutManager = LinearLayoutManager(ctx)
                    adapter = mAdapter
                    overScrollMode = View.OVER_SCROLL_NEVER
                    val padding = resources.getDimensionPixelSize(baseR.dimen.base_dp1)
                    setPadding(padding, 0, padding, 0)
                    isVerticalScrollBarEnabled = true
                }
                SmartRefreshLayout(ctx).apply {
                    setRefreshHeader(MaterialHeader(ctx))
                    setEnableLoadMore(false)
                    setDisableContentWhenRefresh(true)
                    setOnRefreshListener { refresh() }
                    addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    mRefresh = this
                    // 首次进入的转圈：只播头部动画，不触发刷新监听
                    if (refreshing) doOnLayout { autoRefreshAnimationOnly() }
                }
            },
        )
    }

    private fun toLoadData() {
        val topic = mTopic ?: return
        mVm.input(TopicIntent.GetTopicInfo(topic.mPathWord))
        mVm.input(TopicIntent.GetTopic(topic.mPathWord)) {
            mVm.mTopicFlowPage?.onCollect(this) { mAdapter?.submitData(it) }
        }
    }

    private fun refresh() {
        mState = mState.copy(isRefreshing = true, isError = false)
        // 兜底：回包一直不来也要把头部收回去
        mRefreshTimeout?.cancel()
        mRefreshTimeout = viewLifecycleOwner.lifecycleScope.launch {
            delay(REFRESH_TIMEOUT_MS)
            mState = mState.copy(isRefreshing = false)
        }
        mAdapter?.refresh()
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
