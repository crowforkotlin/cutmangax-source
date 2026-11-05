package com.crow.cutmangax.ui.activity

import android.animation.ValueAnimator
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentContainerView
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.viewbinding.ViewBinding
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.dpToPx
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_main.databinding.MainNoticeLayoutBinding
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.view.initContent
import com.crow.module_main.ui.view.initFailureView
import com.crow.module_main.ui.view.initRetryView
import com.crow.module_main.ui.view.showNoticeDialog
import com.crow.module_main.ui.viewmodel.MainViewModel
import com.crow.cutmangax.R
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

class MainActivity : BaseMviActivity<ViewBinding>()  {

    private var mBackDispatcher: OnBackPressedCallback? = null
    private var mNoticeBinding: MainNoticeLayoutBinding? = null
    private val mVm by viewModel<MainViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /** 获取ViewBinding */
    override fun getViewBinding() = ViewBinding { FragmentContainerView(this).also { view -> view.id = mangaR.id.app_main_activity_fcv } }
//    override fun getViewBinding() = AppActivityMainBinding.inflate(layoutInflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = if(savedInstanceState == null) installSplashScreen() else null

        // 这里必须要设置Theme，不然下面设置splash中find content会导致theme异常
        setTheme(R.style.App_Theme_PasteMangaX)

        super.onCreate(savedInstanceState)

        splash?.let { setSplashScreenExitAnimation(it) }

        // 第一次启动初始化APP（清除数据后重新打开）则获取动态站点
        if (MangaXPreferencesConfig.mAppFirstInit) {
            MangaXPreferencesConfig.saveAppFirstInit(false)
            mVm.input(AppIntent.GetKeyAs(AppIntent.GetDynamicSiteA(""), AppIntent.GetCopyHeaderA(""), AppIntent.GetHotHeaderA("")))
        } else if(MangaXPreferencesConfig.mDynamicSite) {
            mVm.input(AppIntent.GetKeyAs(AppIntent.GetDynamicSiteA(""), AppIntent.GetCopyHeaderA(""), AppIntent.GetHotHeaderA("")))
        } else {
            mVm.input(AppIntent.GetKeyAs(AppIntent.GetCopyHeaderA(""), AppIntent.GetHotHeaderA("")))
        }

        window.apply { WindowCompat.getInsetsController(this, this.decorView).isAppearanceLightStatusBars = (!MangaXThemeExt.isDarkMode()) }
    }

    /** 初始化视图 */
    override fun initView(savedInstanceState: Bundle?) {

        // 沉浸式Edge To Edge
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (savedInstanceState == null) {
            val navHostFragment = NavHostFragment.create(R.navigation.app_nav_main_activity)
            supportFragmentManager.beginTransaction()
                .replace(mangaR.id.app_main_activity_fcv, navHostFragment)
                .setPrimaryNavigationFragment(navHostFragment)
                .commit()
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
                    MangaXEvent.UPDATE_ROUTE -> { mVm.loadHeader() }
                    MangaXEvent.UPDATE_SITE -> { mVm.loadHeader() }
                }
            }
        }

        mVm.onOutput { intent ->
            when(intent) {
                is AppIntent.GetKeyAs -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            intent.nextIntent.forEach { mVm.input(AppIntent.GetKeyB(it)) }
                        }
                        .doOnSuccess {
                            val response = intent.resp ?: return@doOnSuccess
                            val key = response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }
                            intent.nextIntent.forEach {
                                when(it) {
                                    is AppIntent.GetDynamicSiteA -> { mVm.input(it.copy(key)) }
                                    is AppIntent.GetCopyHeaderA -> { mVm.input(it.copy(key)) }
                                    is AppIntent.GetCopyHeaderB -> { mVm.input(it.copy(key)) }
                                    is AppIntent.GetHotHeaderA -> { mVm.input(it.copy(key)) }
                                    is AppIntent.GetHotHeaderB -> { mVm.input(it.copy(key)) }
                                }
                            }
                        }
                }
                is AppIntent.GetKeyA -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            mVm.input(AppIntent.GetKeyB(intent.nextIntent))
                        }
                        .doOnSuccess {
                            val response = intent.resp ?: return@doOnSuccess
                            when(val nextIntent = intent.nextIntent) {
                                is AppIntent.GetNoticeA -> {
                                    if (mNoticeBinding == null) return@doOnSuccess
                                    mVm.input(nextIntent.copy((response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } })))
                                }
                                is AppIntent.GetDynamicSiteA -> {
                                    mVm.input(nextIntent.copy((response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } })))
                                }
                                is AppIntent.GetCopyHeaderA -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                                is AppIntent.GetCopyHeaderB -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                            }
                        }
                }
                is AppIntent.GetKeyB -> {
                    intent.mViewState
                        .doOnError { _, _ -> mNoticeBinding?.initFailureView() }
                        .doOnSuccess {
                            val response = intent.resp ?: return@doOnSuccess
                            when(val nextIntent = intent.nextIntent) {
                                is AppIntent.GetNoticeA -> {
                                    if (mNoticeBinding == null) return@doOnSuccess
                                    mVm.input(nextIntent.copy(key = (response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } })))
                                }
                                is AppIntent.GetDynamicSiteA -> {
                                    mVm.input(nextIntent.copy(key = (response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } })))
                                }
                                is AppIntent.GetCopyHeaderA -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                                is AppIntent.GetCopyHeaderB -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                                is AppIntent.GetHotHeaderA -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                                is AppIntent.GetHotHeaderB -> {
                                    mVm.input(nextIntent.copy(response.string().base64DecodeToString().apply { ifEmpty { return@doOnSuccess } }))
                                }
                            }
                        }
                }
                is AppIntent.GetNoticeA -> {
                    intent.mViewState
                        .doOnError { _, _ -> mVm.input(AppIntent.GetNoticeB(intent.key)) }
                        .doOnSuccess {
                            mNoticeBinding?.let { binding ->
                                lifecycleScope.initContent(binding, intent.resp ?: return@doOnSuccess, true)
                            }
                        }
                }
                is AppIntent.GetNoticeB -> {
                    intent.mViewState
                        .doOnError { _, _ -> mNoticeBinding?.initFailureView() }
                        .doOnSuccess {
                            mNoticeBinding?.let { binding ->
                                lifecycleScope.initContent(binding, intent.resp ?: return@doOnSuccess, true)
                            }
                        }
                }
                is AppIntent.GetDynamicSiteA -> {
                    intent.mViewState
                        .doOnError { _, _ -> mVm.input(AppIntent.GetDynamicSiteB(intent.key))}
                        .doOnSuccess {
                            // Guarded: the remote list may point at a host that
                            // returns HTML for /api/v3. See MangaXStrings.URL.
                            val decoded = Base64.decode(intent.resp!!.mSiteList!!.first()!!.mEncodeSite, Base64.DEFAULT).decodeToString()
                            MangaXStrings.URL.setCopyMangaUrl(decoded)
                        }
                }
                is AppIntent.GetDynamicSiteB -> {
                    intent.mViewState
                        .doOnSuccess {
                            val decoded = Base64.decode(intent.resp!!.mSiteList!!.first()!!.mEncodeSite, Base64.DEFAULT).decodeToString()
                            MangaXStrings.URL.setCopyMangaUrl(decoded)
                        }
                }
                is AppIntent.GetCopyHeaderA -> {
                    intent.mViewState
                        .doOnError { _, _ -> mVm.input(AppIntent.GetCopyHeaderB(intent.key) )}
                        .doOnSuccess { }
                }
                is AppIntent.GetCopyHeaderB -> {
                    intent.mViewState
                        .doOnError { _, _ -> }
                        .doOnSuccess { }
                }
                is AppIntent.GetHotHeaderA -> {
                    intent.mViewState
                        .doOnError { _, _ -> mVm.input(AppIntent.GetHotHeaderB(intent.key) )}
                        .doOnSuccess { }
                }
                is AppIntent.GetHotHeaderB -> {
                    intent.mViewState
                        .doOnError { _, _ -> }
                        .doOnSuccess { }
                }
            }
        }
    }

    private fun showNoticeDialog() {
        var pair: Pair<MainNoticeLayoutBinding, AlertDialog>? = null
        pair = showNoticeDialog(layoutInflater, false,
            dismissCallback = {
                mNoticeBinding = null
                pair?.second?.dismiss()
            },
            retry = {
                pair?.first?.initRetryView {
                    mVm.input(AppIntent.GetKeyA(AppIntent.GetNoticeA("")))
                }
            }
        )
        mNoticeBinding = pair.first
        mVm.input(AppIntent.GetKeyA(AppIntent.GetNoticeA("")))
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