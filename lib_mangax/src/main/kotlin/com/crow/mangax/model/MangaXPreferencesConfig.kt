@file:Suppress(
    "SpellCheckingInspection",
    "unused"
)

package com.crow.mangax.model

import android.os.Build
import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.tools.extensions.MODE_COPY
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* @formatter:off */

private const val APP_THEME = "A-THEME"
private const val APP_UPDATE_PREFIX = "A-UP"
private const val APP_CHINESE_CONVERT = "A-CC"
private const val APP_COVER_ORIGINAL = "A-CO"
private const val APP_IMAGE_PROXY = "A-IMGP"
private const val APP_FIRST_INIT = "A-FIRST-INIT"
private const val APP_RESOLUTION = "A-RESOLUTION"
private const val APP_API_PROXY = "A-AP"
private const val APP_API_PROXY_KEY = "A-AP-KEY"
private const val APP_NOTICE_VERSION = "A-NV"
private const val APP_SKIP_UPDATE_VERSION = "A-SKIP-UV"
private const val APP_HOT_ACCURATE_DISPLAY = "A-HAD"
private const val APP_HOT_SITE = "A-HOT-SITE"
private const val APP_HOT_TOKEN = "A-HOT-TOKEN"
private const val APP_COPY_TOKEN = "A-COPY-TOKEN"
private const val APP_COPY_SITE  = "A-COPY-SITE"
private const val APP_COPY_ROUTE  = "A-COPY-ROUTE"
private const val APP_HOT_ROUTE  = "A-HOT-ROUTE"
private const val APP_COPY_DYNAMIC_ROUTE  = "A-COPY-DYNAMIC-ROUTE"
private const val APP_COPY_DYNAMIC_SITE  = "A-COPY-DYNAMIC-SITE"
private const val APP_COPY_NAME  = "A-COPY-NAME"
private const val APP_DEVELOPER_MODE  = "A-DEVELOPER-MODE"
private const val APP_MODE  = "A-APP-MODE"
private const val APP_COPY_HEADER  = "A-COPY-HEADER"
private const val APP_HOT_HEADER  = "A-HOT-HEADER"


object MangaXPreferencesConfig {

    /**
     * 把 token 写进请求头表。
     *
     * token 为空时必须移除该头而不是写 `Token `：空值会被服务端判为
     * `Invalid token header. No credentials provided.`，只有"不带 authorization"
     * 才是真正的游客请求。
     */
    private fun applyAuthorizationHeader(headers: MutableMap<String, String>, token: String) {
        if (token.isBlank()) headers.remove("authorization")
        else headers["authorization"] = "Token $token"
    }

    /** 黑夜模式 0 follow system 1 light  2 dark */
    val mTheme: Int get() = baseMMKV.getInt(APP_THEME, 0)
    fun saveTheme(value: Int) { baseMMKV.putInt(APP_THEME, value) }

    /** 书架更新前置 */
    val mUpdatePrefix: Boolean get() = baseMMKV.getBoolean(APP_UPDATE_PREFIX, true)
    fun saveUpdatePrefix(value: Boolean) { baseMMKV.putBoolean(APP_UPDATE_PREFIX, value) }

    /** 热度精准显示 */
    val mHotAccurateDisplay: Boolean get() = baseMMKV.getBoolean(APP_HOT_ACCURATE_DISPLAY, false)
    fun saveHotAccurateDisplay(value: Boolean) { baseMMKV.putBoolean(APP_HOT_ACCURATE_DISPLAY, value) }

    /** API代理是否启用 */
    val mApiProxyEnable: Boolean get() = baseMMKV.getBoolean(APP_API_PROXY, false)
    fun saveApiProxyEnable(value: Boolean) { baseMMKV.putBoolean(APP_API_PROXY, value) }

    /** 图床代理是否启用 */
    val mApiImageProxyEnable: Boolean get() = baseMMKV.getBoolean(APP_IMAGE_PROXY, false)
    fun saveApiImageProxyEnable(value: Boolean) { baseMMKV.putBoolean(APP_IMAGE_PROXY, value) }

    /** 是否是第一次初始化 */
    val mAppFirstInit: Boolean get() = baseMMKV.getBoolean(APP_FIRST_INIT, true)
    fun saveAppFirstInit(value: Boolean) { baseMMKV.putBoolean(APP_FIRST_INIT, value) }

    /** 热辣站点 */
    val mHotMangaSite: String get() = baseMMKV.getString(APP_HOT_SITE, MangaXStrings.URL.HotManga) ?: MangaXStrings.URL.HotManga
    fun saveHotMangaSite(value: String) { baseMMKV.putString(APP_HOT_SITE, value) }

    /** 复制漫画站点 */
    val mCopyMangaSite: String get() = baseMMKV.getString(APP_COPY_SITE, MangaXStrings.URL.CopyManga) ?: MangaXStrings.URL.CopyManga
    fun saveCopyMangaSite(value: String) { baseMMKV.putString(APP_COPY_SITE, value) }

    val mDynamicSite: Boolean get() = baseMMKV.getBoolean(APP_COPY_DYNAMIC_SITE, true)
    fun saveDynamicSite(value: Boolean) { baseMMKV.putBoolean(APP_COPY_DYNAMIC_SITE, value) }

    val mDynamicRoute: Boolean get() = baseMMKV.getBoolean(APP_COPY_DYNAMIC_ROUTE, true)
    fun saveDynamicRoute(value: Boolean) { baseMMKV.putBoolean(APP_COPY_DYNAMIC_ROUTE, value) }

    /** 路线 "0", "1" */
    val mCopyRoute: String get() = baseMMKV.getString(APP_COPY_ROUTE, "1") ?: "1"
    fun saveCopyRoute(value: String) {
        baseMMKV.putString(APP_COPY_ROUTE, value)
        _mCopyHeader["region"] = value
    }

    val mHotRoute: String get() = baseMMKV.getString(APP_HOT_ROUTE, "1") ?: "1"
    fun saveHotRoute(value: String) {
        baseMMKV.putString(APP_HOT_ROUTE, value)
        _mHotHeader["region"] = value
    }

    /** 分辨率 800、1200、1500 */
    var mResolution = 1500
        private set
    fun saveResolution(value: Int) {
        baseMMKV.putInt(APP_RESOLUTION, value)
        mResolution = value
    }

    /** 简繁体转换 */
    var mChineseConvert: Boolean = true
        private set
    fun saveChineseConvert(value: Boolean) {
        baseMMKV.putBoolean(APP_CHINESE_CONVERT, value)
        mChineseConvert = value
    }

    /** 封面原图 */
    var mCoverOriginal: Boolean = false
        private set
    fun saveCoverOriginal(value: Boolean) {
        baseMMKV.putBoolean(APP_COVER_ORIGINAL, value)
        mCoverOriginal = value
    }

    /** API密钥 */
    var mApiSecret: String? = null
        private set
    fun saveApiSecret(value: String?) {
        baseMMKV.putString(APP_API_PROXY_KEY, value)
        mApiSecret = value
    }

    /** 通知版本 */
    val mNoticeVersion: Long get() = baseMMKV.getLong(APP_NOTICE_VERSION, 0)
    fun saveNoticeVersion(value: Long) { baseMMKV.putLong(APP_NOTICE_VERSION, value) }

    /**
     * 用户点过"暂不更新"的版本号，0 表示没有跳过任何版本。
     *
     * 只记录版本号而不是"永久不再提示"：远端下发更大的 versionCode 时比较自然失效，
     * 新版本该弹还是要弹，否则用户一旦点过暂不更新就再也收不到任何升级提示。
     */
    val mSkipUpdateVersion: Int get() = baseMMKV.getInt(APP_SKIP_UPDATE_VERSION, 0)
    fun saveSkipUpdateVersion(value: Int) { baseMMKV.putInt(APP_SKIP_UPDATE_VERSION, value) }

    /** APP 模式 -> 热辣、拷贝 */
    val mAppMode: Int get() = baseMMKV.getInt(APP_MODE, MODE_COPY)
    fun saveAppMode(value: Int) { baseMMKV.putInt(APP_MODE, value) }

    /** CopyToken */
    var mCopyToken: String = ""
        private set
    fun saveCopyToken(value: String) {
        baseMMKV.putString(APP_COPY_TOKEN, value)
        mCopyToken = value
        applyAuthorizationHeader(_mCopyHeader, value)
    }

    /** CopyName */
    var mCopyName: String = ""
        private set
    fun saveCopyName(value: String) {
        baseMMKV.putString(APP_COPY_NAME, value)
        mCopyName = value
    }

    /** HotToken */
    var mHotToken: String =  ""
        private set
    fun saveHotToken(value: String) {
        baseMMKV.putString(APP_HOT_TOKEN, value)
        mHotToken = value
        applyAuthorizationHeader(_mHotHeader, value)
    }

    private val _mCopyHeader by lazy {
        // 服务端逐字段实测的结论：source=copyApp 与 dt=<yyyy.MM.dd> 任一出现，
        // 所有端点都会返回 {"code":"error"}，因此不再发送。
        // 其余字段都以 /api/v3/h5/homeIndex2 单独验证过。
        mutableMapOf<String, String>(
            "user-agent" to com.crow.mangax.tools.digest.CopyMangaSigner.SAFARI_UA,
            "platform" to "1",
            "region" to mCopyRoute,
            "webp" to "1",
            "referer" to "com.copymanga.app-2.5.0",
            "version" to com.crow.mangax.tools.digest.CopyMangaSigner.CLIENT_VERSION,
            "accept" to "*/*",
            "deviceinfo" to "${Build.MODEL} ${Build.DEVICE}",
            "device" to Build.ID,
            "umstring" to "b4c89ca4104ea9a97750314d791520ac",
            "pseudoid" to "eQcnVQUDUW08t8iH",
//            "X-Forwarded-For" to "127.0.0.1",
            MangaXStrings.PMXAPI to "1"
        )
    }
    val mCopyHeader : Map<String, String> get() = _mCopyHeader

    fun updateCopyHeader(update: MutableMap<String, String>.() -> Unit) { update(_mCopyHeader) }
    fun saveCopyHeader(value: String) { baseMMKV.putString(APP_COPY_HEADER, value) }
    fun readCopyHeader() : String { return baseMMKV.getString(APP_COPY_HEADER, "") ?: "" }

    fun updateHotHeader(update: MutableMap<String, String>.() -> Unit) { update(_mHotHeader) }
    fun saveHotHeader(value: String) { baseMMKV.putString(APP_HOT_HEADER, value) }
    fun readHotHeader() : String { return baseMMKV.getString(APP_HOT_HEADER, "") ?: "" }

    private val _mHotHeader by lazy {
        mutableMapOf(
            "user-agent" to "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/${Build.ID}; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/69.0.3497.100 Mobile Safari/537.36",
            // platform=3 会被番剧后端整体拒绝：/api/v3/cartoons 与 /api/v3/system/network2
            // 一律返回裸 {"error"}，表现是番剧页永远显示加载失败。实测同一请求换成
            // platform=1 或 2 均返回 code=200，与逆向包 02 文档「platform 是接口白名单，
            // 3 只对部分接口放行」一致。这里取 1（全部接口放行）。
            "platform" to "1",
            "authorization" to "Token $mHotToken",
            "webp" to "0",
            "version" to "2024.04.28",
            "Accept-Language" to Locale.getDefault().toString(),
            "region" to mHotRoute,
            MangaXStrings.PMXAPI to "2"
        )
    }
    val mHotHeader: Map<String, String> get() = _mHotHeader

    /** Developer mode */
    var mDeveloperModeEnable: Boolean = false
        private set
    fun saveDeveloperMode(value: Boolean) {
        baseMMKV.putBoolean(APP_DEVELOPER_MODE, value)
        mDeveloperModeEnable = value
        if (value) {
            _mCopyHeader["X-Forwarded-For"] = "127.0.0.1"
        } else {
            _mCopyHeader.remove("X-Forwarded-For")
        }
    }

    fun sync() {
        mChineseConvert = baseMMKV.getBoolean(APP_CHINESE_CONVERT, true)
        mResolution = baseMMKV.getInt(APP_RESOLUTION, 1500)
        mApiSecret = baseMMKV.getString(APP_API_PROXY_KEY, null)
        mCoverOriginal = baseMMKV.getBoolean(APP_COVER_ORIGINAL, false)
        mCopyToken = baseMMKV.getString(APP_COPY_TOKEN, "") ?: ""
        mHotToken = baseMMKV.getString(APP_HOT_TOKEN, "") ?: ""
        mCopyName = baseMMKV.getString(APP_COPY_NAME, "") ?: ""
        mDeveloperModeEnable = baseMMKV.getBoolean(APP_DEVELOPER_MODE, false)
        // 默认头表可能已创建，这里把已恢复的 token 写回去；
        // token 为空时不放该头，避免发出 "Token " 被服务端判为非法凭证。
        applyAuthorizationHeader(_mCopyHeader, mCopyToken)
        applyAuthorizationHeader(_mHotHeader, mHotToken)
        if (mDeveloperModeEnable) {
            _mCopyHeader["X-Forwarded-For"] = "127.0.0.1"
        } else {
            _mCopyHeader.remove("X-Forwarded-For")
        }
    }
}
