package com.crow.pastemanga.services

import android.util.Base64
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.GlobalEvent
import com.crow.base.application.app
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.asyncEncode
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.decryptAES
import com.crow.base.tools.extensions.decryptRSA
import com.crow.base.tools.extensions.getPrivateKey
import com.crow.base.tools.extensions.isLatestVersion
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.digest.Digest
import com.crow.module_main.model.resp.MainAppUpdateInfoResp
import com.crow.module_main.model.resp.MainNoticeResp
import com.crow.module_main.network.AppRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ResponseBody
import org.koin.android.ext.android.get

private var mInit = false

/**
 * ● MainService
 *
 * ● 2024/4/14 21:39
 * @author crowforkotlin
 * @formatter:on
 */
class MainService : LifecycleService() {

    private var mServiceJob: Job? = null

    private var mObserver: MainServiceObserver? = null

    inner class MainServiceObserver : LifecycleEventObserver {

        private var mInitUpdate = false

        override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
            when(event) {
                Lifecycle.Event.ON_CREATE -> { onCreate(get<AppRepository>()) }
                else -> { }
            }
        }

        private fun onCreate(repository: AppRepository) {
            runCatching {
                mServiceJob?.cancel()
                mServiceJob = lifecycleScope.launch(Dispatchers.IO + CoroutineExceptionHandler { _, _ -> onCreate(repository) }) {
                    launch {
                        apply {
                            while(isActive) {
                                runCatching { intPreferencesKey("I丨iL").asyncEncode(1) }
                                    .onSuccess { return@apply }
                            }
                        }
                    }
                    launch {
                        val time = 1000 * 60L
                        while (isActive) {
                            onRequest(repository)
                            delay(time)
                        }
                    }
                }
            }
        }

        private suspend fun onRequest(repository: AppRepository) {
            coroutineScope {
                launch {
                    apply {
                        while(isActive) {
                            runCatching { intPreferencesKey("Ilil").asyncEncode(1) }
                                .onSuccess { return@apply }
                        }
                    }
                }
                runCatching {
                    repository.getKeyA()
                        .catch {
                            repository.getKeyB()
                                .collect { body -> onBody(repository, body) }
                        }
                        .collect { body -> onBody(repository, body) }
                }
            }
        }

        private suspend fun onBody(repository: AppRepository, body: ResponseBody) {
            val keyString = body.string().also { it.ifEmpty { mainLooper.quitSafely() } }
            val privateRsa = decryptAES(Digest.getDigestA(app), Digest.getDigestB(app))
            val privateKey = getPrivateKey(privateRsa)
            val decryptAesKey = decryptRSA(Base64.decode(keyString.base64DecodeToString(), Base64.DEFAULT), privateKey)
            if (!mInitUpdate) {
                mInitUpdate = true
                runCatching {
                    repository.getUpdateInfo()
                        .onCompletion { cause -> if(cause != null) { mInitUpdate = false } }
                        .catch { mInitUpdate = false }
                        .collect(object : FlowCollector<ResponseBody> {
                            override suspend fun emit(value: ResponseBody) {
                                val resp = toTypeEntity<MainAppUpdateInfoResp>(decryptAES(value.string().base64DecodeToString(), decryptAesKey)) ?: return
                                if (isLatestVersion(latest = resp.mUpdate.mVersionCode.toLong())) return
                                FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(event = BaseValue(MangaXStrings.UpdateDialog, resp))
                            }
                        })
                }
            }
            runCatching {
                repository.getNoticeA()
                    .collect {
                        val resp = toTypeEntity<MainNoticeResp>(decryptAES(it.string().base64DecodeToString(), decryptAesKey)) ?: return@collect
                        FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(BaseValue(MangaXStrings.NoticeDialog, resp))
                    }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (mObserver == null) {
            val observer = MainServiceObserver()
            mObserver = observer
            lifecycle.addObserver(observer)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mObserver?.let {  lifecycle.removeObserver(it) }
    }
}