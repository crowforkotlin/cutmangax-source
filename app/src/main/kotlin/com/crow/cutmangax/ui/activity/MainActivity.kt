package com.crow.cutmangax.ui.activity

import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.helper.ReadingSync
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
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.dpToPx
import com.crow.base.application.GlobalEvent
import com.crow.base.application.app
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.immerureCutoutCompat
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.copy.CopySiteResolver
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.cutmangax.model.theme.MangaXThemeOverlay
import com.crow.cutmangax.ui.compose.AppRoot
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_main.databinding.MainNoticeLayoutBinding
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.view.initContent
import com.crow.module_main.ui.view.initFailureView
import com.crow.module_main.ui.view.initRetryView
import com.crow.module_main.ui.view.showNoticeDialog
import com.crow.module_main.ui.viewmodel.MainViewModel
import com.crow.cutmangax.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.get
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : BaseMviActivity<ViewBinding>()  {

    private var mBackDispatcher: OnBackPressedCallback? = null
    private var mNoticeBinding: MainNoticeLayoutBinding? = null

    /** 已经弹出过的公告版本，防止 Service 轮询与 onResume 重复投递时各弹一次。 */
    private var mShownNoticeVersion: Long = 0

    /** 当前弹窗对应的公告版本；关闭弹窗时写进 MMKV，作为"已读"依据。 */
    private var mPendingNoticeVersion: Long = 0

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
    override fun getViewBinding(): ViewBinding = object : ViewBinding {
        // 兜底：万一基类与子类各调用一次 setContentView，同一个 ComposeView 会以
        // 「The specified child already has a parent」崩掉；挂之前先摘掉旧父容器
        override fun getRoot(): View {
            (mComposeRoot.parent as? android.view.ViewGroup)?.removeView(mComposeRoot)
            return mComposeRoot
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = if(savedInstanceState == null) installSplashScreen() else null

        // 这里必须要设置Theme，不然下面设置splash中find content会导致theme异常
        setTheme(R.style.App_Theme_PasteMangaX)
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
                AppRoot()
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
            val notice = runCatching { mVm.getNoticeOnce() }.getOrNull() ?: return@launch
            if (!markNoticeShown(notice.version)) return@launch
            mPendingNoticeVersion = notice.version
            // 直接弹而不是再投一次粘性事件：这里本来就在前台，投递只会在订阅端再判一遍。
            showNoticeDialog()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mBackDispatcher?.remove()
        mBackDispatcher = null
    }

    override fun initListener() {
    }

    override fun initObserver(savedInstanceState: Bundle?) {

        lifecycleScope {
            mMangaXVm.mEvent.collectLatest { event ->
                when(event.first) {
                    MangaXEvent.APP_NOTICE_DIALOG -> { showNoticeDialog() }
                    MangaXEvent.UPDATE_ROUTE -> { mVm.input(AppIntent.GetHeaderCopy()) }
                    MangaXEvent.UPDATE_SITE -> { mVm.input(AppIntent.GetSite()) }
                }

            }
        }

        // 公告走粘性通道：轮询在 Service 线程发出，早于本界面的订阅，普通总线会丢弃那一次。
        // 粘性通道 replay = 1，订阅时会补收最近一条未读公告。
        lifecycleScope {
            FlowBus.withStick<Any>(FlowBus.ANNOUNCEMENT).events.collectLatest {
                val notice = (it as? BaseValue)?.mValue as? com.crow.module_main.model.config.Notice
                // 只在确实比本地已读新时才弹；弹之前记下本次展示的版本，
                // 这样 Service 的轮询与 onResume 的重复投递不会各弹一次。
                if (notice == null || !markNoticeShown(notice.version)) return@collectLatest
                mPendingNoticeVersion = notice.version
                showNoticeDialog()
            }
        }

        mVm.onOutput { intent ->
            when (intent) {
                is AppIntent.GetSite -> intent.mViewState
                    .doOnError { _, _ ->
                        // 远程配置取不到时只回退到内置首项，不去探测：这条路径通常意味着网络
                        // 本身不可用，再探测只会多等几秒才显示错误。
                        MangaXStrings.URL.setCopyMangaUrl(MangaXStrings.URL.CopyManga01)
                    }
                    .doOnSuccess {
                        val siteList = intent.resp ?: return@doOnSuccess
                        // 探测是 IO，且不能在主线程做：放到协程里，失败就保留当前主机。
                        lifecycleScope.launch(Dispatchers.IO) {
                            val client = app.get<okhttp3.OkHttpClient>()
                            val listHost = CopySiteResolver.resolve(
                                client,
                                siteList.sites.map { it.url to it.level },
                                MangaXStrings.URL.CANDIDATE_COPY_HOSTS
                            )
                            val detailHost = CopySiteResolver.resolve(
                                client,
                                siteList.detailSites.map { it.url to it.level },
                                MangaXStrings.URL.CANDIDATE_COPY_DETAIL_HOSTS
                            )
                            withContext(Dispatchers.Main) {
                                listHost?.let { MangaXStrings.URL.setCopyMangaUrl(it) }
                                detailHost?.let { MangaXStrings.URL.setCopyDetailUrl(it) }
                            }
                        }
                    }

                is AppIntent.GetNotice -> intent.mViewState
                    .doOnError { _, _ -> mNoticeBinding?.initFailureView() }
                    .doOnSuccess {
                        val resp = intent.resp ?: return@doOnSuccess
                        // 首页铃铛这条路径不知道版本号，从响应里取，关闭弹窗时写进已读。
                        mPendingNoticeVersion = resp.version
                        mNoticeBinding?.let { binding -> lifecycleScope.initContent(binding, resp) }
                    }

                is AppIntent.GetUpdate -> intent.mViewState
                    .doOnSuccess {
                        lifecycleScope { FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(BaseValue(MangaXStrings.UpdateDialog, intent.resp ?: return@lifecycleScope)) }
                    }

                else -> Unit
            }
        }
    }

    /**
     * 记录"这条公告已经弹过"。
     *
     * @return true 表示本次可以弹；同一个版本第二次进来返回 false。
     */
    private fun markNoticeShown(version: Long): Boolean {
        // 持久判据是 MMKV 里的 mNoticeVersion（关闭弹窗时写入）；这里只拦"同一次进程内重复投递"，
        // 所以不写 MMKV，否则用户在弹窗里还没点"已知晓"就被记成已读。
        if (version <= MangaXPreferencesConfig.mNoticeVersion) return false
        if (version == mShownNoticeVersion) return false
        mShownNoticeVersion = version
        return true
    }

    private fun showNoticeDialog() {
        // 公告可能由三条路径触发（首页铃铛、Service 轮询、onResume 主动拉取），
        // 每条都可能重复投递。已经有一个在显示时直接返回，否则会叠出多份。
        if (mNoticeBinding != null) return
        var pair: Pair<MainNoticeLayoutBinding, AlertDialog>? = null
        pair = showNoticeDialog(layoutInflater, false,
            dismissCallback = {
                // 这条路径（NoticeView.kt:36 的重载）本身不写已读版本，必须在这里补上，
                // 否则点"已知晓"只是关掉弹窗，下次启动同一条公告还会再弹。
                if (mPendingNoticeVersion > MangaXPreferencesConfig.mNoticeVersion) {
                    MangaXPreferencesConfig.saveNoticeVersion(mPendingNoticeVersion)
                }
                mPendingNoticeVersion = 0
                mNoticeBinding = null
                pair?.second?.dismiss()
            },
            retry = { pair?.first?.initRetryView { mVm.input(AppIntent.GetNotice()) } }
        )
        mNoticeBinding = pair.first
        mVm.input(AppIntent.GetNotice())
    }

    private fun setSplashScreenExitAnimation(splashScreen: SplashScreen?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && splashScreen != null) {
            val root = findViewById<View>(android.R.id.content)

            splashScreen.setOnExitAnimationListener { splashProvider ->
                // For some reason the SplashScreen applies (incorrect) Y translation to the iconView
                splashProvider.iconView.translationY = 0F

                val activityAnim = ValueAnimator.ofFloat(1F, 0F).apply {
                    interpolator = LinearOutSlowInInterpolator()
                    duration = 1000L
                    addUpdateListener { va ->
                        val value = va.animatedValue as Float
                        root.translationY = value * 16.dpToPx
                    }
                }
                val splashAnim = ValueAnimator.ofFloat(1F, 0F).apply {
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



/*
fun main() = runBlocking<Unit> {

    launch {
        delay(1000L)
        println("------------------------------------")
        flow { emit(1) }
            .onStart { println("start") }
            .onEach { println("onEach1") }
            .onEach {throw Exception("onEach2") }
            .catch { println("catch : $it") }
            .collect { println(it) }
    }

    println("-----------")


    fun getResult() : String {
        return "Result"
    }

    Flowable.just(getResult())
        .doOnSubscribe {
            println("[Flowable] : doOnSubscribe")
        }
        .doOnComplete {
            println("[Flowable] : doOnComplete")
        }
        .doOnEach {
            println("[Flowable] : doOnEach : $it")
        }
        .doOnNext {
            println("[Flowable] : doOnNext : $it")
        }
        .doAfterNext {
            println("[Flowable] : doAfterNext : $it")
        }
        .doOnError {
            println("[Flowable] : doOnError : $it")
        }
        .doAfterTerminate {
            println("[Flowable] : doAfterTerminate")
        }
        .doFinally {
            println("[Flowable] : doFinally")
        }
        .doOnLifecycle({
            println("doOnLifecycle : Disposable $it")
        }, {
            println("[Flowable] : doOnLifecycle : Run Action")
        }, {
            println("[Flowable] : doOnLifecycle : Run Action")
        })
        .subscribe({
            println("[Flowable] [subscribe] : value is $it")
        }, {
            println("[Flowable] [subscribe] : Throwable : $it")
        }, {
            println("[Flowable] [subscribe] : Run Action")
        }, object : DisposableContainer {
            override fun add(d: Disposable?): Boolean {
                println("[Flowable] [subscribe] : Add $d")
                return true
            }

            override fun remove(d: Disposable?): Boolean {
                println("[Flowable] [subscribe] : Remove")
                return true
            }

            override fun delete(d: Disposable?): Boolean {
                println("[Flowable] [subscribe] : delete $d")
                return true
            }
        })

    println("------------------------")
    Observable.create { it.onNext("onNext") }.subscribe {
        println("123123132123123132")
    }
    Observable.just(getResult())
        .doOnSubscribe {
            println("doOnSubscribe")
        }
        .doOnComplete {
            println("doOnComplete")
        }
        .doOnEach {
            println("doOnEach : $it")
        }
        .doOnNext {
            println("doOnNext : $it")
        }
        .doAfterNext {
            println("doAfterNext : $it")
        }
        .doOnError {
            println("doOnError : $it")
        }
        .doAfterTerminate {
            println("doAfterTerminate")
        }
        .doFinally {
            println("doFinally")
        }
        .doOnLifecycle({
            println("doOnLifecycle : Disposable $it")
        }, {
            println("doOnLifecycle : Run Action")
        })
        .subscribe({
            println("[subscribe] : value is $it")
        }, {
            println("[subscribe] : Throwable : $it")
        }, {
            println("[subscribe] : Run Action")
        }, object : DisposableContainer {
            override fun add(d: Disposable?): Boolean {
                println("[subscribe] : Add $d")
                return true
            }

            override fun remove(d: Disposable?): Boolean {
                println("[subscribe] : Remove")
                return true
            }

            override fun delete(d: Disposable?): Boolean {
                println("[subscribe] : delete $d")
                return true
            }
        })
}
*/
