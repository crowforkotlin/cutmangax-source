package com.crow.pastemanga

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.appcompat.app.AppCompatDelegate
import androidx.multidex.MultiDex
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
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.base64EncodeToString
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.digest.Digest
import com.crow.mangax.tools.digest.getCrc
import com.crow.mangax.tools.digest.getSignatureHashCode
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_main.model.resp.MainHeaderResp
import com.crow.pastemanga.model.di.factoryModule
import com.crow.pastemanga.model.di.networkModule
import com.crow.pastemanga.model.di.servicesModule
import com.crow.pastemanga.model.di.viewModelModule
import com.crow.pastemanga.services.MainService
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import kotlin.time.measureTime


/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: app/src/main/java/com/crow/interview
 * @Time: 2022/12/29 21:44
 * @Author: CrowForKotlin
 * @Description: MyApplication
 * @formatter:on
 **************************/
class MainApplication : BaseApp(), SingletonImageLoader.Factory {

    companion object {
        private var mConfigJob: Job? = null
    }

    private val mServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) { }
        override fun onServiceDisconnected(name: ComponentName?) { }
    }

    @SuppressLint("RestrictedApi")
    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()

//        getCrc().run { "Crc is : $this \t Base64 is : ${this.toString().base64EncodeToString()}" }.log()
//        getSignatureHashCode().run { "Signature hash code is : $this \t Base64 is : ${this.toString().base64EncodeToString()}" }.log()

        // mmkv store
        MMKV.initialize(this)

        // mmkv store sync data
        MangaXPreferencesConfig.sync()

        // init global exception handler
        MainExceptionHandler.initialize(applicationContext)

        // init config job
        mConfigJob = GlobalScope.launch(Dispatchers.IO) {
            Digest.initialize(this)
            MangaXChineseConverter.initialize(this, applicationContext)
            bindService(Intent(this@MainApplication, MainService::class.java), mServiceConnection, Context.BIND_AUTO_CREATE)

            val copyHeader = runCatching { toTypeEntity<MainHeaderResp>(MangaXPreferencesConfig.readCopyHeader().ifEmpty { return@launch }) }.getOrNull() ?: return@launch
            val hotHeader = runCatching { toTypeEntity<MainHeaderResp>(MangaXPreferencesConfig.readHotHeader().ifEmpty { return@launch }) }.getOrNull() ?: return@launch
            val region = "cmVnaW9u".base64DecodeToString()
            withContext(Dispatchers.Main) {
                MangaXPreferencesConfig.updateCopyHeader {
                    val isDynamicRoute = MangaXPreferencesConfig.mDynamicRoute
                    copyHeader.mRemoveKey.forEach { key -> remove(key) }
                    copyHeader.mAppendKey.entries.forEach { entry ->
                        if (entry.key == region) {
                            if (isDynamicRoute) { MangaXPreferencesConfig.saveCopyRoute(entry.value) }
                        } else {
                            set(entry.key, entry.value)
                        }
                    }
                }
                MangaXPreferencesConfig.updateHotHeader {
                    hotHeader.mRemoveKey.forEach { key -> remove(key) }
                    hotHeader.mAppendKey.entries.forEach { entry ->
                        if (entry.key == region) {
                            MangaXPreferencesConfig.saveCopyRoute(entry.value)
                        } else {
                            set(entry.key, entry.value)
                        }
                    }
                }
            }
        }

        // apply theme
        when(MangaXPreferencesConfig.mTheme) {
            MangaXThemeExt.SYSTEM -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            MangaXThemeExt.LIGHT -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            MangaXThemeExt.DARK -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }

        // init koin
        startKoin {
            androidContext(this@MainApplication)
            modules(
                listOf(
                    networkModule,
                    servicesModule,
                    factoryModule,
                    viewModelModule,
                )
            )
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .allowHardware(false)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = get<OkHttpClient>()
                    )
                )
            }
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .transitionFactory(CrossfadeTransition.Factory(200, true))
            .eventListener(object : EventListener() {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    super.onSuccess(request, result)
                    MangaXProgressFactory.getProgressFactory(request.data.toString())?.apply {
                        removeProgressListener()
                        remove()
                    }
                }

                override fun onError(request: ImageRequest, result: ErrorResult) {
                    super.onError(request, result)
                    MangaXProgressFactory.getProgressFactory(request.data.toString())?.apply {
                        removeProgressListener()
                        remove()
                    }
                }
            })
            .build()
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        MultiDex.install(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        unbindService(mServiceConnection)
        stopService(Intent(this, MainService::class.java))
        mConfigJob?.cancel()
        mConfigJob = null
        MangaXChineseConverter.cancel()
    }
}


fun main() {
    fun isPrime(num: Int): Boolean {
        if (num <= 1) {
            return false
        }
        for (i in 2 until num) {
            if (num % i == 0) {
                return false
            }
        }
        return true
    }
    fun finLargestPrime(num: Int): Int {
        if (num <= 1) {
            return num
        }
        for (i in num downTo 2) {
            if (isPrime(i)) {
                return i
            }
        }
        return -1
    }
    (1000 downTo 1).forEach {
        println("$it \t ${finLargestPrime(it)}")
    }


    fun findLastMemberId(n: Int, m: Int): Int {
        var f = 0
        for (i in 2..n) {
            f = (f + m) % i
        }
        return f + 1
    }
    println(findLastMemberId(2, 3))
}