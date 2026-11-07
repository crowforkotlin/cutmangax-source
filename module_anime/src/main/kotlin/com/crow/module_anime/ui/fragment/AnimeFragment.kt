@file:SuppressLint("RestrictedApi")

package com.crow.module_anime.ui.fragment

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Base64
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.text.buildSpannedString
import androidx.core.view.get
import androidx.core.view.isEmpty
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.paging.PagingData
import androidx.recyclerview.widget.GridLayoutManager
import com.crow.base.application.app
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_100L
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.error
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
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.MangaXStrings.URL.HotManga
import com.crow.mangax.tools.extensions.appEvent
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_anime.R
import com.crow.module_anime.databinding.AnimeDiscoverMoreLayoutBinding
import com.crow.module_anime.databinding.AnimeFragmentBinding
import com.crow.module_anime.databinding.AnimeFragmentSearchViewBinding
import com.crow.module_anime.databinding.AnimeLayoutSiteBinding
import com.crow.module_anime.databinding.AnimeTipsTokenLayoutBinding
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.ui.adapter.AnimeAdapterDiscoverPageAdapter
import com.crow.module_anime.ui.adapter.AnimeAdapterSearchPageAdapter
import com.crow.module_anime.tools.AnimeDiag
import com.crow.module_anime.ui.adapter.AnimeSiteRvAdapter
import com.crow.module_anime.ui.viewmodel.AnimeViewModel
import com.google.android.material.chip.Chip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.navigation.koinNavGraphViewModel
import java.util.Calendar
import kotlin.properties.Delegates
import kotlin.system.exitProcess
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

class AnimeFragment : BaseMviFragment<AnimeFragmentBinding>() {

    private companion object {
        /**
         * 番剧初始化自动重试上限。
         *
         * 每轮重试会换一个番剧域名，列表里共 7 个后端，所以上限取 6：
         * 加上首次尝试刚好把 7 个域名都走一遍。没有上限时一次网络抖动会让弹窗
         * 无限转圈，用户只能等或强杀进程。
         */
        const val MAX_TOKEN_RETRY = 6
    }

    /**
     * Anime ViewModel
     *
     * 2023-10-10 01:01:05 周二 上午
     */
    private val mVm by koinNavGraphViewModel<AnimeViewModel>(mangaR.id.app_main_fragment_nav)
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /**
     * Discover Page Rv Adapter
     *
     * 2023-10-10 01:00:55 周二 上午
     */
    private var mAdapter: AnimeAdapterDiscoverPageAdapter? = null

    /**
     * Search Page Rv Adapter
     *
     * 2023-12-06 21:15:18 周三 下午
     * @author crowforkotlin
     */
    private var mSearchAdapter: AnimeAdapterSearchPageAdapter? = null

    /**
     * 子标题
     *
     * 2023-10-10 02:20:34 周二 上午
     */
    private var mSubtitle: String by Delegates.observable(app.applicationContext.getString(mangaR.string.mangax_all)) { _, _, new ->
        mBinding.topbar.subtitle = buildSpannedString { append(new, StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    /**
     * 提示窗口VB
     *
     * 2023-10-15 02:22:36 周日 上午
     */
    private var mTipDialog: AlertDialog? = null

    /**
     * 是否取消token提示窗口
     *
     * 2023-10-15 02:48:32 周日 上午
     */
    private var mIsCancelTokenDialog: Boolean = false

    /**
     * 本轮番剧初始化已经自动重试的次数。
     *
     * 每轮都是一次注册或登录往返，没有上限时一次网络抖动会让弹窗无限转圈。
     */
    private var mRetryCount: Int = 0

    /**
     * BaseViewStub
     *
     * 2023-10-29 20:59:42 周日 下午
     * @author crowforkotlin
     */
    private var mErrorViewStub: BaseErrorViewStub? = null

    /**
     * 站点VB
     *
     * 2023-11-11 13:20:16 周六 下午
     * @author crowforkotlin
     */
    private var mSiteBinding: AnimeLayoutSiteBinding? = null

    /**
     * 站点窗口
     *
     * 2023-11-11 13:20:23 周六 下午
     * @author crowforkotlin
     */
    private var mSiteDialog: AlertDialog? =null

    /**
     * 番剧站点列表加载任务
     *
     * 2023-12-03 18:28:15 周日 下午
     * @author crowforkotlin
     */
    private var mAnimeSiteJob: Job? = null

    private var mSearchBinding: AnimeFragmentSearchViewBinding? = null

    /**
     * 获取VB
     *
     * 2023-10-10 01:01:31 周二 上午
     */
    override fun getViewBinding(inflater: LayoutInflater) = AnimeFragmentBinding.inflate(layoutInflater)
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

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        mAdapter = AnimeAdapterDiscoverPageAdapter(viewLifecycleOwner.lifecycleScope) { anime -> navigateImageInfo(anime.mPathWord, anime.mName) }
        mSearchAdapter = AnimeAdapterSearchPageAdapter { anime -> navigateImageInfo(anime.mPathWord, anime.mName) }
        mErrorViewStub = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.refresh.autoRefresh() }
        toCollectAnimeState()
        if (arguments?.getBoolean("initSearchView", false) == true) {
            loadSearchView(true)
            mVm.mSearchPageFlow?.onCollect(this@AnimeFragment) {
                if (mSearchBinding?.tipSearch?.isVisible == true) mSearchBinding?.tipSearch?.animateFadeOutGone()
                mSearchAdapter?.submitData(it)
            }
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * Lifecycle onDestroyView
     *
     * 2023-12-09 17:41:07 周六 下午
     * @author crowforkotlin
     */
    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
        mSearchAdapter = null
        mSearchBinding = null
        mErrorViewStub = null
        mSiteBinding = null
        mSiteBinding = null
        mSiteDialog = null
        mTipDialog = null
    }

    /**
     * 初始化视图
     *
     * 2023-10-10 01:01:42 周二 上午
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 初始化RV适配器
        mBinding.list.adapter = mAdapter

        // 设置加载动画独占1行，漫画卡片3行
        (mBinding.list.layoutManager as GridLayoutManager).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return if (position == mAdapter?.itemCount  && (mAdapter?.itemCount ?: 0) > 0) 3
                    else 1
                }
            }
        }

        // 设置适配器
        mBinding.list.adapter = mAdapter?.withLoadStateFooter(MangaXLoadStateAdapter { mAdapter?.retry() })
    }

    /**
     * 初始化监听器
     *
     * 2023-10-10 01:01:55 周二 上午
     */
    override fun initListener() {

        mBinding.searchView.editText.setOnEditorActionListener { textview, _, event->
            if (event?.action == MotionEvent.ACTION_DOWN) if (!mBinding.refresh.isRefreshing) toCollectSearchState(textview.text.toString())
            false
        }

        mBinding.list.setOnScrollChangeListener { _, _, _, _, _ ->
            if (mBinding.topbar.isOverflowMenuShowing) { mBinding.list.stopScroll() }
        }

        // 刷新监听
        mBinding.refresh.setOnRefreshListener {
            mAdapter?.refresh()
        }

        // Appbar
        mBinding.topbar.apply {

            if (menu.isEmpty()) {

                // 先清空
                menu.clear()

                // 加载布局
                inflateMenu(R.menu.anime_menu)

                // 年份
                menu[0].setClickListener { onSelectMenu(R.string.anime_year) }

                // 搜索
                menu[1].setClickListener {
                    loadSearchView()
                    if (!mBinding.searchView.isShowing) {
                        mBinding.searchView.show()
                    }
                }

                BaseEvent.getSIngleInstance().apply {

                    // 更新时间
                    menu[2].setClickListener {
                        if (getBoolean("ANIME_FRAGMENT_UPDATE_ORDER") == true) {
                            setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", false)
                            mVm.setOrder("-datetime_updated")
                        } else {
                            setBoolean("ANIME_FRAGMENT_UPDATE_ORDER", true)
                            mVm.setOrder("datetime_updated")
                        }
                        updateAnime()
                    }

                    // 热度
                    menu[3].setClickListener {
                        if (getBoolean("ANIME_FRAGMENT_POPULAR_ORDER") == true) {
                            setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", false)
                            mVm.setOrder("-popular")
                        } else {
                            setBoolean("ANIME_FRAGMENT_POPULAR_ORDER", true)
                            mVm.setOrder("popular")
                        }
                        updateAnime()
                    }

                    // 设置站点
                    menu[4].setClickListener { onSiteClick() }
                }

                // 设置副标题
                if (subtitle.isNullOrEmpty()) { mSubtitle = getString(mangaR.string.mangax_all) }
            }
        }
    }

    /**
     * 初始化观察者
     *
     * 2023-10-14 23:49:23 周六 下
     */
    override fun initObserver(saveInstanceState: Bundle?) {

        viewLifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                if (event.first == MangaXEvent.BOTTOM_ITEM_DOUBLE_TAP && event.second is Int && event.second == mangaR.id.main_menu_anime) {
                    fragmentScope {
                        mBinding.list.tryScrollToPosition()
                    }
                }
            }
        }

        // 这里不再发 DiscoverPageIntent：onViewCreated 里的 toCollectAnimeState()
        // 已经在同一帧更早执行，并且会判断是否需要请求。原先两处都发，首次进入
        // 番剧 Tab 会拉两次第 0 页（两个 Pager 都 cachedIn，互不复用），
        // 每次切走再切回也重拉一次。请求入口只保留 toCollectAnimeState() 一处。
        mVm.onOutput { intent ->
            when(intent) {
                is AnimeIntent.DiscoverPageIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            mBinding.refresh.finishRefresh()
                            if(!mVm.mIsLogin) {
                                mVm.mAccount?.apply { mVm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                            }
                            if (mAdapter?.itemCount == 0) {

                                // 错误提示淡入
                                mErrorViewStub?.loadLayout(visible = true, animation = true)

                                // 发现页 “漫画” 淡出
                                mBinding.list.animateFadeOutInVisibility()
                            }

                            if (mErrorViewStub?.isGone() == true) toast(getString(mangaR.string.mangax_loading_error_need_refresh))
                        }
                        .doOnSuccess {
                            mBinding.refresh.finishRefresh()
                            if(!mVm.mIsLogin) {
                                mVm.mAccount?.apply { mVm.input(AnimeIntent.LoginIntent(mUsername, mPassword)) }
                            }
                            if (mErrorViewStub?.isVisible() == true) {
                                mErrorViewStub?.loadLayout(visible = false, animation = false)
                                mBinding.list.animateFadeIn()
                            }
                        }
                }
                is AnimeIntent.RegIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                            onRetryError()
                        }
                        .doOnSuccess {
                            if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                            // 注册成功才有 user，接着换登录；失败或响应解析不出来都走重试。
                            // 原先只有 failureResp 非空才重试，解析失败会静默卡在弹窗上。
                            if (intent.user != null) {
                                mVm.input(AnimeIntent.LoginIntent(intent.reg.mUsername, intent.reg.mPassword))
                            } else {
                                onRetryError()
                            }
                        }
                }
                is AnimeIntent.LoginIntent -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                            onRetryError()
                        }
                        .doOnSuccess {
                            if (mTipDialog?.isShowing == false) mIsCancelTokenDialog = false
                            if (MangaXPreferencesConfig.mHotToken.isNotEmpty()) {
                                AnimeDiag.log("init OK token len=${MangaXPreferencesConfig.mHotToken.length}")
                                mVm.finishHotInit()
                                mTipDialog?.let{  dialog ->
                                    dialog.cancel()
                                    toast(getString(R.string.anime_token_ok))
                                }
                                mTipDialog = null
                            } else {
                                // 登录拿到了 HTTP 200 但内容是业务错误（或 token 为空）：
                                // 原先这里什么都不做，弹窗会永远停在那，看起来就是"初始化卡住"。
                                onRetryError()
                            }
                        }
                }
                is AnimeIntent.AnimeSiteIntent -> {
                    intent.mViewState
                        .doOnLoading {
                            mSiteBinding?.let { binding ->
                                if (binding.loading?.isGone == true) {
                                    binding.loading.animateFadeIn()
                                }
                            }
                        }
                        .doOnError { _, _ ->
                           mSiteBinding?.let { binding ->
                               if (binding.loading?.isVisible == true) {
                                   binding.loading.animateFadeOutGone()
                                   binding.list.animateFadeOut()
                                   binding.reload.animateFadeIn()
                               }
                           }
                        }
                        .doOnSuccess {
                            mSiteDialog?.let {  dialog ->
                                mSiteBinding?.let { binding ->
                                    val sites = (intent.siteResp?.mApi?.flatMap { it.map {  site -> site } } ?: return@doOnSuccess).toMutableList()
                                    if (binding.list.isInvisible) {
                                        binding.list.animateFadeIn()
                                    }
                                    binding.list.adapter = AnimeSiteRvAdapter { _, site ->
                                        MangaXStrings.URL.setHotMangaUrl(site)
                                        dialog.cancel()
                                    }
                                        .also { adapter ->
                                            mAnimeSiteJob = lifecycleScope.launch {
                                                binding.loading?.isGone = true
                                                adapter.doNotify(sites, BASE_ANIM_100L shl 1)
                                            }
                                        }
                                }
                            }
                        }
                }
                is AnimeIntent.AnimeSearchIntent -> {
                    mSearchBinding?.apply {
                        intent.mViewState
                            .doOnLoading { root.autoRefresh() }
                            .doOnError { _, _ ->
                                lifecycleScope.launch {
                                    delay(BASE_ANIM_300L shl 1)
                                    root.finishRefresh()
                                }
                            }
                            .doOnSuccess {
                                lifecycleScope.launch {
                                    delay(BASE_ANIM_300L shl 1)
                                    root.finishRefresh()
                                }
                                if (mSearchAdapter?.itemCount == 0) tipSearch.animateFadeIn() else if (tipSearch.isVisible) tipSearch.animateFadeOutGone()
                                if (tipSearch.isVisible) tipSearch.animateFadeOutGone()
                                if (listSearch.isInvisible) listSearch.animateFadeIn()
                            }
                    }
                }
            }
        }
    }

    /**
     * 点击站点
     *
     * 2023-11-11 13:06:59 周六 下午
     * @author crowforkotlin
     */
    private fun onSiteClick() {
        lifecycleScope.launch {
            mSiteBinding = AnimeLayoutSiteBinding.inflate(layoutInflater)
            mSiteBinding?.apply {
                val siteList: List<String> = mVm.getSiteList()
                val currentSite: String = Base64.encodeToString(HotManga.substring(8, HotManga.length).toByteArray(), Base64.NO_WRAP)
                siteList.onEachIndexed { index, site ->
                    if (currentSite.contentEquals(site)) {
                        when(index) {
                            0 -> siteMain.isChecked = true
                            1 -> siteOne.isChecked = true
                            2 -> siteTwo.isChecked = true
                            3 -> siteThree.isChecked = true
                            4 -> siteFour.isChecked = true
                            5 -> siteFive.isChecked = true
                            6 -> siteSix.isChecked = true
                        }
                    }
                }

                mVm.input(AnimeIntent.AnimeSiteIntent())

                close.setClickListener { mSiteDialog?.cancel() }
                reload.setClickListener {
                    reload.animateFadeOut()
                    mVm.input(AnimeIntent.AnimeSiteIntent())
                }
                mSiteDialog = mContext.newMaterialDialog {
                    it.setView(root)
                    it.setOnCancelListener {
                        mAnimeSiteJob?.cancel()
                        mAnimeSiteJob = null
                        mSiteDialog = null
                        mSiteBinding = null
                    }
                }

                staticGroup.setOnCheckedChangeListener { _, checkedId ->
                        when(checkedId) {
                            R.id.site_main -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(0) ?: return@setOnCheckedChangeListener) }
                            R.id.site_one -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(1) ?: return@setOnCheckedChangeListener) }
                            R.id.site_two -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(2) ?: return@setOnCheckedChangeListener) }
                            R.id.site_three -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(3) ?: return@setOnCheckedChangeListener) }
                            R.id.site_four -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(4) ?: return@setOnCheckedChangeListener) }
                            R.id.site_five -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(5) ?: return@setOnCheckedChangeListener) }
                            R.id.site_six -> { MangaXStrings.URL.setHotMangaUrl(mVm.getSite(6) ?: return@setOnCheckedChangeListener) }
                        }
                        MangaXPreferencesConfig.saveHotMangaSite(HotManga)
                        mSiteDialog?.cancel()
                    }
            }
        }
    }

    /**
     * 请求失败重试
     *
     * 2023-10-15 02:55:35 周日 上午
     */
    private fun onRetryError() {
        // 弹窗已经不在了（用户关掉或 view 重建）：结束本轮，别让进行中标记一直挂着。
        if (mTipDialog?.isShowing != true) {
            mVm.finishHotInit()
            return
        }

        if (mRetryCount >= MAX_TOKEN_RETRY) {
            AnimeDiag.log("init FAILED after $mRetryCount retries, host=${mVm.currentHotHost}")
            mVm.finishHotInit()
            toast(getString(R.string.anime_token_retry_tips))
            return
        }

        launchDelay(BaseEvent.BASE_FLAG_TIME_1000) {
            if (mTipDialog?.isShowing != true) {
                mVm.finishHotInit()
                return@launchDelay
            }
            mRetryCount++

            // 只有还没注册成功时才换域名。账号是注册在那个后端上的，
            // 登录换域名必然「账户不存在」；这一步只能对"注册都没成功"有意义。
            val username = mVm.mRegisteredUsername
            val password = mVm.mRegisteredPassword
            if (username == null || password == null) {
                mVm.rotateHotHost()
            }

            // 注册成功过就复用凭据直接登录。原先无条件调 genReg()，
            // 生成的是全新用户名，等于重新注册一个账号，每次失败白多一次往返。
            if (username != null && password != null) {
                mVm.input(AnimeIntent.LoginIntent(username, password))
            } else {
                mVm.input(AnimeIntent.RegIntent(mVm.genReg()))
            }
            toast(getString(R.string.anime_token_retrying))
        }
    }

    /**
     * Flow 收集状态
     *
     * 2023-10-10 01:32:20 周二 上午
     */
    private fun toCollectAnimeState() {
        if (mVm.mAnimePagerFlow == null || mVm.mAnimeTotalCount == 0) {
            mVm.input(AnimeIntent.DiscoverPageIntent())
            mBinding.refresh.autoRefreshAnimationOnly()
        }
        mVm .mAnimePagerFlow?.onCollect(this) { mAdapter?.submitData(it) }
    }

    /**
     * 更新漫画
     *
     * 2023-10-10 01:32:34 周二 上午
     */
    private fun updateAnime() {
        viewLifecycleOwner.lifecycleScope.launch {
            mAdapter?.submitData(PagingData.empty())
            mVm.input(AnimeIntent.DiscoverPageIntent())
            toCollectAnimeState()
        }
    }

    /**
     * 选择菜单
     *
     * 2023-10-11 23:10:54 周三 下午
     */
    private fun onSelectMenu(type: Int) {

        mBinding.list.stopScroll()

        AnimeDiscoverMoreLayoutBinding.inflate(layoutInflater).apply {

            var job: Job? = null
            val chipTextSize = mContext.px2sp(resources.getDimension(baseR.dimen.base_sp12_5))
            val dialog = mContext.newMaterialDialog {
                it.setTitle(getString(type))
                it.setView(root)
                it.setOnDismissListener { job?.cancel() }
            }
            when(type) {
                R.string.anime_year -> {
                    job = viewLifecycleOwner.lifecycleScope.launch {
                        val year = Calendar.getInstance().get(Calendar.YEAR)
                        val chipColor = mContext.getColorStateListFromAttr(com.google.android.material.R.attr.chipBackgroundColor)
                        repeat(22) {
                            val newYear = when (it) {
                                0 -> getString(mangaR.string.mangax_all)
                                1 -> year
                                else -> year - (it - 1)
                            }
                            val chip = Chip(mContext)
                            chip.chipBackgroundColor  = chipColor
                            chip.text = newYear.toString()
                            chip.textSize = chipTextSize
                            chip.setClickListener { _ ->
                                dialog.cancel()
                                mSubtitle = newYear.toString()
                                mBinding.topbar[1].animateFadeIn()
                                mVm.setYear(if (newYear.toString() == getString(mangaR.string.mangax_all)) "" else newYear.toString())
                                updateAnime()
                            }
                            moreChipGroup.addView(chip)
                            delay(16L)
                        }
                    }
                }
                R.string.anime_search ->{
                    job = viewLifecycleOwner.lifecycleScope.launch {
                        if (mBinding.searchView.isShowing) {
                            mSearchBinding?.apply {
                                val content = mBinding.searchView.text.toString().ifEmpty {
                                    tipSearch.text = getString(R.string.anime_search_tips)
                                    if (listSearch.isVisible) listSearch.animateFadeOutInVisibility()
                                    tipSearch.animateFadeIn()
                                    return@launch
                                }
                                toCollectSearchState(content)
                            }
                        } else {
                            mBinding.searchView.show()
                        }
                    }
                }
                else -> error("Unknown menu type!")
            }
        }

    }

    /**
     * 导航至动漫信息页面
     *
     * 2023-10-11 23:13:38 周三 下午
     */
    private fun navigateImageInfo(pathword: String, name: String) {
        if(!checkAccountState())  {
            requireActivity().navigate(
                resId = mangaR.id.appAnimeInfoFragment,
                args = bundleOf(MangaXStrings.PATH_WORD to pathword, MangaXStrings.NAME to name),
                navOptions = buildDefaultNavOption()
            )
        }
    }

    /**
     * 检查番剧账户状态
     *
     * 2023-10-14 23:50:46 周六 下午
     */
    private fun checkAccountState(): Boolean {
        val tokenEmpty = MangaXPreferencesConfig.mHotToken.isEmpty()
        if (tokenEmpty) {
            if (mTipDialog == null) {
                val binding= AnimeTipsTokenLayoutBinding.inflate(layoutInflater)
                mTipDialog = mContext.newMaterialDialog { dialog ->
                    dialog.setView(binding.root)
                    dialog.setCancelable(false)
                }
                binding.close.setClickListener {
                    mIsCancelTokenDialog = true
                    // 用户主动关掉：结束本轮初始化，否则标记一直挂着，
                    // 下次点卡片不会再发起初始化。
                    mVm.finishHotInit()
                    mTipDialog?.cancel()
                }
            }
            else {
                // 用户又点进来了：允许重新尝试一轮，否则关过一次就再也不弹初始化。
                mIsCancelTokenDialog = false
                mTipDialog?.show()
            }
            // 同一轮初始化只发起一次：原先每点一次番剧卡片就再注册一遍，
            // 每次都是注册+登录两次往返，连着点几下会让等待时间成倍叠加。
            if (!mIsCancelTokenDialog && !mVm.mHotInitInFlight) {
                mVm.mHotInitInFlight = true
                mRetryCount = 0
                AnimeDiag.log("init start host=${mVm.currentHotHost} tokenEmpty=$tokenEmpty")
                mVm.input(AnimeIntent.RegIntent(mVm.genReg()))
            } else {
                AnimeDiag.log("init skip inFlight=${mVm.mHotInitInFlight} cancel=$mIsCancelTokenDialog")
            }
        }
        return tokenEmpty
    }

    /**
     * 处理搜索页面收集的结果
     *
     * 2023-12-12 00:36:35 周二 上午
     * @author crowforkotlin
     */
    private fun toCollectSearchState(content: String) {
        mVm.input(AnimeIntent.AnimeSearchIntent(content))
        mVm.mSearchPageFlow?.onCollect(this@AnimeFragment) {
            mSearchAdapter?.submitData(it)
        }
    }

    /**
     * 加载搜索视图
     *
     * 2023-12-11 22:11:28 周一 下午
     * @author crowforkotlin
     */
    @SuppressLint("RestrictedApi", "PrivateResource")
    private fun loadSearchView(forceLoad: Boolean = false) {
        if (!forceLoad) {
            if (arguments == null) { arguments = Bundle() }
            val argument = requireArguments()
            if (argument.getBoolean("initSearchView", false)) { return }
            argument.putBoolean("initSearchView", true)
        }
        val binding = AnimeFragmentSearchViewBinding.inflate(layoutInflater).also { mSearchBinding = it }
        binding.listSearch.adapter = mSearchAdapter
        mBinding.searchView.apply {
            binding.root.setOnRefreshListener { toCollectSearchState(editText.text.toString()) }

            toolbar.setNavigationIcon(mangaR.drawable.base_ic_back_24dp)
            toolbar.navigationIcon?.setTint(ContextCompat.getColor(mContext, mangaR.color.mangax_color_asc))
            setStatusBarSpacerEnabled(false)
            addView(binding.root)
        }
    }

}