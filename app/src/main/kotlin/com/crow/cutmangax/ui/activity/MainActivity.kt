package com.crow.cutmangax.ui.activity

import UpdateDialog
import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.platform.ComposeView
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.crow.base.application.app
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.dpToPx
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.cutmangax.R
import com.crow.cutmangax.model.theme.MangaXThemeOverlay
import com.crow.cutmangax.ui.compose.AppRoot
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.copy.CopySiteResolver
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.ProvideWindowTextScale
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.helper.ReadingSync
import com.crow.module_main.databinding.MainNoticeLayoutBinding
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.model.config.shouldPromptUpdate
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.view.initContent
import com.crow.module_main.ui.view.initFailureView
import com.crow.module_main.ui.view.initRetryView
import com.crow.module_main.ui.view.shouldSkipNoticeForce
import com.crow.module_main.ui.view.showNoticeDialog
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.get
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.module_main.R as MainR

class MainActivity : BaseMviActivity<ViewBinding>() {
    private var mBackDispatcher: OnBackPressedCallback? = null
    private var mNoticeBinding: MainNoticeLayoutBinding? = null
    private var mNoticeDialog: AlertDialog? = null

    /** 当前弹窗确实展示过的公告版本；为 null 时关闭弹窗不写入已读。 */
    private var mPendingNoticeVersion: Long? = null

    /** 手动请求的协程句柄；关闭弹窗或自动公告接管时需要取消。 */
    private var mNoticeJob: Job? = null

    /** 上次 onResume 主动拉公告的时间，用于节流。 */
    private var mLastNoticePullAt: Long = 0
    private val mVm by viewModel<MainViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /**
     * 根视图就是 ComposeView。
     *
     * 为什么不用 `ViewBinding { ComposeView(this) }` 这种 SAM 写法：lambda 每次调用都会
     * new 一个新的 ComposeView，而 mBinding 缓存的只是 SAM 对象 —— 第一次 getRoot()
     * 的实例被 setContentView 挂上窗口，initView 里再取 mBinding.root 就拿到第二个
     * 没挂载的实例，setContent 设在了不可见的 View 上，表现就是白屏。
     * 所以这里必须持有唯一实例，getRoot() 永远返回同一个 ComposeView。
     */
    private val mComposeRoot by lazy { ComposeView(this@MainActivity) }

    /** 包一层匿名 ViewBinding，让 getRoot() 恒定返回 [mComposeRoot] 这个唯一实例。 */
    override fun getViewBinding(): ViewBinding =
        object : ViewBinding {
            // 兜底：万一基类与子类各调用一次 setContentView，同一个 ComposeView 会以
            // 「The specified child already has a parent」崩掉；挂之前先摘掉旧父容器
            override fun getRoot(): View {
                (mComposeRoot.parent as? android.view.ViewGroup)?.removeView(mComposeRoot)
                return mComposeRoot
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = if (savedInstanceState == null) installSplashScreen() else null

        // 这里必须要设置Theme，不然下面设置splash中find content会导致theme异常
        setTheme(R.style.App_Theme_CutMangaX)
        // 上面那行是基础主题（含启动屏、窗口背景）；这一行只覆盖强调色。
        // setTheme 是整体替换而不是合并，所以必须排在基础主题之后。
        setTheme(MangaXThemeOverlay.resolveTheme(this))
        // 高对比度用 Overlay 叠加在预设主题之上，而不是替换整套主题
        if (MangaXThemeOverlay.shouldApplyBlackOverlay()) {
            theme.applyStyle(R.style.App_Theme_Overlay_Black, true)
        }

        super.onCreate(savedInstanceState)

        splash?.let { setSplashScreenExitAnimation(it) }

        // 横屏时屏幕挖孔在左/右两侧。允许窗口画进挖孔区域，再让 MainFragment 用 displayCutout
        // 内边距把内容让开；不允许的话系统会在挖孔那一侧留一条黑边，看起来就像"没铺满"。
        immerureCutoutCompat(window)

        // 第一次启动初始化APP（清除数据后重新打开）则获取动态站点
        if (MangaXPreferencesConfig.mAppFirstInit) {
            MangaXPreferencesConfig.saveAppFirstInit(false)
            refreshRemoteConfig(includeSite = true)
        } else if (MangaXPreferencesConfig.mDynamicSite) {
            refreshRemoteConfig(includeSite = true)
        } else {
            refreshRemoteConfig(includeSite = false)
        }

        window.apply { WindowCompat.getInsetsController(this, this.decorView).isAppearanceLightStatusBars = (!MangaXThemeExt.isDarkMode()) }
    }

    /**
     * 拉取一次远程配置。
     *
     * 各意图彼此独立：站点失败不影响请求头补丁，请求头补丁失败也不影响公告，
     * 所以这里不串行等待，直接并行投递。
     */
    private fun refreshRemoteConfig(includeSite: Boolean) {
        if (includeSite) mVm.input(AppIntent.GetSite())
        mVm.input(AppIntent.GetHeaderCopy())
        mVm.input(AppIntent.GetHeaderHot())
    }

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {
        // 沉浸式Edge To Edge
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // 外壳整棵交给 Compose（抽屉 + 一级导航 + NavHost），页面内容原样复用
        mComposeRoot.setContent {
            MangaXTheme {
                ProvideWindowTextScale { AppRoot() }
            }
        }
    }

    /**
     * 回到前台时主动拉一次公告。
     *
     * Service 每 60 秒轮询一次，用户在两次轮询之间回到应用时，新公告要等到下一次轮询
     * 才有机会出现。这里在每次 onResume 直接拉一次，配合粘性通道，公告不必等轮询周期。
     * 失败静默：公告拿不到不该打扰用户，Service 的轮询仍是兜底。
     */
    override fun onResume() {
        super.onResume()
        ReadingSync.retryPending(get<BookRepository>())
        // 节流：弹窗、拉起系统界面都会回调 onResume，频繁拉取只会重复投递。
        val now = System.currentTimeMillis()
        if (now - mLastNoticePullAt < 60_000L) return
        mLastNoticePullAt = now
        lifecycleScope.launch {
            val notice =
                try {
                    mVm.getNoticeOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                } ?: return@launch
            if (!isActive || isFinishing || isDestroyed) return@launch
            // 前台已经拿到公告全文，直接交给弹窗展示，不再发起第二次请求。
            showAutomaticNotice(notice)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelNoticeRequest()
        val dialog = mNoticeDialog
        mNoticeDialog = null
        mNoticeBinding = null
        mPendingNoticeVersion = null
        dialog?.dismiss()
        mBackDispatcher?.remove()
        mBackDispatcher = null
    }

    override fun initListener() {
    }

    override fun initObserver(savedInstanceState: Bundle?) {
        lifecycleScope {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch { mVm.updates.monitor(MangaXPreferencesConfig.autoCheckUpdate) }
                mVm.updates.pending.collect { showPendingUpdate() }
            }
        }

        lifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                when (event.first) {
                    MangaXEvent.APP_NOTICE_DIALOG -> {
                        openNoticeDialogManually()
                    }
                    MangaXEvent.UPDATE_ROUTE -> {
                        mVm.input(AppIntent.GetHeaderCopy())
                    }
                    MangaXEvent.UPDATE_SITE -> {
                        mVm.input(AppIntent.GetSite())
                    }
                }
            }
        }

        // 公告走粘性通道：轮询在 Service 线程发出，早于本界面的订阅，普通总线会丢弃那一次。
        // 粘性通道 replay = 1，订阅时会补收最近一条未读公告。
        lifecycleScope {
            FlowBus.withStick<Any>(FlowBus.ANNOUNCEMENT).events.collectLatest {
                val notice = (it as? BaseValue)?.mValue as? Notice ?: return@collectLatest
                // 粘性事件已携带公告全文，直接展示，避免再触发一次请求。
                showAutomaticNotice(notice)
            }
        }

        mVm.onOutput { intent ->
            when (intent) {
                is AppIntent.GetSite ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            // 远程配置取不到时只回退到内置首项，不去探测：这条路径通常意味着网络
                            // 本身不可用，再探测只会多等几秒才显示错误。
                            MangaXStrings.URL.setCopyMangaUrl(MangaXStrings.URL.CopyManga01)
                        }.doOnSuccess {
                            val siteList = intent.resp ?: return@doOnSuccess
                            // 探测是 IO，且不能在主线程做：放到协程里，失败就保留当前主机。
                            lifecycleScope.launch(Dispatchers.IO) {
                                val client = app.get<okhttp3.OkHttpClient>(com.crow.cutmangax.model.di.publicHttp)
                                val listHost =
                                    CopySiteResolver.resolve(
                                        client,
                                        siteList.sites.map { it.url to it.level },
                                        MangaXStrings.URL.CANDIDATE_COPY_HOSTS,
                                    )
                                val detailHost =
                                    CopySiteResolver.resolve(
                                        client,
                                        siteList.detailSites.map { it.url to it.level },
                                        MangaXStrings.URL.CANDIDATE_COPY_DETAIL_HOSTS,
                                    )
                                withContext(Dispatchers.Main) {
                                    listHost?.let { MangaXStrings.URL.setCopyMangaUrl(it) }
                                    detailHost?.let { MangaXStrings.URL.setCopyDetailUrl(it) }
                                }
                            }
                        }

                else -> Unit
            }
        }
    }

    private fun showPendingUpdate() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || isFinishing || isDestroyed) return
        if (supportFragmentManager.isStateSaved || mNoticeBinding != null) return
        val monitor = mVm.updates
        val prompt = monitor.pending.value ?: return
        val result = prompt.check
        val info = result?.info
        if (info == null) {
            if (prompt.manual) toast(getString(MainR.string.main_update_error))
        } else if (prompt.manual || shouldShowAutomaticUpdate(info)) {
            if (!UpdateDialog.show(supportFragmentManager, info, result.partial)) return
        }
        monitor.consume(prompt)
    }

    private fun shouldShowAutomaticUpdate(info: UpdateInfo): Boolean =
        MangaXPreferencesConfig.mAutoCheckUpdate &&
            shouldPromptUpdate(
                currentVersionCode = getCurrentVersionCode(),
                latestVersionCode = info.latest.versionCode,
                force = info.force,
                skippedVersionCode = MangaXPreferencesConfig.mSkipUpdateVersion,
                forceVersionCode = info.forceVersionCode,
            )

    /** 自动路径只接受比本地已读和本进程已展示版本都新的公告，避免同版重复弹出。 */
    private fun isNoticeNew(version: Long): Boolean =
        version > MangaXPreferencesConfig.mNoticeVersion &&
            version > (mPendingNoticeVersion ?: 0L)

    /** 自动路径收到公告全文后直接展示；已有弹窗时复用当前窗口，不叠加第二个窗口。 */
    private fun showAutomaticNotice(notice: Notice) {
        if (isFinishing || isDestroyed || !isNoticeNew(notice.version)) return
        if (UpdateDialog.isShowing(supportFragmentManager)) return
        cancelNoticeRequest()
        displayNotice(ensureNoticeDialog(), notice, cached = false)
    }

    /** 手动入口允许重新查看已读公告；已有弹窗时直接忽略，避免重复窗口。 */
    private fun openNoticeDialogManually() {
        if (isFinishing || isDestroyed || mNoticeBinding != null) return
        val binding = ensureNoticeDialog()
        loadNoticeManually(binding)
    }

    /** 创建唯一弹窗并绑定关闭、重试回调；关闭时取消当前请求并只对真正展示过的版本写已读。 */
    private fun ensureNoticeDialog(): MainNoticeLayoutBinding {
        mNoticeBinding?.let { return it }
        mPendingNoticeVersion = null
        val (binding, dialog) =
            showNoticeDialog(
                layoutInflater,
                false,
                dismissCallback = {
                    cancelNoticeRequest()
                    mPendingNoticeVersion?.let { displayedVersion ->
                        val maxVersion =
                            maxOf(displayedVersion, MangaXPreferencesConfig.mNoticeVersion)
                        if (maxVersion > MangaXPreferencesConfig.mNoticeVersion) {
                            MangaXPreferencesConfig.saveNoticeVersion(maxVersion)
                        }
                    }
                    mPendingNoticeVersion = null
                    mNoticeBinding = null
                    mNoticeDialog?.dismiss()
                    mNoticeDialog = null
                    showPendingUpdate()
                },
                retry = {
                    mNoticeBinding?.let { currentBinding ->
                        currentBinding.initRetryView { loadNoticeManually(currentBinding) }
                    }
                },
            )
        mNoticeBinding = binding
        mNoticeDialog = dialog
        return binding
    }

    /** 手动入口统一走仓库的展示接口，每次只发起一个请求，失败且无已有内容时才显示错误页。 */
    private fun loadNoticeManually(binding: MainNoticeLayoutBinding) {
        if (mNoticeBinding !== binding) return
        cancelNoticeRequest()
        mNoticeJob =
            lifecycleScope.launch {
                val display =
                    try {
                        mVm.noticeForDisplay()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                // 请求被取消、弹窗已关闭或被自动公告接管时，迟到结果不得再改动界面。
                if (!isActive || isFinishing || isDestroyed || mNoticeBinding !== binding) return@launch
                if (display == null) {
                    // 已有内容时失败只忽略，不能用错误页覆盖已经展示的公告。
                    if (mPendingNoticeVersion == null) binding.initFailureView()
                    return@launch
                }
                val skipForce =
                    shouldSkipNoticeForce(
                        localVersion = MangaXPreferencesConfig.mNoticeVersion,
                        remoteVersion = display.notice.version,
                    )
                displayNotice(
                    binding = binding,
                    notice = display.notice,
                    cached = display.cached,
                    skipForce = skipForce,
                )
            }
    }

    /** 内容真正交给界面后才记录展示版本，确保失败或中途关闭不会写入已读。 */
    private fun displayNotice(
        binding: MainNoticeLayoutBinding,
        notice: Notice,
        cached: Boolean,
        skipForce: Boolean = false,
    ) {
        if (isFinishing || isDestroyed || mNoticeBinding !== binding) return
        lifecycleScope.initContent(binding, notice, skipForce = skipForce, cached = cached)
        mPendingNoticeVersion = notice.version
    }

    /** 取消当前请求；协程恢复后通过 isActive 与 binding 身份丢弃迟到结果。 */
    private fun cancelNoticeRequest() {
        mNoticeJob?.cancel()
        mNoticeJob = null
    }

    private fun setSplashScreenExitAnimation(splashScreen: SplashScreen?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && splashScreen != null) {
            val root = findViewById<View>(android.R.id.content)

            splashScreen.setOnExitAnimationListener { splashProvider ->
                // For some reason the SplashScreen applies (incorrect) Y translation to the iconView
                splashProvider.iconView.translationY = 0F

                val activityAnim =
                    ValueAnimator.ofFloat(1F, 0F).apply {
                        interpolator = LinearOutSlowInInterpolator()
                        duration = 1000L
                        addUpdateListener { va ->
                            val value = va.animatedValue as Float
                            root.translationY = value * 16.dpToPx
                        }
                    }
                val splashAnim =
                    ValueAnimator.ofFloat(1F, 0F).apply {
                        interpolator = FastOutSlowInInterpolator()
                        duration = 1000L
                        addUpdateListener { va ->
                            val value = va.animatedValue as Float
                            splashProvider.view.alpha = value
                        }
                        doOnEnd {
                            splashProvider.remove()
                        }
                    }

                activityAnim.start()
                splashAnim.start()
            }
        }
    }
}
