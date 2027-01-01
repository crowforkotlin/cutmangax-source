package com.crow.module_main.ui.compose.settings

import com.crow.base.R as UiR
import com.crow.module_main.R as MainR

/** 一级菜单与搜索共用入口标识，避免单双栏的路由顺序分离。 */
internal enum class SettingsMenuItem(
    val tab: SettingsTab?,
    private val actionTitleRes: Int = 0,
    val keywords: List<Int> = emptyList(),
) {
    MINE(null, UiR.string.base_ui_mine),
    INTERFACE(
        SettingsTab.INTERFACE,
        keywords = listOf(UiR.string.base_ui_interface, UiR.string.base_ui_font_size, UiR.string.base_ui_font),
    ),
    THEME(SettingsTab.THEME, keywords = listOf(UiR.string.base_ui_dark_mode, UiR.string.base_ui_custom_color)),
    COMIC(SettingsTab.COMIC, keywords = listOf(MainR.string.settings_search_keywords_comic)),
    NOVEL(SettingsTab.NOVEL, keywords = listOf(MainR.string.settings_search_keywords_novel)),
    SITE(SettingsTab.SITE, keywords = listOf(UiR.string.base_ui_sites, UiR.string.base_ui_server_title)),
    PROXY(SettingsTab.PROXY, keywords = listOf(UiR.string.base_ui_proxy, UiR.string.base_ui_proxy_title)),
    STORAGE(
        SettingsTab.STORAGE,
        keywords =
            listOf(
                UiR.string.base_ui_cache,
                UiR.string.base_ui_storage,
                UiR.string.base_ui_image_cache,
                MainR.string.settings_menu_storage_keyword,
            ),
    ),
    BACKUP(
        SettingsTab.BACKUP,
        keywords = listOf(UiR.string.base_ui_export, UiR.string.base_ui_restore, MainR.string.settings_menu_storage_keyword),
    ),
    UPDATE(
        SettingsTab.UPDATE,
        keywords = listOf(UiR.string.base_action_check_update, UiR.string.base_action_auto_update),
    ),
    ABOUT(null, UiR.string.base_ui_about),
    ;

    val titleRes get() = tab?.titleRes ?: actionTitleRes
}

internal data class SettingsMenuGroup(
    val titleRes: Int,
    val entries: List<SettingsMenuItem>,
    val aliases: List<Int> = emptyList(),
)

internal fun settingsMenuGroups(showMine: Boolean): List<SettingsMenuGroup> =
    listOfNotNull(
        if (showMine) SettingsMenuGroup(UiR.string.base_ui_account, listOf(SettingsMenuItem.MINE)) else null,
        SettingsMenuGroup(
            MainR.string.settings_menu_appearance,
            listOf(SettingsMenuItem.INTERFACE, SettingsMenuItem.THEME),
            listOf(UiR.string.base_ui_app_ui),
        ),
        SettingsMenuGroup(UiR.string.base_ui_reading, listOf(SettingsMenuItem.COMIC, SettingsMenuItem.NOVEL)),
        SettingsMenuGroup(MainR.string.settings_menu_network, listOf(SettingsMenuItem.SITE, SettingsMenuItem.PROXY)),
        SettingsMenuGroup(MainR.string.settings_menu_data, listOf(SettingsMenuItem.STORAGE, SettingsMenuItem.BACKUP)),
        SettingsMenuGroup(UiR.string.base_ui_app, listOf(SettingsMenuItem.UPDATE, SettingsMenuItem.ABOUT)),
    )
