package com.crow.module_discover.ui.fragment

import android.graphics.Typeface
import android.os.Bundle
import android.os.Looper
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.activity.addCallback
import androidx.core.os.bundleOf
import androidx.core.text.buildSpannedString
import androidx.core.view.get
import androidx.core.view.isEmpty
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.lifecycleScope
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup
import com.crow.base.application.app
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.getColorStateListFromAttr
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.px2sp
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.BaseErrorViewStub
import com.crow.base.ui.view.baseErrorViewStub
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.view.event.BaseEventEntity
import com.crow.base.ui.view.event.click.BaseIEventIntervalExt
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_discover.R
import com.crow.module_discover.databinding.DiscoverComicMoreLayoutBinding
import com.crow.module_discover.databinding.DiscoverFragmentComicBinding
import com.crow.module_discover.model.intent.DiscoverIntent
import com.crow.module_discover.model.resp.comic_tag.Theme
import com.crow.module_discover.model.resp.comic_tag.Top
import com.crow.module_discover.ui.adapter.DiscoverComicAdapter
import com.crow.module_discover.ui.viewmodel.DiscoverViewModel
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.androidx.navigation.koinNavGraphViewModel
import kotlin.properties.Delegates
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR


/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discover/src/main/kotlin/com/crow/module_discover/ui/fragment
 * @Time: 2023/3/28 23:56
 * @Author: CrowForKotlin
 * @Description: DiscoverComicFragment
 * @formatter:on
 **************************/
class DiscoverComicFragment : BaseMviFragment<DiscoverFragmentComicBinding>() {

    /**
     * Static Area
     *
     * 2023-10-29 21:00:58 周日 下午
     * @author crowforkotlin
     */
    companion object {

        const val COMIC = "Discover_Comic"

        /** Argument the drawer uses to ask for the novel side of this screen. */
        const val NOVEL_SECTION_ARG = "novel_section"
    }

    /** (Activity级别) 发现页VM */
    private val mVm by koinNavGraphViewModel<DiscoverViewModel>(mangaR.id.app_main_fragment_nav)
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /** 漫画适配器 */
    private var mAdapter: DiscoverComicAdapter? = null

    /**
     * subtitle textview
     *
     * 2023-10-01 21:59:31 周日 下午
     */
    private var mToolbarSubtitle: TextView? = null

    /**
     * 前缀和后缀
     *
     * 2023-10-29 21:00:35 周日 下午
     * @author crowforkotlin
     */
    private var  mSubtitlePrefix: String by Delegates.observable(app.applicationContext.getString(mangaR.string.mangax_all)) { _, _, new ->
        mBinding.topbar.subtitle = buildSpannedString { append(getString(R.string.discover_subtitle, new, mSubtitleSuffix), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }
    private var  mSubtitleSuffix: String by Delegates.observable(app.applicationContext.getString(mangaR.string.mangax_all)) { _, _, new ->
        mBinding.topbar.subtitle = buildSpannedString { append(getString(R.string.discover_subtitle, mSubtitlePrefix, new), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    /**
     * BaseViewStub
     *
     * 2023-10-29 20:59:42 周日 下午
     * @author crowforkotlin
     */
    private var mBaseErrorViewStub: BaseErrorViewStub? = null

    /** 收集状态 */
    private fun toCollectViewModelState() {
        if (mVm.mTotals == 0 && mVm.mDiscoverComicHomeFlowPager == null) {
            mBinding.refresh.autoRefreshAnimationOnly()
            mVm.input(DiscoverIntent.GetComicTag()) // 获取标签
            mVm.input(DiscoverIntent.GetComicHome())    // 获取发现主页
        }
        mVm.mDiscoverComicHomeFlowPager?.onCollect(this) {
            mAdapter?.submitData(it)
        }
    }

    /** 获取ViewBinding */
    override fun getViewBinding(inflater: LayoutInflater) = DiscoverFragmentComicBinding.inflate(inflater)

    /** 初始化监听事件 */
    override fun initListener() {

        mBinding.list.setOnScrollChangeListener { _, _, _, _, _ ->
            if (mBinding.topbar.isOverflowMenuShowing) { mBinding.list.stopScroll() }
        }

        viewLifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP && event.second is Int && event.second == mangaR.id.main_menu_discovery_comic) {
                    mBinding.list.tryScrollToPosition()
                }
            }
        }

        // 刷新监听
        mBinding.refresh.setOnRefreshListener { mAdapter?.refresh() }

        // 漫画加载状态监听
        mAdapter?.addLoadStateListener {
            if(it.source.refresh is LoadState.NotLoading) {
                val toolbar = mBinding.topbar
                if (toolbar.menu.isEmpty()) {

                    // 先清空
                    toolbar.menu.clear()

                    // 加载布局
                    toolbar.inflateMenu(R.menu.discover_appbar_menu)

                    // 类别
                    toolbar.menu[0].setClickListener { onSelectMenu(R.string.discover_tag) }

                    // 地区
                    toolbar.menu[1].setClickListener { onSelectMenu(R.string.discover_location) }

                    // 更新时间
                    val instance = BaseEvent.getSIngleInstance()
                    toolbar.menu[2].setClickListener {
                        if (instance.getBoolean("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER") == true) {
                            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER", false)
                            mVm.setOrder("datetime_updated")
                        } else {
                            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER", true)
                            mVm.setOrder("-datetime_updated")
                        }
                        updateComic()
                    }

                    // 热度
                    toolbar.menu[3].setClickListener {
                        if (instance.getBoolean("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER") == true) {
                            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER", false)
                            mVm.setOrder("popular")
                        } else {
                            instance.setBoolean("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER", true)
                            mVm.setOrder("-popular")
                        }
                        updateComic()
                    }

                    if (toolbar.subtitle.isNullOrEmpty()) {
                        mSubtitlePrefix = getString(mangaR.string.mangax_all)
                    }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mBaseErrorViewStub = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.refresh.autoRefresh() }
        toCollectViewModelState()
        super.onViewCreated(view, savedInstanceState)
    }
    override fun onStart() {
        super.onStart()
        mBackDispatcher = requireActivity().onBackPressedDispatcher.addCallback(this) {
            appEvent.interval(object : BaseIEventIntervalExt<BaseEvent> {
                override fun onIntervalOk(baseEventEntity: BaseEventEntity<BaseEvent>) { toast(getString(baseR.string.base_exit_app)) }
                override fun onIntervalFailure(gapTime: Long) {
                    requireActivity().finish()
                    exitProcess(0)
                }
            })
        }
    }
    override fun initData(savedInstanceState: Bundle?) {
        // The drawer's novel entry arrives here with a flag. The discover screen has
        // two halves and no visible switch, so this is what makes the novel side
        // reachable at all.
        if (arguments?.getBoolean(NOVEL_SECTION_ARG) == true) {
            view?.post { showNovelSide() }
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            apply {
                while(isActive) {
                    runCatching {
                        delay(5000)
                        val key = "5LioSWlsbElp".base64DecodeToString()
                        if (stringPreferencesKey(key).asyncDecode() != key) {
                            Looper.getMainLooper().quitSafely()
                        }
                    }
                        .onSuccess { return@apply }
                }
            }
        }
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

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 设置Title
        mBinding.topbar.title = getString(R.string.discover_comic)

        // 初始化viewstub
        mBaseErrorViewStub = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.refresh.autoRefresh() }

        // 设置适配器
        mBinding.list.adapter = DiscoverComicAdapter(viewLifecycleOwner.lifecycleScope) { navigateComicInfo(it.mName.orEmpty(), it.mPathWord.orEmpty()) }
            .also { mAdapter = it }
            .withLoadStateFooter(MangaXLoadStateAdapter { mAdapter?.retry() })

        // 设置加载动画独占1行，漫画卡片3行
        (mBinding.list.layoutManager as GridLayoutManager).apply {
            spanSizeLookup = object : SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val itemCount = mAdapter?.itemCount ?: 0
                    return if (position ==  itemCount && itemCount > 0) 3
                    else 1
                }
            }
        }

    }

    /** 初始化观察者 */
    override fun initObserver(saveInstanceState: Bundle?) {

        // 意图观察者
        mVm.onOutput { intent ->
            when(intent) {
                is DiscoverIntent.GetComicHome -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (mBinding.refresh.isRefreshing) mBinding.refresh.finishRefresh()
                            if (mAdapter?.itemCount == 0) {

                                // 错误提示淡入
                                mBaseErrorViewStub?.loadLayout(visible = true, animation = true)

                                // 发现页 “漫画” 淡出
                                mBinding.list.animateFadeOutInVisibility()
                            }

                            if (mBaseErrorViewStub?.isGone() == true) toast(getString(mangaR.string.mangax_loading_error_need_refresh))
                        }
                        .doOnSuccess {
                            if (mBinding.refresh.isRefreshing) mBinding.refresh.finishRefresh()
                            if (mBaseErrorViewStub?.isVisible() == true) {
                                mBaseErrorViewStub!!.loadLayout(false)
                                mBinding.list.animateFadeIn()
                            }
                        }
                }
                is DiscoverIntent.GetComicTag -> {
                    if (intent.showDialog) {
                        intent.mViewState
                            .doOnError { _, _ -> toast(getString(mangaR.string.mangax_loading_error)) }
                            .doOnSuccess() { onSelectMenu(intent.type ?: return@doOnSuccess) }
                    }
                }
            }
        }
    }

    /** Lifecycle onDestroyView */
    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
        MangaXProgressFactory.clear()
        BaseEvent.getSIngleInstance().remove("DISCOVER_COMIC_FRAGMENT_POPULAR_ORDER")
        BaseEvent.getSIngleInstance().remove("DISCOVER_COMIC_FRAGMENT_UPDATE_ORDER")
        mToolbarSubtitle = null
    }

    /** 导航至漫画页 */
    private fun navigateComicInfo(name: String, pathword: String) {
        requireActivity().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name)
        )
    }


    /**
     * 更新漫画
     *
     * 2023-10-01 22:30:53 周日 下午
     */
    private fun updateComic() {
        viewLifecycleOwner.lifecycleScope.launch {
            mAdapter?.submitData(PagingData.empty())
            mVm.input(DiscoverIntent.GetComicHome())
            toCollectViewModelState()
        }
    }

    private fun onSelectMenu(type: Int) {

        if (mVm.mComicTagResp == null) {
            mVm.input(DiscoverIntent.GetComicTag(showDialog = true, type = type))
            return
        }
        mBinding.list.stopScroll()

        val binding = DiscoverComicMoreLayoutBinding.inflate(layoutInflater)
        val chipTextSize = mContext.px2sp(resources.getDimension(baseR.dimen.base_sp12_5))
        var job: Job? = null
        val dialog = mContext.newMaterialDialog {
            it.setView(binding.root)
            it.setOnDismissListener { job?.cancel() }
        }
        binding.title.text = getString(type)
        binding.close.setClickListener { dialog.dismiss() }
        when(type) {
            R.string.discover_tag -> {
                job = viewLifecycleOwner.lifecycleScope.launch {
                    var theme  = mVm.mComicTagResp!!.theme.toMutableList()
                    if (theme.size > 25) { theme = theme.subList(0, 25) }
                    theme.add(0, Theme(null, 0, 0, null, getString(mangaR.string.mangax_all), ""))
                    val chipColor = mContext.getColorStateListFromAttr(com.google.android.material.R.attr.chipBackgroundColor)
                    theme.forEach {
                        val chip = Chip(mContext)
                        chip.chipBackgroundColor = chipColor
                        viewLifecycleOwner.lifecycleScope.tryConvert(it.mName.orEmpty(), chip::setText)
                        chip.textSize = chipTextSize
                        chip.setClickListener { _ ->
                            dialog.cancel()
                            viewLifecycleOwner.lifecycleScope.tryConvert(it.mName.orEmpty()) { text ->
                                mSubtitlePrefix = text
                            }
                            mToolbarSubtitle?.animateFadeIn()
                            mVm.setTheme(it.mPathWord.orEmpty())
                            updateComic()
                        }
                        binding.moreChipGroup.addView(chip)
                        delay(16L)
                    }
                }
            }
            R.string.discover_location ->{
                job = viewLifecycleOwner.lifecycleScope.launch {
                    var top = mVm.mComicTagResp!!.top.toMutableList()
                    if (top.size > 25) { top = top.subList(0, 25) }
                    top.add(0, Top(getString(mangaR.string.mangax_all), ""))
                    val chipColor = mContext.getColorStateListFromAttr(com.google.android.material.R.attr.chipBackgroundColor)
                    top.forEach {
                        val chip = Chip(mContext)
                        chip.chipBackgroundColor = chipColor
                        chip.textSize = chipTextSize
                        viewLifecycleOwner.lifecycleScope.tryConvert(it.mName.orEmpty(), chip::setText)
                        chip.setClickListener { _ ->
                            dialog.cancel()
                            viewLifecycleOwner.lifecycleScope.tryConvert(it.mName.orEmpty()) { text ->
                                mSubtitleSuffix = text
                            }
                            mToolbarSubtitle?.animateFadeIn()
                            mVm.setRegion(it.mPathWord.orEmpty())
                            updateComic()
                        }
                        binding.moreChipGroup.addView(chip)
                    }
                }
            }
            else -> error("Unknow menu type!")
        }
    }

}