@file:SuppressWarnings("RestrictedApi")
package com.crow.module_home.ui.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.activity.addCallback
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.get
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.navigation.findNavController
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.withLifecycle
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.BaseErrorViewStub
import com.crow.base.ui.view.baseErrorViewStub
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.MangaXStrings.VALUE
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_home.R
import com.crow.module_home.databinding.HomeFragmentBinding
import com.crow.module_home.databinding.HomeFragmentSearchViewBinding
import com.crow.module_home.model.intent.HomeIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.adapter.HomeVpAdapter
import com.crow.module_home.ui.compose.Banner
import com.crow.module_home.ui.compose.Body
import com.crow.module_home.ui.viewmodel.HomeViewModel
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.navigation.koinNavGraphViewModel
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

class HomeFragment : BaseMviFragment<HomeFragmentBinding>() {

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

    private val mMangaXVm by globalViewModel<MangaXViewModel>()
    private var mIsLaunch = false

    /**
     * 主页 VM
     *
     * 2023-09-17 01:27:48 周日 上午
     */
    private val mVm by koinNavGraphViewModel<HomeViewModel>(mangaR.id.app_main_fragment_nav)

    /**
     * 错误的View
     *
     * 2023-10-29 20:59:42 周日 下午
     * @author crowforkotlin
     */
    private var mBaseErrorViewStub: BaseErrorViewStub? = null

    /**
     * 全局 Event 事件
     *
     * 2023-09-17 01:28:34 周日 上午
     */
    private val mBaseEvent by lazy { BaseEvent.getSIngleInstance() }

    /**
     * 漫画搜索碎片
     *
     * 2023-09-17 01:47:09 周日 上午
     */
    private var mSearchBinding: HomeFragmentSearchViewBinding? = null

    /**
     * 导航至BookComicInfo
     *
     * 2023-06-16 22:18:11 周五 下午
     */
    private fun navigateComicInfo(name: String, pathword: String) {
        name.takeIf { it.isNotEmpty()  } ?: return
        pathword.takeIf { it.isNotEmpty()  } ?: return
        requireActivity().findNavController(mangaR.id.app_main_activity_fcv).navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
            navOptions = buildDefaultNavOption()
        )
    }

    /**
     * 导航至Topic
     *
     * 2023-06-16 22:18:11 周五 下午
     */
    private fun navigateTopic(topic: Topices) {
        requireActivity().findNavController(mangaR.id.app_main_activity_fcv).navigate(
            resId = mangaR.id.appTopicFragment,
            args = bundleOf(VALUE to toJson(topic)),
            navOptions = buildDefaultNavOption()
        )
    }

    /**
     * 初始化SearchView
     *
     * 2023-09-17 19:43:02 周日 下午
     */
    @SuppressLint("PrivateResource")
    private fun loadSearchView(forceLoad: Boolean = false) {
        if (!forceLoad) {
            if (arguments == null) { arguments = Bundle() }
            val argument = requireArguments()
            if (argument.getBoolean("initSearchView", false)) { return }
            argument.putBoolean("initSearchView", true)
        }
        mBinding.searchView.apply {
            var refreshJob: Job? = null
            val binding = HomeFragmentSearchViewBinding.inflate(layoutInflater).also { mSearchBinding = it }
            val searchComicFragment = SearchComicFragment()
            val searchNovelFragment = SearchNovelFragment()
            binding.homeSearchVp.adapter = HomeVpAdapter(mutableListOf(searchComicFragment, searchNovelFragment), childFragmentManager, viewLifecycleOwner.lifecycle)  // 创建适配器
            binding.homeSearchVp.offscreenPageLimit = 2
            binding.refresh.setOnRefreshListener {
                refreshJob?.cancel()
                if (mBinding.searchView.isShowing) {
                    when(binding.homeSearchVp.currentItem) {
                        0 -> { trySendSearchIntent(0) }
                        1 -> { trySendSearchIntent(1) }
                    }
                } else {
                    binding.refresh.finishRefresh()
                }
                refreshJob = viewLifecycleScope {
                    delay(3000)
                    binding.refresh.finishRefresh()
                }
            }
            this.editText.setOnEditorActionListener { _, _, event->
                if (event?.action == MotionEvent.ACTION_DOWN) {
                    when(binding.homeSearchVp.currentItem) {
                        0 -> { trySendSearchIntent(0) }
                        1 -> { trySendSearchIntent(1) }
                    }
                }
                false
            }
            toolbar.setNavigationIcon(mangaR.drawable.base_ic_back_24dp)
            toolbar.navigationIcon?.setTint(ContextCompat.getColor(mContext, mangaR.color.mangax_color_asc))
            setStatusBarSpacerEnabled(false)
            TabLayoutMediator(binding.homeSearchTablayout, binding.homeSearchVp) { tab, pos ->
                when(pos) {
                    0 -> { tab.text = getString(R.string.home_comic) }
                    1 -> { tab.text = getString(R.string.home_novel) }
                }
            }.attach()
            addView(binding.root)
        }
    }

    /**
     * 获取ViewBinding
     *
     * 2023-09-17 19:42:53 周日 下午
     */
    override fun getViewBinding(inflater: LayoutInflater) = HomeFragmentBinding.inflate(inflater)
    override fun onPause() {
        super.onPause()
        mVm.saveScrollY(mBinding.scrollview.scrollY)
    }
    override fun onDestroyView() {
        super.onDestroyView()
        parentFragmentManager.clearFragmentResultListener(HOME)
        mSearchBinding = null
        mBaseErrorViewStub = null
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mBaseErrorViewStub = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.homeRefresh.autoRefresh() }
        if ((mVm.mBanners.value.isEmpty() || mVm.mRecommend.value.isEmpty())) {
            mVm.input(HomeIntent.GetHomePage())
            mBinding.homeRefresh.autoRefreshAnimationOnly()
            mBinding.homeRefresh.tag = System.currentTimeMillis()
        } else {
            mBinding.linear.isVisible = true
        }
        if (arguments?.getBoolean("initSearchView", false) == true) {
            loadSearchView(true)
        }
        super.onViewCreated(view, savedInstanceState)
    }
    override fun onStart() {
        super.onStart()
        mBackDispatcher = requireActivity().onBackPressedDispatcher.addCallback(this) {
            if (mBinding.searchView.isShowing) {
                mBinding.searchView.hide()
                return@addCallback
            }
            appEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) { toast(getString(baseR.string.base_exit_app)) }
                override fun onIntervalFailure(gapTime: Long) {
                    requireActivity().finish()
                    exitProcess(0)
                }
            })
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mIsLaunch = savedInstanceState == null
    }
    /**
     * 初始化视图
     *
     * 2023-09-17 19:43:32 周日 下午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 内存重启后隐藏SearchView
        if (!mIsLaunch) {
            withLifecycle(state = Lifecycle.State.RESUMED) {
                mBinding.searchView.hide()
            }
        }


        mBinding.banner.layoutParams.height = (resources.displayMetrics.widthPixels / 1.875 + 0.5).toInt()
        mBinding.banner.setContent {
            MangaXTheme(MangaXThemeExt.isDarkMode()) {
                Banner(_banners = mVm.mBanners) { banner ->
                    mBaseEvent.interval {
                        navigateComicInfo(banner.mBrief, banner.mComic?.mPathWord ?: return@interval)
                    }
                }
            }
        }
        mBinding.body.setContent {
            MangaXTheme(MangaXThemeExt.isDarkMode()) {
                Body(
                    _recommend = mVm.mRecommend,
                    _topics = mVm.mTopics,
                    onClickRecommendRefresh = { mVm.input(HomeIntent.GetRecPageByRefresh()) },
                    onClickRecomend =  { name: String, pathword: String -> navigateComicInfo(name, pathword) },
                    onClickTopic =  { topic: Topices -> navigateTopic(topic) }
                )
            }
        }
    }


    /**
     * 初始化监听器
     *
     * 2023-09-17 19:43:48 周日 下午
     */
    override fun initListener() {


        mBinding.homeToolbar.apply {

            menu[0].setClickListener { mMangaXVm.sendEvent(MangaXEvent.APP_NOTICE_DIALOG) }

            menu[1].setClickListener {
                loadSearchView()
                if (mBinding.searchView.isShowing) {
                    mSearchBinding?.homeSearchVp?.let {  vp ->
                        when(vp.currentItem) {
                            0 -> { (childFragmentManager.setFragmentResult("INPUT_SEARCH_COMIC", arguments ?: Bundle())) }
                            1 -> { (childFragmentManager.setFragmentResult("INPUT_SEARCH_NOVEL", arguments ?: Bundle())) }
                        }
                    }
                } else {
                    mBinding.searchView.show()
                }
            }

            // MaterialToolBar NavigateIcon 点击事件
            navigateIconClickGap(flagTime = BaseEvent.BASE_FLAG_TIME_300 shl 1) {
                mBinding.scrollview.stopNestedScroll()
                mMangaXVm.sendEvent(MangaXEvent.OPEN_DRAWER)
            }
        }

        mBinding.homeRefresh.setOnRefreshListener {
            mBaseEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) {
                    mBinding.homeRefresh.tag = System.currentTimeMillis()
                    mVm.input(HomeIntent.GetHomePage())
                }
                override fun onIntervalFailure(gapTime: Long) {
                    it.finishRefresh()
                }
            })
        }

        childFragmentManager.setFragmentResultListener("HOME_SEARCH_VALUE", viewLifecycleOwner) { _, bundle -> trySendSearchIntent(bundle.getInt("args")) }
        childFragmentManager.setFragmentResultListener("HOME_SEARCH_REFRESH_COMPLETE", viewLifecycleOwner) { _, bundle -> mSearchBinding?.refresh?.finishRefresh() }
    }

    /**
     * 初始化监听器
     *
     * 2023-09-17 19:43:53 周日 下午
     */
    override fun initObserver(saveInstanceState: Bundle?) {
        viewLifecycleScope {
            mMangaXVm.mAccount.collectLatest { account ->
                loadIcon(account?.mIcon, resources.getDimension(baseR.dimen.base_dp14)) {
                    mBinding.homeToolbar.navigationIcon = it
                }
            }
        }
        mVm.onOutput { intent ->
            when (intent) {
                // （获取主页）（根据 刷新事件 来决定是否启用加载动画） 正常加载数据、反馈View
                is HomeIntent.GetHomePage -> {
                    intent.mViewState
                        .doOnSuccess() {
                            mBinding.homeRefresh.finishRefresh()
                            if (mBinding.linear.isInvisible) mBinding.linear.animateFadeIn()
                            if (mBaseErrorViewStub?.isVisible() == true) mBaseErrorViewStub?.loadLayout(visible = false, animation = true)
                            if (saveInstanceState != null) {
                                viewLifecycleScope {
                                    delay(16)
                                    mBinding.scrollview.scrollY = mVm.getScrollY() ?: return@viewLifecycleScope
                                }
                            }
                        }
                        .doOnError { _, _ ->
                            mBinding.homeRefresh.finishRefresh()
                            if (mVm.mBanners.value.isEmpty()) {
                                if (mBinding.linear.isVisible) mBinding.linear.animateFadeOut().withEndAction { mBinding.linear.isInvisible = true }
                                if (mBaseErrorViewStub?.isGone() == true) mBaseErrorViewStub?.loadLayout(visible = true, animation = true)
                            } else {
                                if (mBinding.linear.isInvisible) mBinding.linear.animateFadeIn()
                                if (mBaseErrorViewStub?.isVisible() == true) mBaseErrorViewStub?.loadLayout(visible = false, animation = true)
                            }
                        }
                }

                // （刷新获取）不启用 加载动画 正常加载数据 -> 反馈View
                is HomeIntent.GetRecPageByRefresh -> {
                    intent.mViewState
                        .doOnError { _, _ -> toast(getString(mangaR.string.mangax_loading_error)) }
                        .doOnSuccess {  }
                }

                else -> {}
            }
        }
    }


    private fun trySendSearchIntent(code: Int) {
        val keyword = mBinding.searchView.text.toString().ifEmpty {
            childFragmentManager.setFragmentResult("HOME_SEARCH_RESULT_$code", bundleOf(VALUE to ""))
            return
        }
        childFragmentManager.setFragmentResult("HOME_SEARCH_RESULT_$code", bundleOf(VALUE to true, "args" to keyword))
    }
}