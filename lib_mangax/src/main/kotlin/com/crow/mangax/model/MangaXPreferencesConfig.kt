@file:Suppress(
    "SpellCheckingInspection",
    "unused",
)

package com.crow.mangax.model

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crow.base.tools.extensions.SecretStore
import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.tools.extensions.MODE_COPY
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.normalizeWorkListMask
import com.crow.mangax.ui.compose.updateWorkListMask
import java.util.Locale

// @formatter:off

private const val APP_THEME = "A-THEME"
private const val APP_START_PAGE = "A-START-PAGE"
private const val APP_THEME_SEED = "A-THEME-SEED"
private const val APP_CUSTOM_SEED = "A-CUSTOM-SEED"
private const val APP_BLACK_BACKGROUND = "A-BLACK-BG"
private const val APP_DYNAMIC_COLOR = "A-DYNAMIC-COLOR"
private const val APP_FONT_SETTINGS = "A-FONT-SETTINGS"
private const val APP_FONT_COMIC = "A-FONT-COMIC"
private const val APP_FONT_DETAIL = "A-FONT-DETAIL"
private const val APP_FONT_FAMILY = "A-FONT-FAMILY"
private const val APP_FONT_IMPORTS = "A-FONT-IMPORTS"
private const val APP_FONT_MANIFEST = "A-FONT-MANIFEST"
private const val APP_FONT_LOCK = "A-FONT-LOCK"
private const val APP_GRID_COLUMNS = "A-GRID-COLUMNS"
private const val APP_WORK_LIST_MASK = "A-WORK-LIST-MASK"
private const val APP_POSTER_COVER = "A-POSTER-COVER"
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
private const val APP_AUTO_CHECK_UPDATE = "A-AUTO-UP"
private const val APP_IN_APP_UPDATE = "A-INAPP-UP"
private const val APP_HOT_ACCURATE_DISPLAY = "A-HAD"
private const val APP_COMIC_CHAPTER_REVERSE = "A-COMIC-CH-REV"
private const val APP_HOT_SITE = "A-HOT-SITE"
private const val APP_HOT_TOKEN = "A-HOT-TOKEN"
private const val APP_COPY_TOKEN = "A-COPY-TOKEN"
private const val APP_COPY_SITE = "A-COPY-SITE"
private const val APP_COPY_DETAIL_SITE = "A-COPY-DETAIL-SITE"
private const val APP_COPY_ROUTE = "A-COPY-ROUTE"
private const val APP_HOT_ROUTE = "A-HOT-ROUTE"
private const val APP_COPY_DYNAMIC_ROUTE = "A-COPY-DYNAMIC-ROUTE"
private const val APP_COPY_DYNAMIC_SITE = "A-COPY-DYNAMIC-SITE"
private const val APP_COPY_NAME = "A-COPY-NAME"
private const val APP_DEVELOPER_MODE = "A-DEVELOPER-MODE"
private const val APP_MODE = "A-APP-MODE"
private const val APP_COPY_HEADER = "A-COPY-HEADER"
private const val APP_HOT_HEADER = "A-HOT-HEADER"

object MangaXPreferencesConfig {
    /** 默认主题种子色，须与 Compose 侧 MangaXSeedColor(0xFF2F5BD6) 一致 */
    val DEFAULT_THEME_SEED: Int = 0xFF2F5BD6.toInt()

    /**
     * 把 token 写进请求头表。
     *
     * token 为空时必须移除该头而不是写 `Token `：空值会被服务端判为
     * `Invalid token header. No credentials provided.`，只有"不带 authorization"
     * 才是真正的游客请求。
     */
    private fun applyAuthorizationHeader(
        headers: MutableMap<String, String>,
        token: String,
    ) {
        if (token.isBlank()) {
            headers.remove("authorization")
        } else {
            headers["authorization"] = "Token $token"
        }
    }

    /** 黑夜模式 0 follow system 1 light  2 dark */
    val mTheme: Int get() = baseMMKV.getInt(APP_THEME, 0)

    fun saveTheme(value: Int) {
        baseMMKV.putInt(APP_THEME, value)
    }

    /**
     * 启动页：底部导航的下标，0 首页 / 1 漫画 / 2 书架 / 3 番剧。
     *
     * 只存下标而不是路由 id：路由 id 是编译期生成的常量，重命名或增删页面后
     * 旧值会静默指向错误页面；下标在页面顺序稳定时更可靠，越界时回退到首页。
     */
    val mStartPage: Int get() = baseMMKV.getInt(APP_START_PAGE, 0)

    fun saveStartPage(value: Int) {
        baseMMKV.putInt(APP_START_PAGE, value)
    }

    /**
     * 主题种子色（ARGB）。
     *
     * 存的是色值而不是"第几个预设"：预设增删或调序后，旧的下标会指向另一个颜色。
     */
    val mThemeSeed: Int get() = baseMMKV.getInt(APP_THEME_SEED, DEFAULT_THEME_SEED)

    fun saveThemeSeed(value: Int) {
        baseMMKV.putInt(APP_THEME_SEED, value)
        // 选了预设色系就清掉自定义色，避免两套种子互相覆盖
        saveCustomSeed(0)
    }

    /**
     * 自定义主题色（ARGB，0 表示未设置）。
     *
     * 与 [mThemeSeed] 分开存：预设色系是"从 11 档里选一个"，
     * 自定义是"任意色值"。Compose 页面可以直接用任意色值生成配色，
     * XML 页面只能在编译期资源里挑最接近的一档（由 MangaXThemeOverlay 吸附）。
     */
    val mCustomSeed: Int get() = baseMMKV.getInt(APP_CUSTOM_SEED, 0)

    fun saveCustomSeed(value: Int) {
        baseMMKV.putInt(APP_CUSTOM_SEED, value)
    }

    /** 当前实际生效的种子色：自定义优先，否则用预设 */
    val mEffectiveSeed: Int get() = mCustomSeed.takeIf { it != 0 } ?: mThemeSeed

    /** 是否正在使用自定义主题色 */
    val mUsingCustomSeed: Boolean get() = mCustomSeed != 0

    /**
     * 纯黑背景（OLED）。
     *
     * 默认关闭：纯黑在非 OLED 屏上滚动会看到拖影，省电收益也只在 OLED 上成立。
     */
    val mBlackBackground: Boolean get() = baseMMKV.getBoolean(APP_BLACK_BACKGROUND, false)

    fun saveBlackBackground(value: Boolean) {
        baseMMKV.putBoolean(APP_BLACK_BACKGROUND, value)
    }

    /**
     * 动态色彩：取系统壁纸的配色（Android 12+）。
     *
     * 与「调色板」互斥：打开后调色板选择被忽略，关掉后回到用户手选的种子色。
     */
    val mDynamicColor: Boolean get() = baseMMKV.getBoolean(APP_DYNAMIC_COLOR, false)

    fun saveDynamicColor(value: Boolean) {
        baseMMKV.putBoolean(APP_DYNAMIC_COLOR, value)
    }

    /** 界面与详情字号分别保存，旧备份沿用原字段。 */
    var mFontScaleSettings: Float = 1.15f
        private set

    fun saveFontScaleSettings(value: Float) {
        baseMMKV.putFloat(APP_FONT_SETTINGS, value)
        mFontScaleSettings = value
    }

    var mFontScaleInterface: Float by mutableFloatStateOf(1f)
        private set

    fun saveFontScaleInterface(value: Float) {
        baseMMKV.putFloat(APP_FONT_COMIC, value)
        mFontScaleInterface = value
    }

    var mFontScaleDetail: Float by mutableFloatStateOf(1f)
        private set

    fun saveFontScaleDetail(value: Float) {
        baseMMKV.putFloat(APP_FONT_DETAIL, value)
        mFontScaleDetail = value
    }

    /**
     * 当前选中的字体 id，取值见 MangaXFontCatalog。
     *
     * 与上面三个字号倍率分开存：那三项决定"字多大"，这一项决定"什么字体"。
     * 共用一个 key 会让切字体顺带把用户调好的字号抹掉。
     */
    var mFontFamilyId: String = MangaXFontCatalog.SYSTEM_ID
        private set

    fun saveFontFamilyId(value: String) {
        baseMMKV.putString(APP_FONT_FAMILY, value)
        mFontFamilyId = value
    }

    /**
     * 用户自己导入的字体清单，一段 JSON，见 MangaXFontImports。
     *
     * 与 [mFontFamilyId] 分开存：这一项是"本机有哪些导入字体"，那一项是"现在用哪一款"；
     * 删掉导入记录时要不要换字体，由 MangaXFontRepository.remove 判断，不在这里隐式决定。
     */
    var mFontImports: String = ""
        private set

    fun saveFontImports(value: String) {
        baseMMKV.putString(APP_FONT_IMPORTS, value)
        mFontImports = value
    }

    /**
     * 最近一份验签通过的远程字体清单原文。
     *
     * 存原文而不是解析后的模型：解析规则可能随版本收紧，原文可以在下次启动时
     * 用新规则重放；存模型反而会在升级后留下一份旧结构的数据。体积上限由
     * `MangaXFontManifest.MAX_BYTES` 控制，正常只有几 KB。
     */
    var mFontManifest: String = ""
        private set

    fun saveFontManifest(value: String) {
        baseMMKV.putString(APP_FONT_MANIFEST, value)
        mFontManifest = value
    }

    /**
     * 与 [mFontManifest] 同一次发布下发的哈希清单原文。
     *
     * 两份文件必须成对缓存：只用其中一份会得到「有配置没哈希」或「有哈希没配置」，
     * 解析阶段都会整份拒绝，表现成字体列表退回内置。
     */
    var mFontLock: String = ""
        private set

    fun saveFontLock(value: String) {
        baseMMKV.putString(APP_FONT_LOCK, value)
        mFontLock = value
    }

    /**
     * 漫画列表每行列数：0 表示按屏幕宽度自适应，其余为固定列数。
     * 用 Compose 状态保存，在两层常驻壳里改完列数返回一级列表可即时重组生效。
     */
    var mGridColumns: Int by mutableIntStateOf(baseMMKV.getInt(APP_GRID_COLUMNS, 0))
        private set

    fun saveGridColumns(value: Int) {
        baseMMKV.putInt(APP_GRID_COLUMNS, value)
        mGridColumns = value
    }

    /** 位值表示对应页面组使用列表，默认零保留所有页面的网格。 */
    var mWorkListMask: Int by mutableIntStateOf(normalizeWorkListMask(baseMMKV.getInt(APP_WORK_LIST_MASK, 0)))
        private set

    fun saveWorkListMask(mask: Int) {
        val normalized = normalizeWorkListMask(mask)
        baseMMKV.putInt(APP_WORK_LIST_MASK, normalized)
        mWorkListMask = normalized
    }

    fun saveWorkGrid(
        view: WorkView,
        grid: Boolean,
    ) {
        saveWorkListMask(updateWorkListMask(mWorkListMask, view, grid))
    }

    /** 封面样式使用可观察状态，使已打开的网格立即更新。 */
    var mPosterCover: Boolean by mutableStateOf(baseMMKV.getBoolean(APP_POSTER_COVER, true))
        private set

    fun savePosterCover(value: Boolean) {
        baseMMKV.putBoolean(APP_POSTER_COVER, value)
        mPosterCover = value
    }

    /** 书架更新前置 */
    val mUpdatePrefix: Boolean get() = baseMMKV.getBoolean(APP_UPDATE_PREFIX, true)

    fun saveUpdatePrefix(value: Boolean) {
        baseMMKV.putBoolean(APP_UPDATE_PREFIX, value)
    }

    /** 热度精准显示 */
    val mHotAccurateDisplay: Boolean get() = baseMMKV.getBoolean(APP_HOT_ACCURATE_DISPLAY, false)

    fun saveHotAccurateDisplay(value: Boolean) {
        baseMMKV.putBoolean(APP_HOT_ACCURATE_DISPLAY, value)
    }

    /** 漫画详情页章节列表是否默认倒序（最新章节排在最前） */
    var mComicChapterReverse: Boolean = false
        private set

    fun saveComicChapterReverse(value: Boolean) {
        baseMMKV.putBoolean(APP_COMIC_CHAPTER_REVERSE, value)
        mComicChapterReverse = value
    }

    /** API代理是否启用 */
    val mApiProxyEnable: Boolean get() = baseMMKV.getBoolean(APP_API_PROXY, false)

    fun saveApiProxyEnable(value: Boolean) {
        baseMMKV.putBoolean(APP_API_PROXY, value)
    }

    /** 图床代理是否启用 */
    val mApiImageProxyEnable: Boolean get() = baseMMKV.getBoolean(APP_IMAGE_PROXY, false)

    fun saveApiImageProxyEnable(value: Boolean) {
        baseMMKV.putBoolean(APP_IMAGE_PROXY, value)
    }

    /** 是否是第一次初始化 */
    val mAppFirstInit: Boolean get() = baseMMKV.getBoolean(APP_FIRST_INIT, true)

    fun saveAppFirstInit(value: Boolean) {
        baseMMKV.putBoolean(APP_FIRST_INIT, value)
    }

    /** 热辣站点 */
    val mHotMangaSite: String get() = baseMMKV.getString(APP_HOT_SITE, MangaXStrings.URL.HotManga) ?: MangaXStrings.URL.HotManga

    fun saveHotMangaSite(value: String) {
        baseMMKV.putString(APP_HOT_SITE, value)
    }

    /** 复制漫画站点 */
    val mCopyMangaSite: String get() = baseMMKV.getString(APP_COPY_SITE, MangaXStrings.URL.CopyManga) ?: MangaXStrings.URL.CopyManga

    fun saveCopyMangaSite(value: String) {
        baseMMKV.putString(APP_COPY_SITE, value)
    }

    /** 详情组站点（`mapi.*`），与列表站点分开存，见 [MangaXStrings.URL.CANDIDATE_COPY_DETAIL_HOSTS] */
    val mCopyDetailSite: String get() =
        baseMMKV.getString(APP_COPY_DETAIL_SITE, MangaXStrings.URL.CopyMangaDetail)
            ?: MangaXStrings.URL.CopyMangaDetail

    fun saveCopyDetailSite(value: String) {
        baseMMKV.putString(APP_COPY_DETAIL_SITE, value)
    }

    val mDynamicSite: Boolean get() = baseMMKV.getBoolean(APP_COPY_DYNAMIC_SITE, true)

    fun saveDynamicSite(value: Boolean) {
        baseMMKV.putBoolean(APP_COPY_DYNAMIC_SITE, value)
    }

    val mDynamicRoute: Boolean get() = baseMMKV.getBoolean(APP_COPY_DYNAMIC_ROUTE, true)

    fun saveDynamicRoute(value: Boolean) {
        baseMMKV.putBoolean(APP_COPY_DYNAMIC_ROUTE, value)
    }

    /** 路线 "0", "1" */
    val mCopyRoute: String get() = baseMMKV.getString(APP_COPY_ROUTE, "1") ?: "1"

    @Synchronized
    fun saveCopyRoute(value: String) {
        baseMMKV.putString(APP_COPY_ROUTE, value)
        _mCopyHeader = _mCopyHeader + ("region" to value)
    }

    val mHotRoute: String get() = baseMMKV.getString(APP_HOT_ROUTE, "1") ?: "1"

    @Synchronized
    fun saveHotRoute(value: String) {
        baseMMKV.putString(APP_HOT_ROUTE, value)
        _mHotHeader = _mHotHeader + ("region" to value)
    }

    /** 分辨率 800、1200、1500 */
    var mResolution = 1500
        private set

    fun saveResolution(value: Int) {
        baseMMKV.putInt(APP_RESOLUTION, value)
        mResolution = value
    }

    /** 简繁体转换 */
    var mChineseConvert: Boolean by mutableStateOf(true)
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
    @Volatile var mApiSecret: String? = null
        private set

    fun saveApiSecret(value: String?) {
        SecretStore.save(APP_API_PROXY_KEY, value)
        mApiSecret = value
    }

    /** 通知版本 */
    val mNoticeVersion: Long get() = baseMMKV.getLong(APP_NOTICE_VERSION, 0)

    fun saveNoticeVersion(value: Long) {
        baseMMKV.putLong(APP_NOTICE_VERSION, value)
    }

    /**
     * 用户点过"暂不更新"的版本号，0 表示没有跳过任何版本。
     *
     * 只记录版本号而不是"永久不再提示"：远端下发更大的 versionCode 时比较自然失效，
     * 新版本该弹还是要弹，否则用户一旦点过暂不更新就再也收不到任何升级提示。

     * 自动检查更新：后台轮询到新版本时是否主动弹窗。
     *
     * 关掉只是不再"主动打扰"，设置页里的「检查更新」仍然可用。
     */
    val mAutoCheckUpdate: Boolean get() = baseMMKV.getBoolean(APP_AUTO_CHECK_UPDATE, true)

    fun saveAutoCheckUpdate(value: Boolean) {
        baseMMKV.putBoolean(APP_AUTO_CHECK_UPDATE, value)
    }

    /**
     * 应用内更新：允许在应用里直接下载并安装新版本。
     *
     * 当前只有 GitHub Releases 一条源（`urls` 里 `online = true` 的条目）。
     * 以后要加镜像站时，源列表会跟着 `update.json` 一起下发，这里的开关语义不变：
     * 关掉就只给浏览器跳转，不开应用内下载。
     */
    val mInAppUpdate: Boolean get() = baseMMKV.getBoolean(APP_IN_APP_UPDATE, true)

    fun saveInAppUpdate(value: Boolean) {
        baseMMKV.putBoolean(APP_IN_APP_UPDATE, value)
    }

    val mSkipUpdateVersion: Int get() = baseMMKV.getInt(APP_SKIP_UPDATE_VERSION, 0)

    fun saveSkipUpdateVersion(value: Int) {
        baseMMKV.putInt(APP_SKIP_UPDATE_VERSION, value)
    }

    /** APP 模式 -> 热辣、拷贝 */
    val mAppMode: Int get() = baseMMKV.getInt(APP_MODE, MODE_COPY)

    fun saveAppMode(value: Int) {
        baseMMKV.putInt(APP_MODE, value)
    }

    /** CopyToken */
    @Volatile var mCopyToken: String = ""
        private set

    /** CopyName */
    @Volatile var mCopyName: String = ""
        private set

    private val copyNameListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    fun addCopyNameListener(listener: () -> Unit) {
        copyNameListeners.add(listener)
    }

    fun removeCopyNameListener(listener: () -> Unit) {
        copyNameListeners.remove(listener)
    }

    fun copyNameRevision(): String = baseMMKV.getString("A-COPY-NAME-REVISION", "").orEmpty()

    /** 账号与令牌必须一起更新，避免后台请求把旧账号绑定到新令牌。 */
    fun saveCopyAccount(
        name: String,
        token: String,
    ) {
        val changed =
            synchronized(this) {
                val changed = mCopyName != name
                if (token.isEmpty() || token != mCopyToken) SecretStore.save(APP_COPY_TOKEN, token)
                if (changed) {
                    // 退出后重新登录同名账号也必须撤销旧绑定。
                    baseMMKV.putString(
                        "A-COPY-NAME-REVISION",
                        java.util.UUID
                            .randomUUID()
                            .toString(),
                    )
                }
                baseMMKV.putString(APP_COPY_NAME, name)
                mCopyToken = token
                mCopyName = name
                _mCopyHeader = _mCopyHeader.toMutableMap().also { applyAuthorizationHeader(it, token) }
                changed
            }
        // 监听者和下载队列可能访问其他锁，必须在账号锁外调用。
        if (changed) {
            copyNameListeners.forEach { listener -> runCatching { listener() } }
        }
        com.crow.mangax.tools.download.DownloadQueue
            .switchAccount(name)
    }

    /** 仅为当前已登录账号取得不可变请求头快照。 */
    @Synchronized
    fun copyHeaderForAccount(account: String): Map<String, String>? =
        accountHeaderSnapshot(account, mCopyName, mCopyToken.isNotBlank(), _mCopyHeader)

    /** HotToken */
    @Volatile var mHotToken: String = ""
        private set

    @Synchronized
    fun saveHotToken(value: String) {
        SecretStore.save(APP_HOT_TOKEN, value)
        mHotToken = value
        _mHotHeader = _mHotHeader.toMutableMap().also { applyAuthorizationHeader(it, value) }
    }

    @Volatile private var _mCopyHeader: Map<String, String> = defaultCopyHeader()
    val mCopyHeader: Map<String, String> get() = _mCopyHeader

    /**
     * 拷贝站点的默认头表。
     *
     * 抽成函数是为了让 [applyCopyHeaderPatch] 能在应用新补丁前重建一次：
     * 上一份补丁改过的键必须消失，否则两次下发会累加，撤销不掉的键会永久留在头表里。
     *
     * 这一组取值是 2026-11-17 在 `api.copy202602.com`（列表组）与
     * `mapi.hotmangasg.com`（详情组）上逐项二分出来的，**两组共用同一份**：
     *
     * | 变量 | 观测 |
     * | --- | --- |
     * | `platform: 1` | 首页 10 个区块有内容；`3` 时 `/h5/homeIndex2` 全空（`code` 仍 200） |
     * | `version` | `platform: 1` 下 2.9.9～2025.08.08 全放行；`3` 只在 3.0.0～3.1.1 放行且首页空 |
     * | `Accept` + `platform` + `version` + `webp` | mapi 侧的四个必需头，缺任一返回裸 `error` |
     * | `user-agent` | Safari 串拿 JPG；`webp:1` 只在非 Safari UA 下才真的切成 `.webp` |
     * | `region` / `device*` / `umstring` / `pseudoid` | 不参与判定，保留只为贴合官方包 |
     *
     * 结论：不要为了"看起来更新"把 `platform` 调到 3——那会让首页整页空掉，
     * 而 `platform: 1` 在详情组上同样能拿到完整 `comic`/`chapters`/`chapter`。
     */
    private fun defaultCopyHeader(): MutableMap<String, String> =
        mutableMapOf(
            "user-agent" to com.crow.mangax.tools.digest.CopyMangaSigner.SAFARI_UA,
            "platform" to "1",
            "region" to mCopyRoute,
            "webp" to "1",
            "referer" to "com.copymanga.app-3.1.1",
            "version" to com.crow.mangax.tools.digest.CopyMangaSigner.CLIENT_VERSION,
            "accept" to "*/*",
            "deviceinfo" to "${Build.MODEL} ${Build.DEVICE}",
            "device" to Build.ID,
            "umstring" to "b4c89ca4104ea9a97750314d791520ac",
            "pseudoid" to "eQcnVQUDUW08t8iH",
            MangaXStrings.PMXAPI to "1",
        )

    /**
     * 详情组请求头：同一份头表，只把 [MangaXStrings.PMXAPI] 换成 `4`。
     *
     * 每次取用现拼而不是维护第二张可变的头表：`region`、`authorization`、远程头补丁
     * 都只改 [mCopyHeader] 一处，派生一份就不会出现"详情请求还在用旧 token"这种
     * 只在换账号后复现的偏差。一次请求多复制一个十来项的 map，代价低于多一处同步点。
     */
    val mCopyDetailHeader: Map<String, String>
        get() = _mCopyHeader + (MangaXStrings.PMXAPI to "4")

    /**
     * 把一份远程补丁应用到拷贝站点头表。
     *
     * 语义是**替换而非累加**：先按默认值重建头表，再套用本次的 remove/append。
     * 旧实现直接在原表上 remove/append，于是"上一次下发把 version 改成 A、
     * 这次改成 B"是安全的，但"上次新增的键、这次不再下发"就永远删不掉——
     * 只能靠再发一份显式 remove，运维很容易漏。
     *
     * 不能删的键：
     * - [MangaXStrings.PMXAPI] 是拦截器的分流标记，删掉请求会发到默认域名；
     * - `authorization` 由登录态决定，补丁只允许清空（登录失效时），不允许注入。
     */
    @Synchronized
    fun applyCopyHeaderPatch(
        remove: Collection<String>,
        append: Map<String, String>,
    ) {
        // 从默认值重建：上一份补丁改过的键不会留在这里，所以"这次不再下发"等于撤销。
        val rebuilt =
            LinkedHashMap(
                HeaderPatchRules.apply(defaultCopyHeader(), remove, append),
            )
        // 登录态与开发者模式是本地状态，最后重新落到头表上，保证补丁不会把它们覆盖掉
        applyAuthorizationHeader(rebuilt, mCopyToken)
        if (mDeveloperModeEnable) rebuilt["X-Forwarded-For"] = "127.0.0.1"
        _mCopyHeader = rebuilt
    }

    fun saveCopyHeader(value: String) {
        baseMMKV.putString(APP_COPY_HEADER, value)
    }

    fun readCopyHeader(): String = baseMMKV.getString(APP_COPY_HEADER, "") ?: ""

    fun saveHotHeader(value: String) {
        baseMMKV.putString(APP_HOT_HEADER, value)
    }

    fun readHotHeader(): String = baseMMKV.getString(APP_HOT_HEADER, "") ?: ""

    @Volatile private var _mHotHeader: Map<String, String> = defaultHotHeader()
    val mHotHeader: Map<String, String> get() = _mHotHeader

    /**
     * 番剧站点的默认头表。
     *
     * UA 用浏览器串而不是 App 串：番剧后端按 UA 分流，`Kotlin/...` 会被当成未知客户端。
     */
    private fun defaultHotHeader(): MutableMap<String, String> =
        mutableMapOf(
            "user-agent" to
                "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/${Build.ID}; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/69.0.3497.100 Mobile Safari/537.36",
            // platform=3 会被番剧后端整体拒绝：/api/v3/cartoons 与 /api/v3/system/network2
            // 一律返回裸 {"error"}，表现是番剧页永远显示加载失败。实测同一请求换成
            // platform=1 或 2 均返回 code=200，与逆向包 02 文档「platform 是接口白名单，
            // 3 只对部分接口放行」一致。这里取 1（全部接口放行）。
            "platform" to "1",
            "webp" to "0",
            "version" to "2024.04.28",
            "Accept-Language" to Locale.getDefault().toString(),
            "region" to mHotRoute,
            MangaXStrings.PMXAPI to "2",
        )

    /**
     * 把一份远程补丁应用到番剧头表。
     *
     * 与 [applyCopyHeaderPatch] 同一套语义：从默认值重建后套用，撤销即"不再下发"。
     * 番剧侧多一道限制——`authorization` 由登录态写入，`PmxApi` 决定主机改写，两者都不可被补丁改动。
     */
    @Synchronized
    fun applyHotHeaderPatch(
        remove: Collection<String>,
        append: Map<String, String>,
    ) {
        val rebuilt =
            LinkedHashMap(
                HeaderPatchRules.apply(defaultHotHeader(), remove, append),
            )
        applyAuthorizationHeader(rebuilt, mHotToken)
        _mHotHeader = rebuilt
    }

    /** Developer mode */
    var mDeveloperModeEnable: Boolean = false
        private set

    @Synchronized
    fun saveDeveloperMode(value: Boolean) {
        baseMMKV.putBoolean(APP_DEVELOPER_MODE, value)
        mDeveloperModeEnable = value
        if (value) {
            _mCopyHeader = _mCopyHeader + ("X-Forwarded-For" to "127.0.0.1")
        } else {
            _mCopyHeader = _mCopyHeader - "X-Forwarded-For"
        }
    }

    @Synchronized
    fun sync() {
        mChineseConvert = baseMMKV.getBoolean(APP_CHINESE_CONVERT, true)
        mResolution = baseMMKV.getInt(APP_RESOLUTION, 1500)
        mApiSecret = SecretStore.read(APP_API_PROXY_KEY)
        mCoverOriginal = baseMMKV.getBoolean(APP_COVER_ORIGINAL, false)
        mCopyToken = SecretStore.read(APP_COPY_TOKEN) ?: ""
        mHotToken = SecretStore.read(APP_HOT_TOKEN) ?: ""
        mCopyName = baseMMKV.getString(APP_COPY_NAME, "") ?: ""
        mDeveloperModeEnable = baseMMKV.getBoolean(APP_DEVELOPER_MODE, false)
        mGridColumns = baseMMKV.getInt(APP_GRID_COLUMNS, 0)
        mWorkListMask = normalizeWorkListMask(baseMMKV.getInt(APP_WORK_LIST_MASK, 0))
        mPosterCover = baseMMKV.getBoolean(APP_POSTER_COVER, true)
        mComicChapterReverse = baseMMKV.getBoolean(APP_COMIC_CHAPTER_REVERSE, false)
        mFontScaleSettings = baseMMKV.getFloat(APP_FONT_SETTINGS, 1.15f)
        mFontScaleInterface = baseMMKV.getFloat(APP_FONT_COMIC, 1f)
        mFontScaleDetail = baseMMKV.getFloat(APP_FONT_DETAIL, 1f)
        mFontFamilyId = baseMMKV.getString(APP_FONT_FAMILY, MangaXFontCatalog.SYSTEM_ID) ?: MangaXFontCatalog.SYSTEM_ID
        mFontImports = baseMMKV.getString(APP_FONT_IMPORTS, "") ?: ""
        mFontManifest = baseMMKV.getString(APP_FONT_MANIFEST, "") ?: ""
        mFontLock = baseMMKV.getString(APP_FONT_LOCK, "") ?: ""
        // 默认头表可能已创建，这里把已恢复的 token 写回去；
        // token 为空时不放该头，避免发出 "Token " 被服务端判为非法凭证。
        _mCopyHeader = _mCopyHeader.toMutableMap().also { applyAuthorizationHeader(it, mCopyToken) }
        _mHotHeader = _mHotHeader.toMutableMap().also { applyAuthorizationHeader(it, mHotToken) }
        if (mDeveloperModeEnable) {
            _mCopyHeader = _mCopyHeader + ("X-Forwarded-For" to "127.0.0.1")
        } else {
            _mCopyHeader = _mCopyHeader - "X-Forwarded-For"
        }
    }
}

internal fun accountHeaderSnapshot(
    expected: String,
    current: String,
    authenticated: Boolean,
    headers: Map<String, String>,
): Map<String, String>? =
    headers.takeIf {
        expected.isNotBlank() && expected == current && authenticated && !it["authorization"].isNullOrBlank()
    }
