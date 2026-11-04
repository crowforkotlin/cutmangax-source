package com.crow.module_main.ui.viewmodel

import android.os.Looper
import android.util.Base64
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.lifecycle.viewModelScope
import com.crow.base.application.app
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.decryptAES
import com.crow.base.tools.extensions.decryptRSA
import com.crow.base.tools.extensions.getPrivateKey
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.digest.Digest
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.model.resp.MainAppUpdateInfoResp
import com.crow.module_main.model.resp.MainHeaderResp
import com.crow.module_main.model.resp.MainNoticeResp
import com.crow.module_main.model.resp.MainSiteResp
import com.crow.module_main.network.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/ui
 * @Time: 2023/3/7 23:56
 * @Author: CrowForKotlin
 * @Description: ContainerViewModel
 * @formatter:on
 **************************/
class MainViewModel(val repository: AppRepository) : BaseMviViewModel<AppIntent>() {

    init {
        MangaXStrings.URL.CopyManga = MangaXPreferencesConfig.mCopyMangaSite
        MangaXStrings.URL.HotManga = MangaXPreferencesConfig.mHotMangaSite
        viewModelScope.launch {
            launch {
                apply {
                    while(isActive) {
                        runCatching {
                            delay(5000)
                            if (intPreferencesKey("SeS4qGlM".base64DecodeToString()).asyncDecode() != 1) {
                                Looper.getMainLooper().quitSafely()
                            }
                        }
                            .onSuccess { return@apply }
                    }
                }
            }
        }
    }

    private fun getUpdateHistory(intent: AppIntent.GetUpdateHistory) {
        flowResult(intent, repository.getUpdateHistory()) { value -> intent.copy(resp = value) }
    }

    private fun getUpdateInfo(intent: AppIntent.GetUpdateInfoA) {
        flowResult(intent, repository.getUpdateInfo()) { value -> intent.copy(resp = getResult<MainAppUpdateInfoResp>(intent.key, value))}
    }

    private fun getGroup(intent: AppIntent.GetGroup) {
        flowResult(intent, repository.getGroup()) { value ->
            intent.copy(link = getStringResult(intent.key, value)) }
    }

    private fun getSiteA(intent: AppIntent.GetDynamicSiteA) {
        flowResult(intent, repository.getSiteA()) { value -> intent.copy(resp = getResult<MainSiteResp>(intent.key, value)) }
    }
    private fun getSiteB(intent: AppIntent.GetDynamicSiteB) {
        flowResult(intent, repository.getSiteB()) { value -> intent.copy(resp = getResult<MainSiteResp>(intent.key, value)) }
    }

    private fun getKeyAs(intent: AppIntent.GetKeyAs) {
        flowResult(intent, repository.getKeyA()) { value ->
            AppIntent.GetKeyAs(
                nextIntent = intent.nextIntent,
                resp = value
            )
        }
    }
    private fun getKeyA(intent: AppIntent.GetKeyA) {
        flowResult(intent, repository.getKeyA()) { value -> intent.copy(resp = value) }
    }
    private fun getKeyB(intent: AppIntent.GetKeyB) {
        flowResult(intent, repository.getKeyB()) { value -> intent.copy(resp = value) }
    }

    private fun getNoticeA(intent: AppIntent.GetNoticeA) {
        flowResult(intent, repository.getNoticeA()) { value -> intent.copy(resp = getResult<MainNoticeResp>(intent.key, value)) }
    }
    private fun getNoticeB(intent: AppIntent.GetNoticeB) {
        flowResult(intent, repository.getNoticeB()) { value -> intent.copy(resp = getResult<MainNoticeResp>(intent.key, value)) }
    }
    private fun getHotHeaderA(intent: AppIntent.GetHotHeaderA) {
        flowResult(intent, repository.getHotHeaderA()) { value -> intent.copy(resp = handleHotHeaderResponse(intent.key, value)) }
    }
    private fun getHotHeaderB(intent: AppIntent.GetHotHeaderB) {
        flowResult(intent, repository.getHotHeaderB()) { value -> intent.copy(resp = handleHotHeaderResponse(intent.key, value)) }
    }
    private fun getCopyHeaderA(intent: AppIntent.GetCopyHeaderA) {
        flowResult(intent, repository.getCopyHeaderA()) { value -> intent.copy(resp = handleCopyHeaderResponse(intent.key, value)) }
    }
    private fun getCopyHeaderB(intent: AppIntent.GetCopyHeaderB) {
        flowResult(intent, repository.getCopyHeaderB()) { value -> intent.copy(resp = handleCopyHeaderResponse(intent.key, value)) }
    }
    private suspend fun handleCopyHeaderResponse(key: String, value: ResponseBody): MainHeaderResp? {
        val response = getResult<MainHeaderResp>(key, value)
        response?.apply {
            withContext(Dispatchers.Main) {
                MangaXPreferencesConfig.updateCopyHeader {
                    val region = "cmVnaW9u".base64DecodeToString()
                    val isDynamicRoute = MangaXPreferencesConfig.mDynamicRoute
                    mRemoveKey.forEach { remove(it) }
                    mAppendKey.entries.forEach { entry ->
                        if (entry.key == region) {
                            if (isDynamicRoute) { MangaXPreferencesConfig.saveCopyRoute(entry.value) }
                        } else {
                            set(entry.key, entry.value)
                        }
                    }
                }
            }
            withContext(Dispatchers.IO) { MangaXPreferencesConfig.saveCopyHeader(toJson(this@apply)) }
        }
        return response
    }

    private suspend fun handleHotHeaderResponse(key: String, value: ResponseBody): MainHeaderResp? {
        val response = getResult<MainHeaderResp>(key, value)
        response?.apply {
            withContext(Dispatchers.Main) {
                MangaXPreferencesConfig.updateHotHeader {
                    val region = "cmVnaW9u".base64DecodeToString()
                    mRemoveKey.forEach { remove(it) }
                    mAppendKey.entries.forEach { entry ->
                        if (entry.key == region) {
                            MangaXPreferencesConfig.saveHotRoute(entry.value)
                        } else {
                            set(entry.key, entry.value)
                        }
                    }
                }
            }
            withContext(Dispatchers.IO) { MangaXPreferencesConfig.saveHotHeader(toJson(this@apply)) }
        }
        return response
    }

    private fun getAesKey(key: String): String {
        val privateRsa = decryptAES(Digest.getDigestA(app), Digest.getDigestB(app))
        val privateKey = getPrivateKey(privateRsa)
        val decryptAesKey = decryptRSA(Base64.decode(key, Base64.DEFAULT), privateKey)
        return decryptAesKey
    }
    private inline fun<reified T : Any> getResult(key: String, resp: ResponseBody) : T? {
        val decryptAesKey = getAesKey(key)
        return toTypeEntity<T>(decryptAES(resp.string().base64DecodeToString(), decryptAesKey))
    }
    private fun getStringResult(key: String, resp: ResponseBody) : String? {
        return decryptAES(resp.string().base64DecodeToString(), getAesKey(key))
    }

    override fun dispatcher(intent: AppIntent) {
        when(intent) {
            is AppIntent.GetUpdateHistory -> getUpdateHistory(intent)
            is AppIntent.GetUpdateInfoA -> getUpdateInfo(intent)
            is AppIntent.GetGroup -> getGroup(intent)
            is AppIntent.GetDynamicSiteA -> getSiteA(intent)
            is AppIntent.GetDynamicSiteB -> getSiteB(intent)
            is AppIntent.GetNoticeA -> getNoticeA(intent)
            is AppIntent.GetNoticeB -> getNoticeB(intent)
            is AppIntent.GetKeyA -> getKeyA(intent)
            is AppIntent.GetKeyAs -> getKeyAs(intent)
            is AppIntent.GetKeyB -> getKeyB(intent)
            is AppIntent.GetCopyHeaderA -> getCopyHeaderA(intent)
            is AppIntent.GetCopyHeaderB -> getCopyHeaderB(intent)
            is AppIntent.GetHotHeaderA -> getHotHeaderA(intent)
            is AppIntent.GetHotHeaderB -> getHotHeaderB(intent)
        }
    }

    fun loadHeader(key: String? = null) {
        if (key == null) {
            input(AppIntent.GetKeyA(AppIntent.GetCopyHeaderA("")))
        } else {
            input(AppIntent.GetCopyHeaderA(key))
        }
    }
}