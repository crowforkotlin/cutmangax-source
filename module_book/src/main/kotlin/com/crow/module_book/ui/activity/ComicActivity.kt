package com.crow.module_book.ui.activity

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.transition.Fade
import android.transition.Slide
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.activity.addCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.core.os.bundleOf
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.forEach
import androidx.core.view.get
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withCreated
import androidx.paging.PagingData
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.ChangeBounds
import com.crow.base.kotlin.BaseNotNullVar
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.BaseWindowSize
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.hasGlobalPoint
import com.crow.base.tools.extensions.immersionFullScreen
import com.crow.base.tools.extensions.immersionFullView
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.tools.extensions.isAllWhiteSpace
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.repeatOnLifecycle
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.view.BaseErrorViewStub
import com.crow.base.ui.view.baseErrorViewStub
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.adapter.MangaXLoadStateAdapter
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.reader.ReaderEvent
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.ui.adapter.comic.ComicCommentRvAdapter
import com.crow.module_book.ui.fragment.comic.ComicBottomSheetFragment
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.fragment.comic.reader.ComicPageHorizontalFragment
import com.crow.module_book.ui.fragment.comic.reader.ComicStandardFragment
import com.crow.module_book.ui.fragment.comic.reader.ComicStriptFragment
import com.crow.module_book.ui.helper.ComicGestureTip
import com.crow.module_book.ui.helper.GestureHelper
import com.crow.module_book.ui.viewmodel.ComicViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.slider.Slider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.min
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR


class ComicActivity : BaseComicActivity(), GestureHelper.GestureListener {

    companion object {
        const val EVENT = "FLAG"
        const val ACTIVITY_OPTION  = "PARENT_OPTION"
        const val VALUE = "VALUE"
        const val FRAGMENT_OPTION = "CHILD_OPTION"
        const val ROTATE = "ROTATE"
        const val INFO = "INFO"
        const val SLIDE = "SLIDE"
        const val CHAPTER_POSITION = "CHAPTER_POSITION"
        const val CHAPTER_POSITION_OFFSET = "CHAPTER_POSITION_OFFSET"
    }

    /**
     * 漫画VM
     *
     * 2023-07-07 23:53:41 周五 下午
     */
    private val mComicVm by viewModel<ComicViewModel>()

    /**
     * WindowInset For immersure or systembar
     *
     * 2023-07-07 23:53:58 周五 下午
     */
    private val mWindowInsetsCompat: WindowInsetsControllerCompat by lazy { WindowInsetsControllerCompat(window, mBinding.root) }

    /**
     * 漫画选项（条漫、等...）
     *
     * 2023-07-07 23:54:42 周五 下午
     */
    private val mComicCategory by lazy { ComicCategories(this, mBinding.comicFcv) }

    /**
     * Activitiy GestureHelper （手势处理）
     *
     * 2024-06-16 15:38:48 周日 下午
     * @author crowforkotlin
     */
    private lateinit var mComicGestureTip: ComicGestureTip

    /**
     * ErrorViewStub
     *
     * 2024-01-27 23:47:49 周六 下午
     * @author crowforkotlin
     */
    private var mBaseErrorViewStub by BaseNotNullVar<BaseErrorViewStub>(true)

    private var mIsSliding = false
    private var mIsLock = false
    private var mTipViewVisibilityJob: Job? = null

    /**
     * 评论适配器
     *
     * 2023-07-07 21:49:53 周五 下午
     */
    private var mCommentAdapter: ComicCommentRvAdapter? = null

    override fun onDestroy() {
        MangaXProgressFactory.clear()
        mTipViewVisibilityJob?.cancel()
        mTipViewVisibilityJob = null
        mCommentAdapter = null
        super.onDestroy()
    }

    /**
     * 初始化视图
     *
     * 2023-07-07 23:55:31 周五 下午
     */
    override fun initView(savedInstanceState: Bundle?) {
        val dp5 = resources.getDimensionPixelSize(baseR.dimen.base_dp5)

        // 初始化viewstub
        mBaseErrorViewStub = baseErrorViewStub(mBinding.error, lifecycle) {
            mBaseErrorViewStub.loadLayout(visible = false, animation = true)
            mBinding.loading.animateFadeIn()
            launchDelay(BASE_ANIM_300L) {
                mComicVm.input(BookIntent.GetComicPage(mComicVm.mPathword, mComicVm.mCurrentChapterUuid))
            }
        }

        // 全屏
        immersionFullScreen(mWindowInsetsCompat)

        // 沉浸式边距
        immersionPadding(mBinding.root) { view, insets, _ ->
            val top = insets.top
            mBinding.topAppbar.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = top }
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
            }
            mBinding.comment.updatePadding(insets.left, dp5 + top, insets.right, dp5 + insets.bottom )
            mBinding.bottomAppbar.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin =  dp5 + insets.bottom }
        }

        // 初始化适配器
        mBinding.commentList.adapter = ComicCommentRvAdapter(lifecycleScope) { }.run {
            mCommentAdapter = this
            withLoadStateFooter(MangaXLoadStateAdapter { retry() })
        }

        // 禁止滑动
        mBinding.root.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)

        // 沉浸式状态栏和工具栏
        immersionBarStyle()

        // 内存重启 后 savedInstanceState不为空 防止重复添加Fragment
        if (savedInstanceState == null) {

            mBinding.loading.isVisible = true
        }

        // 记忆亮度
        val light = ReaderSetting.mLight
        mBinding.fullView.setBackgroundColor(ColorUtils.setAlphaComponent(Color.BLACK, (100 - light) * 190 / 100))
        mBinding.sliderLight.value = light.toFloat()
    }

    /**
     * 初始化事件
     *
     * 2023-07-08 01:06:02 周六 上午
     */
    override fun initListener() {

        val slideListener = Slider.OnChangeListener  { _, value, _ ->
            supportFragmentManager.setFragmentResult(SLIDE, bundleOf(SLIDE to value.toInt()))
        }

        mComicGestureTip =  ComicGestureTip(this, this)

        mBinding.topAppbar.navigateIconClickGap { finishActivity() }

        mBinding.slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                if (!mIsSliding) { supportFragmentManager.setFragmentResult(SLIDE, bundleOf(SLIDE to slider.value.toInt())) }
                mIsSliding = true
                mBinding.slider.addOnChangeListener(slideListener)
            }
            override fun onStopTrackingTouch(p0: Slider) {
                mIsSliding = false
                mBinding.slider.clearOnChangeListeners()
            }
        })

        mBinding.bottomToolbar.setOnMenuItemClickListener {
            when(it.itemId) {
                R.id.action_options -> {
                    ComicBottomSheetFragment().show(supportFragmentManager, null)
                }
            }
            true
        }

        mBinding.sliderLight.addOnChangeListener { _, value, _ ->
            val light = value.toInt()
            ReaderSetting.saveLight(light)
            mBinding.fullView.setBackgroundColor(ColorUtils.setAlphaComponent(Color.BLACK, (100 - light) * 190 / 100))
        }

        mBinding.light.setClickListener {
            val transition = androidx.transition.TransitionSet()
                .setDuration(BASE_ANIM_300L)
                .addTransition(androidx.transition.Fade().addTarget(mBinding.cardSlide))
                .addTransition(ChangeBounds())
            androidx.transition.TransitionManager.beginDelayedTransition(mBinding.bottomAppbar, transition)
            if (mBinding.cardSlide.isVisible) {
                mBinding.cardSlide.isGone = true
            } else {
                mBinding.cardSlide.isVisible = true
            }
        }

        mBinding.commentButton.setClickListener { mBinding.root.open() }

        mBinding.rotate.setClickListener {
            supportFragmentManager.setFragmentResult("ROTATE", bundleOf())
        }

        supportFragmentManager.setFragmentResultListener(ACTIVITY_OPTION, this) { key, bundle ->
            when(bundle.getInt(EVENT, -1)) {
                ReaderEvent.READER_MODE -> {
                    lifecycleScope.launch {
                        supportFragmentManager.clearFragmentResultListener(CHAPTER_POSITION)
                        supportFragmentManager.clearFragmentResultListener(SLIDE)
                        val comicType = bundle.getInt(VALUE)
                        ReaderSetting.saveReaderMode(comicType)
                        applyFragment(comicType)
                        val pos = mComicVm.getChapterPagePos()
                        comicType.whenCategories(
                            onStandard = { setChapterResult(pos, mComicVm.getPosOffset()) },
                            onStript = { setChapterResult(pos, mComicVm.getPosOffset()) },
                            onPageLtr = { setChapterResult(pos, 0) },
                            onPageRtl = { setChapterResult(pos, 0) },
                            onPageTtb = { setChapterResult(pos, 0) },
                            onPageBtt =  { setChapterResult(pos, 0) }
                        )
                    }
                }
                ReaderEvent.READER_AREA -> {
                    lifecycleScope.launch {
                        val area = bundle.getInt(VALUE)
                        ReaderSetting.saveReaderArea(area)
                        ComicCategories.CURRENT_AREA = area
                        showGestureTipView()
                    }
                }
            }
        }

        mBinding.refresh.setOnRefreshListener {
            launchDelay(BASE_ANIM_300L shl 1) { mBinding.refresh.isRefreshing = false }
            onClollectState(true)
        }

        mBinding.commentSubmit.setClickListener {
            val text = (mBinding.commentInputEdit.text ?: "").toString()
            when {
                MangaXPreferencesConfig.mCopyToken.isEmpty() -> {
                    toast(getString(mangaR.string.mangax_token_error_relogin))
                }
                text.isEmpty() -> {
                    toast(getString(R.string.book_comment_edit_not_empty))
                }
                text.isAllWhiteSpace() -> {
                    toast(getString(R.string.book_comment_edit_not_empty))
                }
                text.length > 200 -> {
                    toast(getString(R.string.book_comment_edit_length_invalid))
                }
                else -> {
                    mComicVm.input(BookIntent.SubmitComment(mComicVm.mCurrentChapterUuid, text))
                }
            }
        }

        mBinding.root.addDrawerListener(object : DrawerLayout.DrawerListener {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) { }
            override fun onDrawerClosed(drawerView: View) {
                // 禁止滑动
                mBinding.root.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)
            }
            override fun onDrawerStateChanged(newState: Int) {
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(mBinding.root.windowToken, 0)
            }
            override fun onDrawerOpened(drawerView: View) {
                sendFragmentResult(ReaderEvent.OPEN_DRAWER)
                // 允许滑动
                mBinding.root.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED)
                lifecycleScope.tryConvert(mComicVm.mComicInfo.mSubTitle.orEmpty()) {
                    if (mBinding.commentTopbar.subtitle != it) {
                        mBinding.commentTopbar.subtitle = it
                        onClollectState(true)
                    }
                }
            }
        })
    }

    /**
     * 初始化数据
     *
     * 2023-07-07 23:55:54 周五 下午
     */
    override fun initData(savedInstanceState: Bundle?) {
        if (!intent.getBooleanExtra(ROTATE, false)) {
            // A malformed INFO payload used to reach Moshi unguarded, and the
            // JsonEncodingException propagated out of onCreate and took the whole
            // app to the crash screen. The activity is launched from several places
            // (chapter row, read-now button, an external launcher), so a bad payload
            // is treated as "cannot open the chapter" instead.
            val info = runCatching {
                toTypeEntity<ComicActivityInfo>(intent.getStringExtra(INFO))
            }.getOrNull() ?: return finishActivity(getString(mangaR.string.mangax_loading_error))
            mComicVm.mComicInfo = info
            mComicVm.mChapterNextUuid = info.mChapterNextUuid
            mComicVm.mChapterPrevUuid = info.mChapterPrevUuid
            mBinding.topAppbar.title = info.mTitle
            mBinding.topAppbar.subtitle = info.mSubTitle
            mComicVm.input(BookIntent.GetComicPage(info.mPathword, info.mChapterCurrentUuid))
        } else {
            intent.removeExtra(ROTATE)
        }
        lifecycleScope.launch {
            if (savedInstanceState == null) {
                applyFragment(
                    type = ReaderSetting.mReaderMode,
                    skip = true
                )
            }
        }
        mComicVm.initComicReader {
            mComicVm.mReaderComic?.let { comic ->
                setChapterResult(comic.mChapterPagePosition, comic.mChapterPagePositionOffset)
            }
        }
    }

    /**
     * 初始化观察者
     *
     * 2023-09-01 23:08:52 周五 下午
     */
    override fun initObserver(savedInstanceState: Bundle?) {

        onClollectState()

        /*lifecycleScope.launch {
            ComicGestureTip.mCurrentGravityFlow.collectLatest {
                if (it == ComicGestureTip.CENTER) {

                }
            }
        }*/

        lifecycleScope.launch {
            mComicVm.uiState.collect { state ->
                state?.let { uiState ->
                    if (mBinding.infobar.isGone) mBinding.infobar.animateFadeIn()
                    val readerContent = uiState.mReaderContent ?: return@let
                    val currentPage = uiState.mCurrentPagePos
                    val _currentPage = if (currentPage == -1) 1 else currentPage
                    val totalPage = uiState.mTotalPages
                    mBinding.infobar.update(
                        currentPage = _currentPage,
                        totalPage = totalPage,
                        info = readerContent.mChapterInfo ?: return@let,
                        percent = mComicVm.computePercent(
                            pageIndex = _currentPage,
                            totalPage = totalPage,
                            info = readerContent.mChapterInfo
                        )
                    )
                    val chapterName = readerContent.mChapterInfo.mChapterName
                    if (mChineseConvert) {
                        lifecycleScope.launch {
                            if (mBinding.root.isOpen) { mBinding.commentTopbar.subtitle = MangaXChineseConverter.convert(chapterName.orEmpty()) }
                            mBinding.topAppbar.title = MangaXChineseConverter.convert(readerContent.mComicName.orEmpty())
                            mBinding.topAppbar.subtitle =  MangaXChineseConverter.convert(chapterName.orEmpty())
                        }
                    } else {
                        mBinding.topAppbar.subtitle =  chapterName
                        mBinding.topAppbar.title = readerContent.mComicName
                        if (mBinding.root.isOpen) { mBinding.commentTopbar.subtitle = chapterName }
                    }

                    if (mBinding.bottomAppbar.isGone || !mIsSliding) {
                        var pageFloat = uiState.mCurrentPagePos.toFloat()
                        val pageTotal = uiState.mTotalPages.toFloat()
                        pageFloat = pageFloat.coerceIn(1f, if(pageFloat >= 1f) pageFloat else 1f)
                        updateSliderValue(pageFloat, pageTotal)
                    }
                    if (currentPage == -1) return@collect
                    mComicVm.tryUpdateReaderComicInfo(currentPage, state.mCurrentPagePosOffset, state.mChapterID, readerContent.mChapterInfo) {
                        intent.putExtra(INFO, toJson(it))
                    }
                }
            }
        }

        mComicVm.onOutput { intent ->
            when(intent) {
                is BookIntent.GetComicPage -> {
                    if (!this.intent.getBooleanExtra("INIT", false)) {
                        intent.mViewState
                            .doOnError { _, _ -> showErrorPage() }
                            .doOnSuccess {
                                val page = intent.comicpage
                                if (page != null) {
                                    this.intent.putExtra("INIT", true)
                                    setChapterResult(-1, mComicVm.getPosOffset())
                                    if(mBinding.loading.isVisible) mBinding.loading.animateFadeOutGone()
                                    lifecycleScope.tryConvert(page.mComic.mName, mBinding.topAppbar::setTitle)
                                    lifecycleScope.tryConvert(page.mChapter.mName) {
                                        mBinding.topAppbar.subtitle = it
                                        mBinding.commentTopbar.subtitle = it
                                    }
                                    updateSliderValue(1f, page.mChapter.mContents.size.toFloat())
                                    showGestureTipView()
                                } else {
                                    showErrorPage()
                                }
                            }
                    }
                }
                is BookIntent.GetComicComment -> {
                    intent.mViewState
                        .doOnSuccess {
                            if (intent.commentResp == null) {
                                mBinding.commentTopbar.title = getString(R.string.book_comment_comic_title_count, 0)
                            } else {
                                mBinding.commentTopbar.title = getString(R.string.book_comment_comic_title_count, intent.commentResp.mTotal ?: 0)
                            }
                        }
                }
                is BookIntent.SubmitComment -> {
                    intent.mViewState
                        .doOnLoading { mBinding.commentSubmit.isEnabled = false }
                        .doOnError { _, _ ->
                            launchDelay(BASE_ANIM_300L) { mBinding.refresh.isRefreshing = false }
                            mBinding.commentSubmit.isEnabled = true
                            toast(getString(mangaR.string.mangax_loading_error))
                        }
                        .doOnSuccess {
                            launchDelay(BASE_ANIM_300L) { mBinding.refresh.isRefreshing = false }
                            mBinding.commentSubmit.isEnabled = true
                            mBinding.commentInputEdit.text = null
                            if(intent.resp?.mCode == 200) toast(getString(R.string.book_comment_success))
                            else  {
                                lifecycleScope.tryConvert(intent.resp?.mMessage ?: return@doOnSuccess run { toast(getString(mangaR.string.mangax_loading_error)) }) { toast(it) }
                            }
                        }
                }
            }
        }
    }

    private fun onClollectState(reset: Boolean = false) {
        lifecycleScope.launch {
            if (reset) {
                mComicVm.mComicCommentFlowPage = null
                mCommentAdapter?.submitData(PagingData.empty())
            }
            withCreated {
                if (mComicVm.mComicCommentFlowPage == null) {

                    // 发送获取书架 “漫画” 的意图 需要动态收集书架状态才可
                    mComicVm.input(BookIntent.GetComicComment(mComicVm.mCurrentChapterUuid))

                }

                // 每个观察者需要一个单独的生命周期块，在同一个会导致第二个观察者失效 收集书架 漫画Pager状态
                repeatOnLifecycle {
                    mComicVm.mComicCommentFlowPage?.collect {
                        mCommentAdapter?.submitData(it)
                    }
                }
            }
        }
    }

    private fun showErrorPage() {
        launchDelay(BASE_ANIM_300L) {
            mBinding.loading.animateFadeOut().withEndAction {
                mBinding.loading.isGone = true
                mBaseErrorViewStub.loadLayout(visible = true, animation = true)
            }
        }
    }

    /**
     * Lifecycle onCreate
     *
     * 2023-07-07 23:56:16 周五 下午
     */
    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        ReaderSetting.sync()
        ComicCategories.CURRENT_AREA = ReaderSetting.mReaderArea
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            // 只有手机（屏幕最短边 < 600dp）才把阅读器锁成竖屏。
            // 平板/折叠屏上锁竖屏会被系统信箱化：窗口按竖屏比例居中，左右留黑边。
            if (!BaseWindowSize.isLargeScreen(this)) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        immersionFullView(window)
        immerureCutoutCompat(window)
    }

    /**
     * Lifecycle onStart
     *
     * 2023-07-07 23:56:48 周五 下午
     */
    override fun onStart() {
        super.onStart()
        onBackPressedDispatcher.addCallback(this) {
            if (mBinding.root.isOpen) mBinding.root.closeDrawers()
            else finishActivity()
        }
    }

    /**
     * Activity Event onTouch
     *
     * 2023-07-07 23:56:56 周五 下午
     */
    override fun onTouch(area: Int, ev: MotionEvent) {
        if (mIsLock) return
        transitionBar(mBinding.topAppbar.isVisible)
    }

    /**
     * Activity Event dispatchTouchEvent
     *
     * 2023-07-07 23:57:39 周五 下午
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (mBinding.root.isOpen) return super.dispatchTouchEvent(ev)
        else {
            if (hasGlobalPoint(ev)) return super.dispatchTouchEvent(ev)
        }
        mComicGestureTip.dispatchTouchEvent(ev, mBinding.root.measuredWidth, mBinding.root.measuredHeight)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = event.action
        val code = event.keyCode
        if (action == KeyEvent.ACTION_DOWN) {
            if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                if (mBinding.root.isOpen) { mBinding.root.closeDrawers() } else { mBinding.root.open() }
                return true
            }
            if (code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                mIsLock = !mIsLock
                toast(
                    if (mIsLock) {
                        getString(R.string.book_lock)
                    } else {
                        getString(R.string.book_unlock)
                    }
                )
                return true
            }
        }

        return super.dispatchKeyEvent(event)
    }

    /**
     * 检查点击范围内是否存在指定控件
     *
     * 2023-09-04 01:30:21 周一 上午
     */
    private fun hasGlobalPoint(ev: MotionEvent): Boolean {
        if (mBinding.root.isOpen) return true
        val rawX = ev.rawX.toInt()
        val rawY = ev.rawY.toInt()
        val hasToolbar = hasGlobalPoint(mBinding.topAppbar, rawX, rawY)
        val hasBottomBar = hasGlobalPoint(mBinding.bottomAppbar, rawX, rawY)
        if (hasToolbar || hasBottomBar) return true
        var hasRetry =false
        var hasButton = false
        val fragment = supportFragmentManager.fragments.firstOrNull()
        mBaseErrorViewStub.mVsBinding?.let { binding ->
            if (mBaseErrorViewStub.isVisible()) {
                hasRetry = hasGlobalPoint(binding.retry, rawX, rawY)
            }
        }
        if (fragment is ComicStandardFragment || fragment is ComicStriptFragment || fragment is ComicPageHorizontalFragment) {
            val rv = ((fragment.view as FrameLayout)[0] as RecyclerView)
            val childView = rv.findChildViewUnder(ev.x, ev.y)
            if(childView is FrameLayout) {
                childView.forEach {
                    if (fragment.isRemoving) return false
                    if(it is MaterialButton) {
                        hasButton = hasGlobalPoint(it, rawX, rawY)
                    }
                }
            }
            else if (childView is ConstraintLayout) {
                childView.forEach {
                    if (fragment.isRemoving) return false
                    if(it is MaterialButton) {
                        hasButton = hasGlobalPoint(it, rawX, rawY)
                    }
                }
            }
        }
        return  hasButton || hasRetry
    }

    /**
     * Exit Activity With Animation and can add information
     *
     * 2023-09-01 22:41:49 周五 下午
     */
    @Suppress("DEPRECATION")
    private fun finishActivity(message: String? = null) {
        message?.let { toast(it) }
        finish()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    /**
     * TransitionBar With Animation
     *
     * 2023-09-01 22:43:35 周五 下午
     */
    private fun transitionBar(isHide: Boolean) {
        val transition = TransitionSet()
            .setDuration(BASE_ANIM_300L)
            .addTransition(Slide(Gravity.TOP).addTarget(mBinding.topAppbar))
            .addTransition(Slide(Gravity.BOTTOM).addTarget(mBinding.bottomAppbar))
            .addTransition(Fade().addTarget(mBinding.infobar))
        TransitionManager.beginDelayedTransition(mBinding.root, transition)
        mBinding.topAppbar.isGone = isHide
        mBinding.bottomAppbar.isGone = isHide
        val isDarkMode = MangaXThemeExt.isDarkMode()
        mWindowInsetsCompat.isAppearanceLightStatusBars = !isDarkMode
        mWindowInsetsCompat.isAppearanceLightNavigationBars = !isDarkMode
        if (isHide) {
            immersionFullScreen(mWindowInsetsCompat)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            mWindowInsetsCompat.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    /**
     * 沉浸式工具栏、导航栏、状态栏样式
     *
     * 2023-09-02 19:12:24 周六 下午
     */
    private fun immersionBarStyle(alpha: Int = 255) {
        (mBinding.topAppbar.background as MaterialShapeDrawable).apply {
            val color = ColorUtils.setAlphaComponent(resolvedTintColor, alpha)
            window.statusBarColor = color
            window.navigationBarColor = color
            mBinding.comment.setBackgroundColor(color)
        }
    }

    private fun setChapterResult(position: Int, offset: Int) {
        supportFragmentManager.setFragmentResult(CHAPTER_POSITION, Bundle().also {
            it.putInt(CHAPTER_POSITION_OFFSET, offset)
            it.putInt(CHAPTER_POSITION, position)
        })
    }

    private fun updateSliderValue(value: Float, to: Float) {
        var pageTotal = to
        var pageValue = value
        val pageFrom: Float
        if (pageTotal <= 1f) {
            pageFrom = 0f
            pageValue = 1f
            pageTotal =  1f
        } else {
            pageFrom = 1f
        }
        pageValue = min(pageTotal, pageValue)
        mBinding.slider.valueFrom =pageFrom
        mBinding.slider.value = pageValue
        mBinding.slider.valueTo = pageTotal
    }

    private inline fun Int.whenCategories(
        crossinline onStandard: () -> Unit,
        crossinline onStript: () -> Unit,
        crossinline onPageLtr: () -> Unit,
        crossinline onPageRtl: () -> Unit,
        crossinline onPageTtb: () -> Unit,
        crossinline onPageBtt: () -> Unit,
        crossinline orElse: () -> Unit = {}
    ) {
        when(this) {
            ComicCategories.READER_MODE_STANDARD -> onStandard()
            ComicCategories.READER_MODE_STRIPT -> onStript()
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR -> onPageLtr()
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL -> onPageRtl()
            ComicCategories.READER_MODE_PAGE_VERTICAL_TTB -> onPageTtb()
            ComicCategories.READER_MODE_PAGE_VERTICAL_BTT -> onPageBtt()
            else -> { orElse() }
        }
    }

    private fun applyFragment(type: Int, skip: Boolean = false) {
        mComicCategory.apply(type)
        if (skip) return
        showGestureTipView()
    }
    private fun showGestureTipView() {
        if (mTipViewVisibilityJob != null && ComicCategories.CURRENT_AREA == ComicCategories.CLOSE) {
            mTipViewVisibilityJob?.cancel()
            mTipViewVisibilityJob = null
            mBinding.gestureTipView.animateFadeOutGone()
            return
        }
        mBinding.gestureTipView.invalidate()
        mBinding.gestureTipView.animateFadeIn()
        mTipViewVisibilityJob?.cancel()
        mTipViewVisibilityJob = lifecycleScope.launch {
            delay(2000)
            mBinding.gestureTipView.animateFadeOut()
                .withEndAction {
                    mBinding.gestureTipView.isGone = true
                    mTipViewVisibilityJob = null
                }
        }
    }
}
