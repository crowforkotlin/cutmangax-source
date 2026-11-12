package com.crow.module_home.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.compose.foundation.ScrollState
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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_home.R
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.adapter.HomeVpAdapter
import com.crow.module_home.ui.compose.HomeScreen
import com.crow.module_home.ui.compose.HomeUiState
import com.crow.module_home.ui.viewmodel.HomeViewModel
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
 * 首页。
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView；
 * 它的 onOutput 等价于下面的 [repeatOnLifecycle] + [HomeViewModel.output]。
 * 轮播与正文本来就是 Compose，现在整页（顶栏、刷新、错误、搜索层）都在同一棵组合树里，
 * 不再由 ComposeView 中转。
 */
class HomeFragment : Fragment() {

    /**
     * 静态区
     *
     * 2023-09-17 01:28:03 周日 上午
     */
    companion object {
        const val HOME = "HOME"
        const val ICON = "ICON"
        const val SEARCH = "SEARCH"
    }

    /** 全局VM：抽屉、公告、账户头像都走这条总线 */
    private val mMangaXVm: MangaXViewModel by lazy {
        getViewModel<MangaXViewModel>(
            qualifier = null,
            ownerProducer = { BaseViewModelStore },
            parameters = null,
        )
    }

    /**
     * 主页 VM
     *
     * 2023-09-17 01:27:48 周日 上午
     */
    private val mVm by koinNavGraphViewModel<HomeViewModel>(mangaR.id.app_main_fragment_nav)

    /**
     * 全局 Event 事件
     *
     * 2023-09-17 01:28:34 周日 上午
     */
    private val mBaseEvent by lazy { BaseEvent.getSIngleInstance() }

    private var mState by mutableStateOf(HomeUiState())

    /**
     * 滚动位置放在 Fragment 上而不是组合里：进出搜索层会重建首页内容，
     * 由这里持有才能回到原来的位置。
     */
    private val mScrollState = ScrollState(0)

    /** 搜索层的 ViewPager2：切 tab 要驱动它，刷新要知道当前页 */
    private var mSearchVp: ViewPager2? = null

    /** 搜索刷新的兜底计时器：接口不回来也不能一直转圈 */
    private var mSearchRefreshJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    HomeScreen(
                        state = mState,
                        scrollState = mScrollState,
                        banners = mVm.mBanners,
                        recommend = mVm.mRecommend,
                        topics = mVm.mTopics,
                        onOpenDrawer = { openDrawer() },
                        onNotice = { mMangaXVm.sendEvent(MangaXEvent.APP_NOTICE_DIALOG) },
                        onSearch = { showSearch() },
                        onSearchBack = { hideSearch() },
                        onQueryChange = { mState = mState.copy(searchQuery = it) },
                        onSearchSubmit = { submitSearch() },
                        onSearchTabChange = { tab ->
                            mState = mState.copy(searchTab = tab)
                            mSearchVp?.currentItem = tab
                        },
                        onSearchRefresh = { submitSearch(fromRefresh = true) },
                        onHomeRefresh = { refreshHome() },
                        onRetry = { refreshHome() },
                        onBannerClick = { banner ->
                            mBaseEvent.interval {
                                openComicInfo(banner.mBrief, banner.mComic?.mPathWord ?: return@interval)
                            }
                        },
                        onRecommendClick = { name, pathword -> openComicInfo(name, pathword) },
                        onTopicClick = { topic -> openTopic(topic) },
                        onRecommendRefresh = { mVm.input(HomeIntent.GetRecPageByRefresh()) },
                        searchShell = { SearchPager() },
                    )
                }
            }
        }
    }

    /**
     * 搜索层里的分页容器。
     *
     * ViewPager2 承载两个 Fragment，Compose 侧没有等价物（HorizontalPager 不能托管 Fragment），
     * 所以用 AndroidView 承载；tab 与页码通过状态双向同步。
     *
     * 两个子页面在这里现建：视图重建（切页返回、旋转）时 FragmentStateAdapter 会重新 add，
     * 复用旧实例会撞上"Fragment already added"，与旧实现"每次重建都新建子页面"一致。
     */
    @Composable
    private fun SearchPager() {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ViewPager2(ctx).apply {
                    adapter = HomeVpAdapter(
                        mutableListOf<Fragment>(SearchComicFragment(), SearchNovelFragment()),
                        childFragmentManager,
                        viewLifecycleOwner.lifecycle,
                    )
                    offscreenPageLimit = 2
                    registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                        override fun onPageSelected(position: Int) {
                            if (mState.searchTab != position) mState = mState.copy(searchTab = position)
                        }
                    })
                    mSearchVp = this
                }
            },
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 返回键：搜索打开时先收起搜索层，否则连按两次退出应用
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            if (mState.searchVisible) {
                hideSearch()
                return@addCallback
            }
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

        // 头像：登录 / 改头像后由 MangaXViewModel 推送，顶栏跟着换
        repeatOnLifecycle {
            mMangaXVm.mAccount.collectLatest { account ->
                loadIcon(account?.mIcon, resources.getDimension(baseR.dimen.base_dp14)) { drawable ->
                    mState = mState.copy(avatar = drawable)
                }
            }
        }

        // 双击底栏"主页"：滚回顶部并刷新，与其它一级页面保持一致
        repeatOnLifecycle {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP &&
                    event.second is Int &&
                    event.second == mangaR.id.main_menu_homepage
                ) {
                    // 回到顶部是挂起操作，交给视图生命周期作用域，避免离开页面后还在滚
                    viewLifecycleOwner.lifecycleScope.launch { mScrollState.scrollTo(0) }
                    refreshHome()
                }
            }
        }

        // 搜索子页面回传：切换筛选条件、刷新完成
        childFragmentManager.setFragmentResultListener("HOME_SEARCH_VALUE", viewLifecycleOwner) { _, bundle ->
            submitSearch(code = bundle.getInt("args"))
        }
        childFragmentManager.setFragmentResultListener("HOME_SEARCH_REFRESH_COMPLETE", viewLifecycleOwner) { _, _ ->
            mSearchRefreshJob?.cancel()
            mState = mState.copy(searchRefreshing = false)
        }

        // 导航图带 initSearchView 参数进来时提前建好搜索层（旧实现同样只创建不展开）
        if (arguments?.getBoolean("initSearchView", false) == true) {
            mState = mState.copy(searchCreated = true)
        }

        repeatOnLifecycle {
            mVm.output { intent ->
                when (intent) {
                    // 正常加载数据、反馈View
                    is HomeIntent.GetHomePage -> {
                        intent.mViewState
                            .doOnSuccess {
                                mState = mState.copy(homeRefreshing = false, contentVisible = true, errorVisible = false)
                                if (savedInstanceState != null) {
                                    viewLifecycleOwner.lifecycleScope.launch {
                                        // 内容刚进组合树，等一帧再滚，否则列表还没量出高度
                                        delay(16)
                                        mScrollState.scrollTo(mVm.getScrollY() ?: return@launch)
                                    }
                                }
                            }
                            .doOnError { _, _ ->
                                mState = mState.copy(homeRefreshing = false)
                                if (mVm.mBanners.value.isEmpty()) {
                                    mState = mState.copy(contentVisible = false, errorVisible = true)
                                } else {
                                    // 有旧数据就继续显示，只在列表为空时整屏报错
                                    mState = mState.copy(contentVisible = true, errorVisible = false)
                                }
                            }
                    }

                    // 刷新获取推荐：不启用加载动画，失败只提示
                    is HomeIntent.GetRecPageByRefresh -> {
                        intent.mViewState
                            .doOnError { _, _ -> toast(getString(mangaR.string.mangax_loading_error)) }
                            .doOnSuccess { }
                    }

                    else -> {}
                }
            }
        }

        // 首屏：已有数据就直接显示，否则拉一次并转圈。
        // 放在观察者注册之后，避免依赖 SharedFlow 的 replay 兜住先发后收。
        if (mVm.mBanners.value.isEmpty() || mVm.mRecommend.value.isEmpty()) {
            mState = mState.copy(homeRefreshing = true)
            mVm.input(HomeIntent.GetHomePage())
        } else {
            mState = mState.copy(contentVisible = true)
        }
    }

    override fun onPause() {
        super.onPause()
        mVm.saveScrollY(mScrollState.value)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mSearchRefreshJob?.cancel()
        mSearchRefreshJob = null
        mSearchVp = null
    }

    /** 打开抽屉 */
    private fun openDrawer() {
        mBaseEvent.interval {
            mMangaXVm.sendEvent(MangaXEvent.OPEN_DRAWER)
        }
    }

    /** 展开搜索层：首次打开时才创建 ViewPager2 与两个子页面 */
    private fun showSearch() {
        mState = mState.copy(searchCreated = true, searchVisible = true)
    }

    private fun hideSearch() {
        mState = mState.copy(searchVisible = false)
    }

    /**
     * 把当前关键词发给当前页的搜索子页面。
     *
     * 子页面通过 [androidx.fragment.app.FragmentManager.setFragmentResult] 收到关键词后
     * 自己发请求，关键词为空则回到引导文案。
     */
    private fun submitSearch(code: Int = mState.searchTab, fromRefresh: Boolean = false) {
        if (fromRefresh) {
            mState = mState.copy(searchRefreshing = true)
            mSearchRefreshJob?.cancel()
            mSearchRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(3000)
                mState = mState.copy(searchRefreshing = false)
            }
        }
        val keyword = mState.searchQuery
        if (keyword.isEmpty()) {
            childFragmentManager.setFragmentResult("HOME_SEARCH_RESULT_$code", bundleOf(MangaXStrings.VALUE to ""))
            return
        }
        childFragmentManager.setFragmentResult(
            "HOME_SEARCH_RESULT_$code",
            bundleOf(MangaXStrings.VALUE to true, "args" to keyword),
        )
    }

    /** 下拉刷新首页；连点由 [mBaseEvent] 的间隔挡住 */
    private fun refreshHome() {
        mBaseEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
            override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                mState = mState.copy(homeRefreshing = true)
                mVm.input(HomeIntent.GetHomePage())
            }

            override fun onIntervalFailure(gapTime: Long) {
                // 被间隔挡住：把指示器收回去，否则会一直转
                mState = mState.copy(homeRefreshing = false)
            }
        })
    }

    /**
     * 导航至BookComicInfo
     *
     * 2023-06-16 22:18:11 周五 下午
     */
    private fun openComicInfo(name: String, pathword: String) {
        if (name.isEmpty() || pathword.isEmpty()) return
        requireActivity().findNavController(mangaR.id.app_main_activity_fcv).navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
            navOptions = buildDefaultNavOption(),
        )
    }

    /**
     * 导航至Topic
     *
     * 2023-06-16 22:18:11 周五 下午
     */
    private fun openTopic(topic: Topices) {
        requireActivity().findNavController(mangaR.id.app_main_activity_fcv).navigate(
            resId = mangaR.id.appTopicFragment,
            args = bundleOf(MangaXStrings.VALUE to toJson(topic)),
            navOptions = buildDefaultNavOption(),
        )
    }
}
