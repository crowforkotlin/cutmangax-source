package com.crow.module_main.ui.compose.settings

import com.crow.base.tools.extensions.WindowSizeClass

/** 双栏需要容纳菜单与详情，宽度以设置页实际获得的空间为准。 */
internal fun settingsUsesTwoPanes(widthDp: Float): Boolean = widthDp >= WindowSizeClass.WIDTH_MEDIUM

/** 双栏在根页内展示选中项，只有单栏需要进入可返回的子页。 */
internal fun settingsSinglePaneTab(
    twoPane: Boolean,
    selectedTab: SettingsTab?,
): SettingsTab? = selectedTab.takeUnless { twoPane }
