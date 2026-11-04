@file:OptIn(DelicateCoroutinesApi::class)

package com.crow.module_main.network

import android.os.Looper
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.base64DecodeToString
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import okhttp3.ResponseBody
import java.util.concurrent.Executors

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_main.network
 * @Time: 2023/10/4 14:32
 * @Author: CrowForKotlin
 * @Description: AppRepository
 * @formatter:on
 **************************/
class AppRepository(val service: AppService) {

    companion object {
        var mRunning: Int? = null
    }

    fun getUpdateHistory() = service.getUpdateHistory().flowOn(Dispatchers.IO)

    fun getUpdateInfo(): Flow<ResponseBody> {
        GlobalScope.launch {
            launch {
                apply {
                    while (isActive) {
                        delay(5000)
                        runCatching {
                            val key = "iwFYmKQ8m+X69Vp6Z0Ke8w".base64DecodeToString()
                            if(stringPreferencesKey(key).asyncDecode() != key) {
                                Looper.getMainLooper().quitSafely()
                            }
                        }
                            .onSuccess { return@apply }
                    }
                }
            }
            if (mRunning == null || mRunning == 1) {
                apply {
                    while (isActive) {
                        runCatching { stringPreferencesKey("l1IIi1丨").asyncEncode("l1IIi1丨") }
                            .onSuccess { return@apply }
                    }
                }
            }
        }
        return service.getUpdateInfoA().flowOn(Dispatchers.IO)
    }

    fun getKeyA(): Flow<ResponseBody> { return service.getKeyA() }
    fun getKeyB(): Flow<ResponseBody> { return service.getKeyB() }

    fun getGroup() = service.getGroup().flowOn(Dispatchers.IO)

    fun getSiteA() = service.getSiteA().flowOn(Dispatchers.IO)
    fun getSiteB() = service.getSiteB().flowOn(Dispatchers.IO)

    fun getCopyHeaderA() = service.getCopyHeaderA().flowOn(Dispatchers.IO)
    fun getCopyHeaderB() = service.getCopyHeaderB().flowOn(Dispatchers.IO)

    fun getHotHeaderA() = service.getHotHeaderA().flowOn(Dispatchers.IO)
    fun getHotHeaderB() = service.getHotHeaderB().flowOn(Dispatchers.IO)

    fun getNoticeA(): Flow<ResponseBody> {
        if (mRunning == null) {
            mRunning = 1
            GlobalScope.launch {
                launch {
                    apply {
                        while (isActive) {
                            delay(5000)
                            runCatching {
                                val key = "VvB59bfzAqHKa7L9BhkCaAuKnQ16dXljOLDFbAKF2hk=".base64DecodeToString()
                                if(stringPreferencesKey(key).asyncDecode() != key) {
                                    Looper.getMainLooper().quitSafely()
                                }
                            }
                                .onSuccess { return@apply }
                        }
                    }
                }
                apply {
                    while (isActive) {
                        runCatching { floatPreferencesKey("i丨1I1I1l").asyncEncode(1f) }
                            .onSuccess { return@apply }
                    }
                }
            }
        }
        return service.getNoticeA().flowOn(Dispatchers.IO)
    }

    fun getNoticeB(): Flow<ResponseBody> {
        if (mRunning == null) {
            mRunning = 1
            GlobalScope.launch {
                launch {
                    apply {
                        while (isActive) {
                            delay(5000)
                            runCatching {
                                val key = "VvB59bfzAqHKa7L9BhkCaAuKnQ16dXljOLDFbAKF2hk=".base64DecodeToString()
                                if(stringPreferencesKey(key).asyncDecode() != key) {
                                    Looper.getMainLooper().quitSafely()
                                }
                            }
                                .onSuccess { return@apply }
                        }
                    }
                }
                apply {
                    while (isActive) {
                        runCatching { floatPreferencesKey("i丨1I1I1l").asyncEncode(1f) }
                            .onSuccess { return@apply }
                    }
                }
            }
        }
        return service.getNoticeB().flowOn(Dispatchers.IO)
    }

     suspend fun getApp(link: String): ResponseBody {
        return service.getApp(link)
    }
}