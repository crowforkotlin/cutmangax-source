@file:Suppress("FunctionName")

package com.crow.module_main.ui.compose.settings

import android.app.Activity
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.application.GLOBAL_EVENT
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.BaseViewState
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
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.ui.compose.update.UpdateHistoryScreen
import com.crow.module_main.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR

object SettingsRouteNav {
    const val BASE = "settings"
}

/** 所有设置条目共用选中页，窗口宽度只决定详情显示在哪一栏。 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onLogin: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        SettingsRouteContent(maxWidth, onBack, onLogin)
    }
}

@Composable
private fun SettingsRouteContent(
    paneWidth: Dp,
    onBack: () -> Unit,
    onLogin: () -> Unit,
) {
    val twoPane = settingsUsesTwoPanes(paneWidth.value)
    val context = LocalContext.current
    // 主题色 / 动态色彩改动后要重建 Activity，只有 Activity 能做，Context 本身不行
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val vm: MainViewModel = koinViewModel(key = "settings-updates")
    // 站点 / 线路切换要通知全局 VM：外壳 MainActivity 订阅的是 BaseViewModelStore 上那一份，
    // 这里必须取同一个 store，否则事件发到别的实例上，界面不会有反应
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)

    // 只记录用户选择的子页，默认双栏不影响缩窄后显示根页。
    // 存名字不存枚举：进程被回收后恢复时，如果新版本删过某一页，valueOf 会抛异常，
    // firstOrNull 只会退回根页。
    var subTabName by rememberSaveable { mutableStateOf("") }
    val subTab = settingsSelectedTab(subTabName)
    val historyOpen = subTabName == SETTINGS_VERSION_HISTORY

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

    // 只从保留的请求中恢复忙碌状态，进程重建时不能复活已丢失的请求。
    var updateCheck by remember(vm) {
        mutableStateOf(if (vm.requestState.value?.state == BaseViewState.Loading) UpdateCheck.CHECKING else UpdateCheck.IDLE)
    }
    val (currentVersion, installedCode) =
        remember(context) {
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                val code =
                    androidx.core.content.pm.PackageInfoCompat
                        .getLongVersionCode(info)
                "${info.versionName.orEmpty()} ($code)".trim() to code
            }.getOrDefault("" to 0L)
        }

    val history by vm.releaseHistory.state.collectAsStateWithLifecycle()
    val refreshHistory = remember(vm) { { vm.releaseHistory.load(refresh = true) } }

    // 两个开关直接读写偏好：改动即刻生效，不需要"保存"按钮
    var autoCheckUpdate by remember { mutableStateOf(MangaXPreferencesConfig.mAutoCheckUpdate) }
    var inAppUpdate by remember { mutableStateOf(MangaXPreferencesConfig.mInAppUpdate) }

    fun checkUpdate() {
        if (updateCheck == UpdateCheck.CHECKING) return
        updateCheck = UpdateCheck.CHECKING
        vm.input(AppIntent.GetUpdate())
    }

    LaunchedEffect(vm, subTabName) {
        if (subTab == SettingsTab.UPDATE || historyOpen) vm.releaseHistory.load()
    }

    // 该实例只接收设置内的手动检查，旋转后仍可处理已排队的结果。
    LaunchedEffect(vm, installedCode) {
        vm.output { intent ->
            if (intent !is AppIntent.GetUpdate) return@output
            when (intent.mViewState) {
                BaseViewState.Loading -> updateCheck = UpdateCheck.CHECKING
                is BaseViewState.Error -> updateCheck = UpdateCheck.FAILED
                BaseViewState.Success -> {
                    val response = intent.resp
                    updateCheck = updateCheckResult(installedCode, response)
                    if (response != null && updateCheck == UpdateCheck.AVAILABLE) {
                        FlowBus
                            .withUnSafety<Any>(GLOBAL_EVENT)
                            .postViewScope(BaseValue(MangaXStrings.UpdateDialog, response))
                    }
                }
                BaseViewState.Default -> Unit
            }
        }
    }

    val singlePaneTab = settingsSinglePaneTab(twoPane, subTab)

    fun closeDetail() {
        locateRequest = null
        subTabName = settingsParent(subTabName)
    }
    BackHandler(enabled = singlePaneTab != null || historyOpen) { closeDetail() }

    // 目标行未出现时也要回收一次性请求，避免之后普通进入时补触发
    LaunchedEffect(locateRequest?.sequence) {
        val pending = locateRequest ?: return@LaunchedEffect
        delay(2000L)
        if (locateRequest?.sequence == pending.sequence) locateRequest = null
    }

    val detailBody: @Composable (SettingsTab, Boolean) -> Unit = { tab, embedded ->
        CompositionLocalProvider(LocalSettingsPageScroll provides pageScrollStates.getOrPut(tab) { ScrollState(0) }) {
            SettingsDetailContent(
                tab = tab,
                actions = actions,
                embedded = embedded,
                onBack = ::closeDetail,
                onLogin = onLogin,
                isClearing = isClearing.value,
                onDynamicSiteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_SITE) },
                onDynamicRouteSelected = { globalVm.sendEvent(MangaXEvent.UPDATE_ROUTE) },
                onCheckUpdate = ::checkUpdate,
                updateCheck = updateCheck,
                onOpenUpdateHistory = {
                    locateRequest = null
                    subTabName = SETTINGS_VERSION_HISTORY
                },
                currentVersion = currentVersion,
                history = history,
                onRefreshHistory = refreshHistory,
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
                onLocateConsumed = ::consumeLocate,
            )
        }
    }
    // 进入分屏会替换整个布局树，两个版本列表各自保存滚动位置和展开的条目。
    val updatePages = rememberSaveableStateHolder()
    val detail: @Composable (SettingsTab, Boolean) -> Unit = { tab, embedded ->
        when {
            tab == SettingsTab.ABOUT && historyOpen ->
                updatePages.SaveableStateProvider(SETTINGS_VERSION_HISTORY) {
                    UpdateHistoryScreen(
                        state = history,
                        onBack = ::closeDetail,
                        onRefresh = refreshHistory,
                        embedded = embedded,
                    )
                }
            tab == SettingsTab.UPDATE ->
                updatePages.SaveableStateProvider(tab.name) { detailBody(tab, embedded) }
            else -> detailBody(tab, embedded)
        }
    }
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
                    onHistoryBack = if (historyOpen) ::closeDetail else null,
                    onBack = onBack,
                    searchQuery = searchQuery,
                    menuListState = menuListState,
                    searchListState = searchListState,
                    onTabSelected = ::openSubTab,
                    onOpenSearchResult = { targetTab, itemKey ->
                        subTabName = targetTab.name
                        requestLocate(targetTab, itemKey)
                    },
                    detailContent = { selected -> detail(selected, true) },
                )
            } else {
                detail(tab, false)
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
