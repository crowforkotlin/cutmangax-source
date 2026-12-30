package com.crow.cutmangax

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.appcompat.app.AppCompatDelegate
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transitionFactory
import coil3.transition.CrossfadeTransition
import com.crow.base.application.BaseApp
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.view.BaseViewTypefaceHook
import com.crow.cutmangax.model.di.factoryModule
import com.crow.cutmangax.model.di.networkModule
import com.crow.cutmangax.model.di.servicesModule
import com.crow.cutmangax.model.di.viewModelModule
import com.crow.cutmangax.model.integrity.AppIntegrity
import com.crow.cutmangax.model.theme.MangaXThemeOverlay
import com.crow.cutmangax.services.MainService
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.font.MangaXFontRepository
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.ImageCacheCleanup
import com.crow.mangax.tools.ImageMemoryBudget
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXThemeHost
import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.helper.BookDownloadRunner
import com.crow.module_main.model.config.HeaderPatch
import com.crow.module_main.ui.view.cleanupInstalledUpdateCache
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class MainApplication :
    BaseApp(),
    SingletonImageLoader.Factory {
    companion object {
        private var mConfigJob: Job? = null
    }

    private val mServiceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName?,
                service: IBinder?,
            ) { }

            override fun onServiceDisconnected(name: ComponentName?) { }
        }

    @SuppressLint("RestrictedApi")
    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()

        // 先拒绝重签包，避免初始化服务、网络或由异常处理器重新启动崩溃页面。
        //
        // 刻意在 MainExceptionHandler.initialize() 之前抛，且**不给出任何用户可见提示**：
        // 1. 提示等于告诉篡改者"这里有一道校验"，省去他自己定位的成本；
        // 2. 注册处理器后抛，堆栈会带着 AppIntegrity.verify 进入崩溃页面，直接暴露检测点；
        // 3. 正常用户不会走到这里——能触发的只有改包重签的人，以及 keystore 配置错误的
        //    开发者，而后者在构建阶段就会因为读不到证书而失败。
        // 所以这里保持无声退出，不要改成弹窗或写日志到可见位置。
        if (!AppIntegrity.verify(this)) {
            throw SecurityException("应用签名校验失败，拒绝运行")
        }

        // mmkv store
        MMKV.initialize(this)

        // mmkv store sync data
        MangaXPreferencesConfig.sync()

        // 字体清单的缓存在偏好里；先恢复再刷新状态，避免首屏用内置兜底闪一下。
        // 远程同步放在下面的配置协程里，网络失败只影响列表是否更新，不挡启动。
        MangaXFontCatalog.restoreCached()
        MangaXFontRepository.refresh(this)

        // View 侧的字体覆盖：LayoutInflater 只在构造控件时生效，所以要把"当前字体"挂到
        // lib_base 的钩子上（lib_base 不能依赖 lib_mangax，只能由这边反向注册）。
        BaseViewTypefaceHook.provider = { context, weight -> MangaXFontProvider.typeface(context, weight) }

        // XML 主题的预设样式表在 :app，而需要跟随主题的控件在 :module_book（阅读器）。
        // 同样只能反向注册：module_book 调 MangaXThemeHost.applyTo，解析器由这里注入。
        MangaXThemeHost.install { context -> MangaXThemeOverlay.resolveTheme(context) }

        // init global exception handler
        MainExceptionHandler.initialize(applicationContext)

        // init koin
        // 必须早于 bindService：MainService 在 ON_CREATE 里用 get<AppRepository>() 取依赖，
        // 服务由 BIND_AUTO_CREATE 绑定后会在主线程同步走完 onCreate，而这段配置协程跑在
        // Dispatchers.IO 上，二者没有顺序保证。Koin 未就绪时 get() 抛 KoinAppAlreadyStarted
        // 之外的异常会让服务静默失活，公告与更新检查随之停摆。这里改成先建容器再起协程。
        startKoin {
            androidContext(this@MainApplication)
            modules(
                listOf(
                    networkModule,
                    servicesModule,
                    factoryModule,
                    viewModelModule,
                ),
            )
        }

        // init config job
        mConfigJob =
            CoroutineScope(
                SupervisorJob() + Dispatchers.IO +
                    CoroutineExceptionHandler { _, e ->
                        android.util.Log.e("Startup", "初始化失败", e)
                    },
            ).launch {
                suspend fun step(block: suspend () -> Unit) {
                    try {
                        block()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("Startup", "跳过失败的初始化步骤", e)
                    }
                }
                step { MangaXChineseConverter.initialize(this, applicationContext) }
                step { bindService(Intent(this@MainApplication, MainService::class.java), mServiceConnection, Context.BIND_AUTO_CREATE) }
                // 已安装版本的更新缓存清理放入子协程，验包不阻塞后续首页配置恢复；
                // 取消仍随当前初始化协程继承，不额外创建 scope。
                launch {
                    step { applicationContext.cleanupInstalledUpdateCache() }
                }
                // 图片磁盘缓存仅冷启动检查一次；策略内部在未开启时不初始化加载器或读取磁盘缓存。
                launch {
                    step { ImageCacheCleanup.onColdStart(applicationContext) }
                }

                // 上次成功下发的补丁会在启动时重放一次：远程配置要等网络，而首页请求更早，
                // 不重放会让冷启动的第一个请求用旧的默认头。
                //
                // 两份补丁各自独立处理：某一侧为空/malformed 不能让另一侧也被跳过
                // （番剧页与漫画页面包的是不同的后端，一个坏掉不该连累另一个）。
                val copyHeader =
                    runCatching {
                        toTypeEntity<HeaderPatch>(MangaXPreferencesConfig.readCopyHeader())
                    }.getOrNull()
                val hotHeader =
                    runCatching {
                        toTypeEntity<HeaderPatch>(MangaXPreferencesConfig.readHotHeader())
                    }.getOrNull()
                step {
                    withContext(Dispatchers.Main) {
                        copyHeader?.let { patch ->
                            MangaXPreferencesConfig.applyCopyHeaderPatch(patch.remove, patch.append)
                            if (MangaXPreferencesConfig.mDynamicRoute) {
                                patch.region?.let { MangaXPreferencesConfig.saveCopyRoute(it) }
                            }
                        }
                        hotHeader?.let { patch ->
                            MangaXPreferencesConfig.applyHotHeaderPatch(patch.remove, patch.append)
                            patch.region?.let { MangaXPreferencesConfig.saveHotRoute(it) }
                        }
                    }
                }

                // 请求头补丁重放完成后恢复上次进程遗留的下载队列，确保自动续传走最新请求头与路由。
                step { BookDownloadRunner.install(applicationContext, get<BookRepository>()) }

                // 字体清单放最后：验签通过才覆盖缓存，失败继续用上次的缓存或内置兜底。
                // 即使这里出现意外异常，也不会挡住上面的补丁重放。
                step { MangaXFontRepository.syncManifest(applicationContext) }
            }

        // apply theme
        when (MangaXPreferencesConfig.mTheme) {
            MangaXThemeExt.SYSTEM -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            MangaXThemeExt.LIGHT -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            MangaXThemeExt.DARK -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader
            .Builder(context)
            .allowHardware(true)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = get<OkHttpClient>(),
                    ),
                )
            }.memoryCache {
                coil3.memory.MemoryCache
                    .Builder()
                    .maxSizeBytes(
                        ImageMemoryBudget.memoryCacheBytes(ImageMemoryBudget.readProfile(context)),
                    ).build()
            }.memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .transitionFactory(CrossfadeTransition.Factory(200, true))
            .eventListener(
                object : EventListener() {
                    override fun onSuccess(
                        request: ImageRequest,
                        result: SuccessResult,
                    ) {
                        super.onSuccess(request, result)
                        MangaXProgressFactory.getProgressFactory(request.data.toString())?.apply {
                            removeProgressListener()
                            remove()
                        }
                    }

                    override fun onError(
                        request: ImageRequest,
                        result: ErrorResult,
                    ) {
                        super.onError(request, result)
                        MangaXProgressFactory.getProgressFactory(request.data.toString())?.apply {
                            removeProgressListener()
                            remove()
                        }
                    }
                },
            ).build()

    override fun onTerminate() {
        super.onTerminate()
        unbindService(mServiceConnection)
        stopService(Intent(this, MainService::class.java))
        mConfigJob?.cancel()
        mConfigJob = null
        MangaXChineseConverter.cancel()
    }
}
