@file:Suppress("FunctionName")

package com.crow.module_main.ui.compose.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.crow.base.application.GLOBAL_EVENT
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.ui.compose.animation.pageEnterTween
import com.crow.mangax.ui.compose.animation.pageExitTween
import com.crow.mangax.ui.compose.animation.slideDirection
import com.crow.mangax.ui.compose.animation.slideOffsetPx
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingSync
import com.crow.module_main.R
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR

/**
 * 远程没给出群链接时的兜底地址。
 *
 * 远程 `group.json` 才是首选：群满、换群只需改仓库，不必发版。
 * 这个常量只保证入口永远可点，与旧 SettingsFragment 的取值一致。

 * 设置根页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：关于 / 版本历史 / 样式这三个独立页面 Route 同处
 * `com.crow.module_main.ui.compose` 包，各需要一个 `BASE`，
 * Kotlin 不允许同一包里出现多个同名顶层 `const val`；这里保持同一写法。
 * 外部接线写法：SettingsRouteNav.BASE、AboutRouteNav.BASE 等。
 */
object SettingsRouteNav {
    const val BASE = "settings"
}

/**
 * 设置页（含各二级设置页）的 Compose Route。
 *
 * 对应旧的 SettingsFragment 与 SettingsComposeFragment：页面状态、偏好读写、重建 Activity、
 * 清库、检查更新 / 加群这两条 ViewModel 请求都收在这里，渲染交给
 * [SettingsRootScreen] 与 [SettingsDetailContent]。
 *
 * 二级设置页（界面 / 主题与色彩 / 漫画 / 小说 / 站点 / 代理 / 缓存）**不注册新的导航目的地**：
 * 窄屏点条目时用本页的 subTabName 切一层，系统返回键由 [BackHandler] 退一层。
 * 这样设置页整体在返回栈里始终只占一个位置，退出设置一次返回就回到上一页。
 * 关于 / 版本历史是独立页面，各自有 BASE，通过 [onOpenAbout] / [onOpenUpdateHistory] 上抛。
 *
 * 不套 MangaXTheme：外壳 MainActivity 已经把整个 AppRoot 包在 MangaXTheme 里，
 * 这里再包一层只会重复计算一套配色。
 *
 * @param onBack 退出设置页（返回上一页）
 * @param onOpenAbout 打开关于页（AboutRouteNav.BASE）
 * @param onOpenUpdateHistory 打开版本历史页（UpdateHistoryRouteNav.BASE）
 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUpdateHistory: () -> Unit,
    /** 账号页（我的）：侧滑栏移除后这是唯一入口，登出在这里 */
    onOpenMine: () -> Unit = {},
    /** 是否已登录，决定要不要显示账号入口 */
    showMine: Boolean = false,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        SettingsRouteContent(
            paneWidth = maxWidth,
            onBack = onBack,
            onOpenAbout = onOpenAbout,
            onOpenUpdateHistory = onOpenUpdateHistory,
            onOpenMine = onOpenMine,
            showMine = showMine,
        )
    }
}

@Composable
private fun SettingsRouteContent(
    paneWidth: Dp,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUpdateHistory: () -> Unit,
    onOpenMine: () -> Unit,
    showMine: Boolean,
) {
    val twoPane = settingsUsesTwoPanes(paneWidth.value)
    val context = LocalContext.current
    // 主题色 / 动态色彩改动后要重建 Activity，只有 Activity 能做，Context 本身不行
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val vm: MainViewModel = koinViewModel()
    // 站点 / 线路切换要通知全局 VM：外壳 MainActivity 订阅的是 BaseViewModelStore 上那一份，
    // 这里必须取同一个 store，否则事件发到别的实例上，界面不会有反应
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)

    // 只记录用户选择的子页，默认双栏不影响缩窄后显示根页。
    // 存名字不存枚举：进程被回收后恢复时，如果新版本删过某一页，valueOf 会抛异常，
    // firstOrNull 只会退回根页。
    var subTabName by rememberSaveable { mutableStateOf("") }
    val subTab =
        subTabName
            .takeIf { it.isNotEmpty() }
            ?.let { name -> SettingsTab.entries.firstOrNull { it.name == name } }

    // 搜索词与一次性定位请求都由 Route 持有：单栏返回后保留搜索词，
    // 双栏切换标签不会丢失，普通进入详情时也不会重放旧请求。
    val searchQuery = rememberSaveable { mutableStateOf("") }
    val menuListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val pageScrollStates = remember { mutableMapOf<SettingsTab, ScrollState>() }
    var locateSequence by remember { mutableStateOf(0L) }
    var locateRequest by remember { mutableStateOf<SettingsLocateRequest?>(null) }

    fun openSubTab(tab: SettingsTab) {
        locateRequest = null
        subTabName = tab.name
    }

    fun requestLocate(
        tab: SettingsTab,
        itemKey: String,
    ) {
        locateSequence += 1
        locateRequest =
            SettingsLocateRequest(
                tab = tab,
                targetTitle = resolveSettingsLocateTitle(context, tab, itemKey),
                sequence = locateSequence,
            )
    }

    fun consumeLocate(sequence: Long) {
        if (locateRequest?.sequence == sequence) locateRequest = null
    }

    // 「清除中」标记放在 Route 层：两个清除入口共用它，连点与重复删同一个库都在这里拦住
    val isClearing = remember { mutableStateOf(false) }
    val actions =
        remember(activity, scope, isClearing) {
            SettingsHostActions(activity, scope, isClearing)
        }

    // 本次检查更新请求是否还欠一次处理。
    // 只有用户主动检查时才显示检查结果。
    var updatePending by remember { mutableStateOf(false) }

    // 当前版本：从包信息读，避免依赖各模块自己的 BuildConfig
    val currentVersion =
        remember(context) {
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                "${info.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
            }.getOrDefault("")
        }

    // 版本历史：与版本历史页同一份 changelog.json，这里只用来在更新页里就地展开
    var releases by remember { mutableStateOf<List<com.crow.module_main.model.config.Release>>(emptyList()) }
    var releasesLoading by remember { mutableStateOf(false) }

    // 两个开关直接读写偏好：改动即刻生效，不需要"保存"按钮
    var autoCheckUpdate by remember { mutableStateOf(MangaXPreferencesConfig.mAutoCheckUpdate) }
    var inAppUpdate by remember { mutableStateOf(MangaXPreferencesConfig.mInAppUpdate) }

    fun checkUpdate() {
        updatePending = true
        toast(context.getString(R.string.main_check_updating))
        vm.input(AppIntent.GetUpdate())
    }

    // 进设置页时顺手拉一次版本历史：更新页要用，失败就保持空列表（「暂无版本历史」）
    LaunchedEffect(vm) {
        releasesLoading = true
        vm.input(AppIntent.GetChangelog())
    }

    // 意图输出分发（对应旧 SettingsFragment 的 initObserver）
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is AppIntent.GetChangelog ->
                    intent.mViewState
                        .doOnSuccess {
                            releases = intent.resp?.releases.orEmpty()
                            releasesLoading = false
                        }.doOnError { _, _ -> releasesLoading = false }

                is AppIntent.GetUpdate ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (!updatePending) return@doOnError
                            updatePending = false
                            toast(context.getString(R.string.main_update_error))
                        }.doOnSuccess {
                            if (!updatePending) return@doOnSuccess
                            updatePending = false
                            val resp = intent.resp ?: return@doOnSuccess
                            // 更新弹窗仍由宿主统一弹：全局事件通道的落点在 FactoryModule，
                            // 设置页只负责发起检查并交出结果，不自己画对话框
                            scope.launch {
                                FlowBus
                                    .withUnSafety<Any>(GLOBAL_EVENT)
                                    .postViewScope(BaseValue(MangaXStrings.UpdateDialog, resp))
                            }
                        }

                else -> Unit
            }
        }
    }

    // 子页没有独立导航目的地：返回键在这里退一层，根页的返回交回外层导航
    val singlePaneTab = settingsSinglePaneTab(twoPane, subTab)
    BackHandler(enabled = singlePaneTab != null) {
        locateRequest = null
        subTabName = ""
    }

    // 目标行未出现时也要回收一次性请求，避免之后普通进入时补触发
    LaunchedEffect(locateRequest?.sequence) {
        val pending = locateRequest ?: return@LaunchedEffect
        delay(2000L)
        if (locateRequest?.sequence == pending.sequence) locateRequest = null
    }

    // 子页切换动画。
    //
    // 之前只有「关于」「版本历史」有转场——它们是独立导航目的地，动画由 NavHost 给；
    // 其余子页是在本页内部换内容，没有动画，点下去像"直接跳了一下"。
    // 这里补上同样的滑动 + 淡入淡出：进入子页往左推、返回往右推，与导航的方向感一致。
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    key(twoPane) {
        AnimatedContent(
            targetState = singlePaneTab,
            transitionSpec = {
                val direction = slideDirection(targetState != null)
                val enter =
                    slideInHorizontally(pageEnterTween()) { width ->
                        slideOffsetPx(width, direction, isRtl, entering = true)
                    } + fadeIn(pageEnterTween())
                val exit =
                    slideOutHorizontally(pageExitTween()) { width ->
                        slideOffsetPx(width, direction, isRtl, entering = false)
                    } + fadeOut(pageExitTween())
                enter togetherWith exit
            },
            label = "settingsSubPage",
        ) { tab ->
            if (tab == null) {
                SettingsRootScreen(
                    twoPane = twoPane,
                    paneWidth = paneWidth,
                    selectedTab = subTab ?: SettingsTab.INTERFACE,
                    onBack = onBack,
                    // 窄屏点条目走这里；宽屏双栏既不调这些回调，也不经过导航，由下面的 detailContent 渲染
                    onOpenInterface = { openSubTab(SettingsTab.INTERFACE) },
                    onOpenTheme = { openSubTab(SettingsTab.THEME) },
                    onOpenSite = { openSubTab(SettingsTab.SITE) },
                    onOpenProxy = { openSubTab(SettingsTab.PROXY) },
                    onOpenStorage = { openSubTab(SettingsTab.STORAGE) },
                    onOpenBackup = { openSubTab(SettingsTab.BACKUP) },
                    onOpenAbout = onOpenAbout,
                    onOpenComicSettings = { openSubTab(SettingsTab.COMIC) },
                    onOpenNovelSettings = { openSubTab(SettingsTab.NOVEL) },
                    onOpenUpdate = { openSubTab(SettingsTab.UPDATE) },
                    onOpenMine = onOpenMine,
                    showMine = showMine,
                    searchQuery = searchQuery,
                    menuListState = menuListState,
                    searchListState = searchListState,
                    onTabSelected = { selected ->
                        subTabName = selected.name
                        locateRequest = null
                    },
                    onOpenSearchResult = { targetTab, itemKey ->
                        subTabName = targetTab.name
                        requestLocate(targetTab, itemKey)
                    },
                    detailContent = { tab ->
                        CompositionLocalProvider(LocalSettingsPageScroll provides pageScrollStates.getOrPut(tab) { ScrollState(0) }) {
                            SettingsDetailContent(
                                tab = tab,
                                actions = actions,
                                embedded = true,
                                isClearing = isClearing.value,
                                onDynamicSiteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_SITE) },
                                onDynamicRouteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_ROUTE) },
                                onCheckUpdate = { checkUpdate() },
                                onOpenUpdateHistory = onOpenUpdateHistory,
                                currentVersion = currentVersion,
                                releases = releases,
                                isLoadingReleases = releasesLoading,
                                autoCheckUpdate = autoCheckUpdate,
                                onAutoCheckUpdateChange = { value ->
                                    MangaXPreferencesConfig.saveAutoCheckUpdate(value)
                                    autoCheckUpdate = value
                                },
                                inAppUpdate = inAppUpdate,
                                onInAppUpdateChange = { value ->
                                    MangaXPreferencesConfig.saveInAppUpdate(value)
                                    inAppUpdate = value
                                },
                                locateRequest = locateRequest,
                                onLocateConsumed = { consumeLocate(it) },
                            )
                        }
                    },
                )
            } else {
                CompositionLocalProvider(LocalSettingsPageScroll provides pageScrollStates.getOrPut(tab) { ScrollState(0) }) {
                    SettingsDetailContent(
                        tab = tab,
                        actions = actions,
                        embedded = false,
                        onBack = {
                            locateRequest = null
                            subTabName = ""
                        },
                        isClearing = isClearing.value,
                        onDynamicSiteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_SITE) },
                        onDynamicRouteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_ROUTE) },
                        onCheckUpdate = { checkUpdate() },
                        onOpenUpdateHistory = onOpenUpdateHistory,
                        currentVersion = currentVersion,
                        releases = releases,
                        isLoadingReleases = releasesLoading,
                        autoCheckUpdate = autoCheckUpdate,
                        onAutoCheckUpdateChange = { value ->
                            MangaXPreferencesConfig.saveAutoCheckUpdate(value)
                            autoCheckUpdate = value
                        },
                        inAppUpdate = inAppUpdate,
                        onInAppUpdateChange = { value ->
                            MangaXPreferencesConfig.saveInAppUpdate(value)
                            inAppUpdate = value
                        },
                        locateRequest = locateRequest,
                        onLocateConsumed = { consumeLocate(it) },
                    )
                }
            }
        }
    }
}

/**
 * 二级设置页需要的宿主能力（见 [SettingsDetailActions]）。
 *
 * 这些动作要重建 Activity、弹 toast、删数据库，Compose 屏里都做不了，所以由 Route 实现后注入；
 * 单栏（本 Route 内部切换）与双栏（右栏内嵌）用同一份实现，
 * 避免同一个开关在两种布局下行为不同。
 */
private class SettingsHostActions(
    private val mActivity: Activity?,
    private val mScope: CoroutineScope,
    private val mIsClearing: MutableState<Boolean>,
) : SettingsDetailActions {
    override fun restartApp() {
        // 主题色 / 动态色彩 / 高对比度改完后 Compose 页面重组即生效，
        // 但历史、书架这些仍吃 XML 主题的旧页面只有重建 Activity 才会跟着换色
        mActivity?.recreate()
    }

    override fun notify(message: String) {
        toast(message)
    }

    /** 漫画：页级表（reader_table）+ 漫画类型的章表记录 */
    override fun clearComicCache() =
        clearCache(
            comic = true,
            done =
                com.crow.base.application.app
                    .getString(UiR.string.base_ui_comic_cleared),
        )

    /** 小说：阅读器不写页级表，只有章表记录 */
    override fun clearNovelCache() =
        clearCache(
            comic = false,
            done =
                com.crow.base.application.app
                    .getString(UiR.string.base_ui_novel_cleared),
        )

    private fun clearCache(
        comic: Boolean,
        done: String,
    ) {
        // 先置位再起协程：等协程调度到主线程再置位的话，连点两次会各起一个协程，
        // 把同一个库删两遍、弹两次 toast
        if (mIsClearing.value) return
        mIsClearing.value = true
        val account = MangaXPreferencesConfig.mCopyName
        mScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ReadingSync.clear(account, novel = !comic)
                    if (comic) {
                        appMangaXDatabase.mComicDao.clearForAccount(account)
                    } else {
                        NovelProgressStore.clearAccount(account)
                    }
                    appMangaXDatabase.mChapterDao.clearByType(account, if (comic) BookType.COMIC else BookType.NOVEL)
                }
                successFeedback(done)
            } finally {
                // 页面退出会取消这个作用域；标志位留在 true 的话，「清除中…」
                mIsClearing.value = false
            }
        }
    }
}

/**
 * 打开外部链接。
 *
 * 浏览器缺失时静默失败（旧 SettingsFragment 同样用 runCatching 包住）：
 * 打不开群链接不该把设置页带崩。
 */
private fun openExternalLink(
    context: Context,
    url: String,
) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    // 宿主 Context 未必是 Activity：非 Activity 启动 Activity 必须带 NEW_TASK，否则直接抛异常
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
