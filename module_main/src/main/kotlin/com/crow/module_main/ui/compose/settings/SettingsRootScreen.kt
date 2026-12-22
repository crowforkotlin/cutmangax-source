package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 双栏布局的宽度阈值。
 *
 * 600dp 是 Material 3 的 compact → medium 分界，也是
 * ListDetailPaneScaffold 默认从单页切成双页的位置：手机竖屏（360~430dp）留在单栏，
 * 手机横屏（640dp 以上）和平板进入双栏。
 */
private const val TWO_PANE_MIN_WIDTH_DP = 600

/**
 * 设置根页（Compose 版）。
 *
 * 布局：
 * - 窄屏（< 600dp）：单栏列表，点条目跳到独立的二级页，导航方式与原来一致；
 * - 宽屏（>= 600dp）：左右两栏，左栏是一级菜单（可选中），右栏直接渲染选中的
 *   二级页，不再发生导航跳转；右栏是带左侧圆角的卡片，与左栏区分层次。
 *
 * 没有引入 material3-adaptive / window-size-class 依赖：本 app 没有覆盖
 * LocalDensity，`LocalConfiguration.screenWidthDp` 就是组合里的真实可用宽度，
 * 用它判断和用 WindowSizeClass 等价，还少一个依赖。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRootScreen(
    onBack: () -> Unit,
    onOpenInterface: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenSite: () -> Unit,
    onOpenProxy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onOpenAbout: () -> Unit,
    /** 软件更新页：检查更新与版本历史都收在里面 */
    onOpenUpdate: () -> Unit,
    onOpenComicSettings: () -> Unit,
    onOpenNovelSettings: () -> Unit,
    /** 账号页（我的）：侧滑栏移除后，登出等操作只能从这里进 */
    onOpenMine: () -> Unit = {},
    /** 是否已登录：未登录时不显示账号入口，点头像会先去登录页 */
    showMine: Boolean = false,
    /**
     * 宽屏右栏要渲染的二级页。
     *
     * 由宿主提供：二级页的回调要重建 Activity、弹 toast、读数据库，
     * 这些能力只有 Fragment 有。窄屏不会调用它（走导航）。
     */
    detailContent: @Composable (SettingsTab) -> Unit = {},
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val twoPane = screenWidthDp >= TWO_PANE_MIN_WIDTH_DP

    // 左栏选中项存名字而不是枚举：进程被回收后恢复时，如果新版本删过条目，
    // valueOf 会抛异常，firstOrNull 只会退回默认项。
    var selectedTabName by rememberSaveable { mutableStateOf(SettingsTab.INTERFACE.name) }
    val selectedTab = SettingsTab.entries.firstOrNull { it.name == selectedTabName } ?: SettingsTab.INTERFACE

    val sections =
        buildSettingsMenu(
            onOpenInterface = onOpenInterface,
            onOpenTheme = onOpenTheme,
            onOpenComicSettings = onOpenComicSettings,
            onOpenNovelSettings = onOpenNovelSettings,
            onOpenSite = onOpenSite,
            onOpenProxy = onOpenProxy,
            onOpenStorage = onOpenStorage,
            onOpenBackup = onOpenBackup,
            onOpenUpdate = onOpenUpdate,
            onOpenAbout = onOpenAbout,
            onOpenMine = onOpenMine,
            showMine = showMine,
        )

    if (twoPane) {
        SettingsTwoPaneLayout(
            sections = sections,
            selectedTab = selectedTab,
            onSelectTab = { selectedTabName = it.name },
            onBack = onBack,
            detailContent = detailContent,
        )
    } else {
        SettingsSinglePaneLayout(sections = sections, onBack = onBack)
    }
}

/**
 * 一级菜单的一条。
 *
 * [mTab] 非空表示这是"设置子页"：宽屏时选中它、右栏渲染；
 * 为空表示动作或独立页面（关于），
 * 两种布局下都走原来的 [mOnClick]。
 */
private data class SettingsMenuEntry(
    val mTitle: String,
    val mTab: SettingsTab?,
    /** 标题左侧图标；为空则该行不占图标位，缩进与原来一致 */
    val mIcon: ImageVector?,
    val mOnClick: () -> Unit,
)

/** 一级菜单的一个分类 */
private data class SettingsMenuSection(
    val mTitle: String,
    val mEntries: List<SettingsMenuEntry>,
)

/**
 * 一级菜单数据。
 *
 * 窄屏列表与宽屏左栏共用这一份：两套布局各写一遍条目顺序，
 * 早晚会出现"横屏少了某一项"。
 */
@Composable
private fun buildSettingsMenu(
    onOpenInterface: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenComicSettings: () -> Unit,
    onOpenNovelSettings: () -> Unit,
    onOpenSite: () -> Unit,
    onOpenProxy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenAbout: () -> Unit,
    /** 账号页（我的）：侧滑栏移除后，登出等操作只能从这里进 */
    onOpenMine: () -> Unit,
    /** 是否已登录：未登录时不显示账号入口，点头像会先去登录页 */
    showMine: Boolean = false,
): List<SettingsMenuSection> =
    listOfNotNull(
        // 账号放在最前：登出、个人信息都在这页，侧滑栏没了之后这是唯一入口
        if (showMine) {
            SettingsMenuSection(
                mTitle = uiString(UiR.string.base_ui_account),
                mEntries =
                    listOf(
                        SettingsMenuEntry(uiString(UiR.string.base_ui_mine), null, Icons.Filled.AccountCircle, onOpenMine),
                    ),
            )
        } else {
            null
        },
        SettingsMenuSection(
            mTitle = uiString(UiR.string.base_ui_app_ui),
            mEntries =
                listOf(
                    SettingsMenuEntry(uiString(UiR.string.base_ui_interface), SettingsTab.INTERFACE, Icons.Filled.Tune, onOpenInterface),
                    SettingsMenuEntry(uiString(UiR.string.base_ui_theme), SettingsTab.THEME, Icons.Filled.Palette, onOpenTheme),
                ),
        ),
        SettingsMenuSection(
            mTitle = uiString(UiR.string.base_ui_reading),
            mEntries =
                listOf(
                    SettingsMenuEntry(
                        uiString(UiR.string.base_ui_comic),
                        SettingsTab.COMIC,
                        Icons.AutoMirrored.Filled.MenuBook,
                        onOpenComicSettings,
                    ),
                    SettingsMenuEntry(uiString(UiR.string.base_ui_novel), SettingsTab.NOVEL, Icons.Filled.AutoStories, onOpenNovelSettings),
                ),
        ),
        SettingsMenuSection(
            mTitle = uiString(UiR.string.base_ui_network),
            mEntries =
                listOf(
                    SettingsMenuEntry(uiString(UiR.string.base_ui_sites), SettingsTab.SITE, Icons.Filled.Dns, onOpenSite),
                    SettingsMenuEntry(
                        uiString(UiR.string.base_ui_proxy),
                        SettingsTab.PROXY,
                        Icons.AutoMirrored.Filled.AltRoute,
                        onOpenProxy,
                    ),
                    SettingsMenuEntry(uiString(UiR.string.base_ui_cache), SettingsTab.STORAGE, Icons.Filled.Storage, onOpenStorage),
                    SettingsMenuEntry(uiString(UiR.string.base_ui_backup), SettingsTab.BACKUP, Icons.Filled.CloudSync, onOpenBackup),
                ),
        ),
        SettingsMenuSection(
            mTitle = uiString(UiR.string.base_ui_app),
            mEntries =
                listOf(
                    // 检查更新与版本历史合成一页：一个问"有没有新版"，一个看"这版改了什么"，
                    // 拆成两个同级条目只会让人分不清该点哪个
                    SettingsMenuEntry(
                        uiString(UiR.string.base_action_software_update),
                        SettingsTab.UPDATE,
                        Icons.Filled.Update,
                        onOpenUpdate,
                    ),
                    SettingsMenuEntry(uiString(UiR.string.base_ui_about), null, Icons.Filled.Info, onOpenAbout),
                ),
        ),
    )

/** 窄屏：单栏列表，点击进二级页（与改造前的行为一致） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSinglePaneLayout(
    sections: List<SettingsMenuSection>,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_settings),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                // 单栏没有双栏那条左栏返回箭头，顶栏必须自己给一个出口：
                // 设置页是整屏目的地，只靠系统返回键的话，用户找不到可见的退出方式
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            sections.forEach { section ->
                SettingSectionTitle(section.mTitle)
                section.mEntries.forEach { entry ->
                    SettingRow(title = entry.mTitle, showArrow = false, icon = entry.mIcon, onClick = entry.mOnClick)
                }
            }
        }
    }
}

/**
 * 宽屏：左栏一级菜单（可选中）+ 右栏选中的二级页。
 *
 * 右栏单独画一条标题栏（当前条目名），且不画返回箭头：双栏模式下没有"返回列表"
 * 这个动作，箭头只会让用户以为点它会回到左栏。左栏顶栏保留返回箭头，用来退出设置页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTwoPaneLayout(
    sections: List<SettingsMenuSection>,
    selectedTab: SettingsTab,
    onSelectTab: (SettingsTab) -> Unit,
    onBack: () -> Unit,
    detailContent: @Composable (SettingsTab) -> Unit,
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // 左栏宽度：足够宽时给固定列宽，接近 600dp 时按比例收，保证右栏还放得下内容
    val leftPaneWidth =
        when {
            screenWidthDp >= 1000 -> 360.dp
            screenWidthDp >= 840 -> 300.dp
            else -> (screenWidthDp * 0.38f).dp
        }

    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier =
                Modifier
                    .width(leftPaneWidth)
                    .fillMaxHeight(),
        ) {
            TopAppBar(
                title = {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_settings),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
            ) {
                sections.forEach { section ->
                    SettingSectionTitle(section.mTitle)
                    section.mEntries.forEach { entry ->
                        val tab = entry.mTab
                        if (tab == null) {
                            SettingRow(title = entry.mTitle, showArrow = false, icon = entry.mIcon, onClick = entry.mOnClick)
                        } else {
                            SettingNavRow(
                                title = entry.mTitle,
                                icon = entry.mIcon,
                                selected = tab == selectedTab,
                                onClick = { onSelectTab(tab) },
                            )
                        }
                    }
                }
            }
        }

        // 右栏做成卡片：左侧圆角 + 低一档的容器色，把"菜单"和"内容"分开。
        // 右端不圆角，避免贴着屏幕边缘留出一条缝。
        Surface(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = uiString(selectedTab.titleRes),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                Box(Modifier.weight(1f)) {
                    detailContent(selectedTab)
                }
            }
        }
    }
}
