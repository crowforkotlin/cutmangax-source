package com.crow.module_main.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.crow.base.tools.extensions.toJson
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.module_main.model.config.HeaderPatch
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.network.AppRepository
import com.crow.module_main.network.NoticeDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * 主模块的 ViewModel。
 *
 * 配置全部来自签名过的远程 JSON，因此这里没有"解密"步骤：验签在
 * [com.crow.mangax.config.ConfigRepository] 内部完成，拿到的就是可用对象。
 */
class MainViewModel(
    private val repository: AppRepository,
) : BaseMviViewModel<AppIntent>() {
    init {
        MangaXStrings.URL.CopyManga = MangaXPreferencesConfig.mCopyMangaSite
        MangaXStrings.URL.CopyMangaDetail = MangaXPreferencesConfig.mCopyDetailSite
        MangaXStrings.URL.HotManga = MangaXPreferencesConfig.mHotMangaSite
    }

    // 两个设置入口共用请求和结果，避免切栏或旋转时重复拉取和消费事件。
    internal val releaseHistory by lazy { ReleaseHistory(viewModelScope, repository::changelog) }

    override fun dispatcher(intent: AppIntent) {
        when (intent) {
            is AppIntent.GetUpdate -> load(intent) { intent.copy(resp = repository.update().getOrThrow()) }
            is AppIntent.GetGroup -> load(intent) { intent.copy(resp = repository.group().getOrThrow()) }
            is AppIntent.GetSite -> load(intent) { intent.copy(resp = repository.site().getOrThrow()) }
            is AppIntent.GetHeaderCopy ->
                load(intent) {
                    val patch = repository.headerCopy().getOrThrow()
                    applyCopyHeader(patch)
                    intent.copy(resp = patch)
                }
            is AppIntent.GetHeaderHot ->
                load(intent) {
                    val patch = repository.headerHot().getOrThrow()
                    applyHotHeader(patch)
                    intent.copy(resp = patch)
                }
        }
    }

    /**
     * 前台主动取一次公告。失败返回 null，调用方静默跳过。
     *
     * 走 suspend 通道而不是 [dispatcher]：调用方只需要结果，不需要多一条意图输出，
     * 也不会和手动查看流程争同一个弹窗。
     */
    suspend fun getNoticeOnce(): Notice? =
        withContext(Dispatchers.IO) {
            repository.notice().getOrNull()
        }

    /**
     * 手动查看公告时直接透传仓库结果。
     *
     * 并发合并与网络失败处理都在仓库完成，这里不再重复转换或吞错。
     */
    suspend fun noticeForDisplay(): NoticeDisplay? = repository.noticeForDisplay()

    /**
     * 把一次取数包装成 Loading → Success/Error 的意图流。
     *
     * 失败通过抛异常交给 [flowResult] 的 catch，界面据此显示错误或退回默认值；
     * 不在这里吞掉错误返回空对象，否则界面无法区分"配置为空"和"配置没取到"。
     */
    private fun load(
        intent: AppIntent,
        block: suspend () -> AppIntent,
    ) {
        val source: Flow<AppIntent> = flow { emit(block()) }.flowOn(Dispatchers.IO)
        flowResult(intent, source) { it }
    }

    /**
     * 请求头补丁的落点。
     *
     * `region` 单独处理：它是"线路"，要写进偏好设置并在下次启动时作为头部默认值。
     * 直接塞进请求头表会被随后的偏好同步覆盖，等于没生效。
     */
    private suspend fun applyCopyHeader(patch: HeaderPatch) {
        withContext(Dispatchers.Main) {
            // 走"重建 + 套用"：上一份补丁改过的键不会残留，撤销即"不再下发"。
            MangaXPreferencesConfig.applyCopyHeaderPatch(patch.remove, patch.append)
            if (MangaXPreferencesConfig.mDynamicRoute) {
                patch.region?.let { MangaXPreferencesConfig.saveCopyRoute(it) }
            }
        }
        withContext(Dispatchers.IO) { MangaXPreferencesConfig.saveCopyHeader(toJson(patch)) }
    }

    private suspend fun applyHotHeader(patch: HeaderPatch) {
        withContext(Dispatchers.Main) {
            MangaXPreferencesConfig.applyHotHeaderPatch(patch.remove, patch.append)
            patch.region?.let { MangaXPreferencesConfig.saveHotRoute(it) }
        }
        withContext(Dispatchers.IO) { MangaXPreferencesConfig.saveHotHeader(toJson(patch)) }
    }
}
