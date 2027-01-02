package com.crow.module_main.ui.compose.settings

import com.crow.base.tools.extensions.WindowSizeClass

internal const val SETTINGS_VERSION_HISTORY = "ABOUT/history"

/** 版本历史是「关于」的下一级，切换窗口宽度时仍要保留它和所属菜单。 */
internal fun settingsSelectedTab(destination: String): SettingsTab? =
    if (destination == SETTINGS_VERSION_HISTORY) SettingsTab.ABOUT else SettingsTab.entries.firstOrNull { it.name == destination }

internal fun settingsParent(destination: String): String = if (destination == SETTINGS_VERSION_HISTORY) SettingsTab.ABOUT.name else ""

/** 双栏需要容纳菜单与详情，宽度以设置页实际获得的空间为准。 */
internal fun settingsUsesTwoPanes(widthDp: Float): Boolean = widthDp >= WindowSizeClass.WIDTH_MEDIUM

/** 双栏在根页内展示选中项，只有单栏需要进入可返回的子页。 */
internal fun settingsSinglePaneTab(
    twoPane: Boolean,
    selectedTab: SettingsTab?,
): SettingsTab? = selectedTab.takeUnless { twoPane }
