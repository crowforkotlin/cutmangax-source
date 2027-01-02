package com.crow.module_main.ui.compose.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_main.ui.compose.AboutRoute
import com.crow.module_main.ui.viewmodel.ReleaseHistoryState
import com.crow.module_main.ui.viewmodel.UpdateReport
import com.crow.module_mine.ui.compose.MineRoute
import com.crow.base.R as UiR
import com.crow.mangax.R as mangaR
import com.crow.module_main.R as MainR

/**
 * 设置页的一级条目，同时也是宽屏双栏时右栏的渲染目标。
 *
 * 单栏与双栏都按当前语言读取标题。
 */
enum class SettingsTab(
    @androidx.annotation.StringRes val titleRes: Int,
) {
    MINE(UiR.string.base_ui_mine),
    INTERFACE(MainR.string.settings_menu_interface),
    THEME(UiR.string.base_ui_theme),
    COMIC(UiR.string.base_ui_comic),
    NOVEL(UiR.string.base_ui_novel),
    SITE(MainR.string.settings_menu_site),
    PROXY(MainR.string.settings_menu_proxy),
    STORAGE(MainR.string.settings_menu_cache),
    BACKUP(UiR.string.base_ui_backup),
    UPDATE(UiR.string.base_action_software_update),
    ABOUT(UiR.string.base_ui_about),
}

/**
 * 二级页需要宿主（Fragment）提供的能力。
 *
 * 这些动作要么要重建 Activity、要么要弹 toast、要么要读数据库，
 * Compose 里都不能直接做，所以由宿主实现后注入。
 * 单栏（独立导航目的地）与双栏（右栏内嵌）用同一份实现，
 * 避免"同一个开关在两种布局下行为不同"。
 */
interface SettingsDetailActions {
    /** 主题色 / 动态色彩 / 纯黑背景改动后重建 Activity，让 XML 页面一起刷新 */
    fun restartApp() {}

    /** 短提示 */
    fun notify(message: String) {}

    /** 清空本机漫画阅读缓存（页级表 + 漫画类型章表） */
    fun clearComicCache() {}

    /** 清空本机小说阅读缓存（小说类型章表） */
    fun clearNovelCache() {}
}

/** 把深浅模式同步到 AppCompat，保证 XML 页面与 Compose 页面一致。 */
private fun applyNightMode(mode: Int) {
    AppCompatDelegate.setDefaultNightMode(
        when (mode) {
            MangaXThemeExt.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            MangaXThemeExt.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        },
    )
}

/**
 * 渲染一个二级设置页。
 *
 * [embedded] 为 false 时是独立页面：页面自己画顶栏与返回箭头，[onBack] 生效；
 * 为 true 时内嵌在双栏右栏：顶栏由外层统一画，[onBack] 不参与。
 *
 * 所有保存/重建/提示都在这里实现一次，各二级页只负责画控件。
 */
@Composable
internal fun SettingsDetailContent(
    tab: SettingsTab,
    actions: SettingsDetailActions,
    onLogin: () -> Unit,
    embedded: Boolean = false,
    onBack: () -> Unit = {},
    isClearing: Boolean = false,
    /**
     * 站点页选中「自动分配」。
     *
     * 动态节点要重新向远程配置取一次，这一步得由宿主发全局事件（旧 SettingsFragment 发 UPDATE_SITE）；
     * 选静态节点只改 URL，不需要。
     */
    onDynamicSiteSelected: () -> Unit = {},
    /**
     * 代理页选中「自动分配（推荐）」。
     *
     * 同样要宿主发 UPDATE_ROUTE，外壳据此重新拉线路请求头；不发的话选了也不会立刻生效。
     */
    onDynamicRouteSelected: () -> Unit = {},
    /** 软件更新页里的「检查更新」 */
    onCheckUpdate: () -> Unit = {},
    updateCheck: UpdateCheck = UpdateCheck.IDLE,
    lastCheck: UpdateReport? = null,
    /** 软件更新页里的「版本历史」 */
    onOpenUpdateHistory: () -> Unit = {},
    /** 当前安装版本，形如 `1.0.1 (2)` */
    currentVersion: String = "",
    /** 版本历史（与版本历史页同一份数据） */
    history: ReleaseHistoryState = ReleaseHistoryState(),
    onRefreshHistory: () -> Unit = {},
    autoCheckUpdate: Boolean = true,
    onAutoCheckUpdateChange: (Boolean) -> Unit = {},
    inAppUpdate: Boolean = true,
    onInAppUpdateChange: (Boolean) -> Unit = {},
    /** 一次性定位请求，仅匹配当前页时注入详情内部 */
    locateRequest: SettingsLocateRequest? = null,
    onLocateConsumed: (Long) -> Unit = {},
) {
    // 文案先取出来：下面的回调不是 @Composable，取不到 stringResource
    val restartMessage = stringResource(mangaR.string.mangax_restart_effect)

    // 只向详情页内容提供定位目标，根页菜单与左栏标签不会读取到它
    val locateTarget =
        locateRequest
            ?.takeIf { it.tab == tab }
            ?.let { request ->
                SettingsLocateTarget(
                    title = request.targetTitle,
                    sequence = request.sequence,
                    onConsumed = onLocateConsumed,
                )
            }
    CompositionLocalProvider(LocalSettingsLocate provides locateTarget) {
        when (tab) {
            SettingsTab.MINE ->
                SettingsPageFrame(stringResource(tab.titleRes), onBack, embedded) {
                    MineRoute(onLogin = onLogin, scrollState = LocalSettingsPageScroll.current ?: rememberScrollState())
                }
            SettingsTab.ABOUT ->
                SettingPageScaffold(stringResource(tab.titleRes), onBack, embedded) {
                    AboutRoute(onOpenUpdateHistory = onOpenUpdateHistory)
                }
            SettingsTab.INTERFACE ->
                InterfaceSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onChineseConvertChange = { enabled ->
                        MangaXPreferencesConfig.saveChineseConvert(enabled)
                        actions.notify(restartMessage)
                    },
                    onStartPageChange = { index ->
                        MangaXPreferencesConfig.saveStartPage(index)
                    },
                    onFontScaleChange = { interfaceScale, detail ->
                        MangaXPreferencesConfig.saveFontScaleInterface(interfaceScale)
                        MangaXPreferencesConfig.saveFontScaleDetail(detail)
                    },
                    onGridColumnsChange = { columns ->
                        MangaXPreferencesConfig.saveGridColumns(columns)
                    },
                    // 字体段落现在长在「界面」页里：选中与删除同样要重建 Activity，
                    // XML 页面里已建好的 TextView 只有重建才会换字
                    onFontSelected = { actions.restartApp() },
                    onFontNotify = { actions.notify(it) },
                    onResetDefaults = {
                        // 仅重置界面页明确列出的偏好，不清理字体/图片资源与其它页数据
                        MangaXPreferencesConfig.saveChineseConvert(true)
                        MangaXPreferencesConfig.saveStartPage(0)
                        MangaXPreferencesConfig.saveUpdatePrefix(true)
                        MangaXPreferencesConfig.saveCoverOriginal(false)
                        MangaXPreferencesConfig.saveHotAccurateDisplay(false)
                        MangaXPreferencesConfig.saveGridColumns(0)
                        MangaXPreferencesConfig.saveWorkListMask(0)
                        MangaXPreferencesConfig.savePosterCover(true)
                        MangaXPreferencesConfig.saveFontScaleSettings(1.15f)
                        MangaXPreferencesConfig.saveFontScaleInterface(1f)
                        MangaXPreferencesConfig.saveFontScaleDetail(1f)
                        MangaXPreferencesConfig.saveFontFamilyId("system")
                        // 字体族回到系统字体，需要重建一次让 XML 页面同步换字
                        actions.restartApp()
                    },
                )

            SettingsTab.THEME ->
                ThemeSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onDarkModeChange = { mode ->
                        MangaXPreferencesConfig.saveTheme(mode)
                        // 深色模式走 AppCompat 的全局开关：只改 Compose 配色的话，
                        // 退出设置页看到的 XML 页面还是旧模式
                        applyNightMode(mode)
                    },
                    onDynamicColorChange = { enabled ->
                        MangaXPreferencesConfig.saveDynamicColor(enabled)
                        actions.restartApp()
                    },
                    onHighContrastChange = { enabled ->
                        MangaXPreferencesConfig.saveBlackBackground(enabled)
                        actions.restartApp()
                    },
                    onPresetPick = { seed ->
                        MangaXPreferencesConfig.saveThemeSeed(seed)
                        actions.restartApp()
                    },
                    onCustomPick = { argb ->
                        // 自定义色是任意色值：Compose 页面立即按它生成配色，
                        // XML 页面由 MangaXThemeOverlay 吸附到最近一档
                        MangaXPreferencesConfig.saveCustomSeed(argb)
                        actions.restartApp()
                    },
                    onResetDefaults = {
                        // 仅重置主题页偏好：跟随系统并同步 AppCompat，重建一次刷新 XML 页面
                        MangaXPreferencesConfig.saveTheme(0)
                        applyNightMode(0)
                        MangaXPreferencesConfig.saveThemeSeed(MangaXPreferencesConfig.DEFAULT_THEME_SEED)
                        MangaXPreferencesConfig.saveBlackBackground(false)
                        MangaXPreferencesConfig.saveDynamicColor(false)
                        actions.restartApp()
                    },
                )

            SettingsTab.COMIC ->
                ComicSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onResetDefaults = {
                        // 仅重置漫画页偏好与阅读设置，保留小说页专属键和背景图等数据
                        MangaXPreferencesConfig.saveResolution(1500)
                        ReaderSetting.resetComicSettings()
                    },
                )
            SettingsTab.NOVEL ->
                NovelSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onResetDefaults = {
                        // 仅重置小说页展示的阅读设置，保留背景图路径与字体资源
                        ReaderSetting.resetNovelSettings()
                    },
                )
            SettingsTab.SITE ->
                SiteSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onDynamicSiteSelected = onDynamicSiteSelected,
                )
            SettingsTab.PROXY ->
                ProxySettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    onDynamicRouteSelected = onDynamicRouteSelected,
                )

            SettingsTab.UPDATE ->
                UpdateSettingsScreen(
                    embedded = embedded,
                    onBack = onBack,
                    currentVersion = currentVersion,
                    history = history,
                    onRefreshHistory = onRefreshHistory,
                    autoCheckUpdate = autoCheckUpdate,
                    onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                    inAppUpdate = inAppUpdate,
                    onInAppUpdateChange = onInAppUpdateChange,
                    onCheckUpdate = onCheckUpdate,
                    updateCheck = updateCheck,
                    lastCheck = lastCheck,
                )

            SettingsTab.STORAGE ->
                StorageSettingsScreen(
                    isClearing = isClearing,
                    embedded = embedded,
                    onBack = onBack,
                    onClearComic = { actions.clearComicCache() },
                    onClearNovel = { actions.clearNovelCache() },
                )

            SettingsTab.BACKUP ->
                BackupSettingsScreen(
                    onBack = onBack,
                    onRestartApp = { actions.restartApp() },
                    embedded = embedded,
                )
        }
    }
}
