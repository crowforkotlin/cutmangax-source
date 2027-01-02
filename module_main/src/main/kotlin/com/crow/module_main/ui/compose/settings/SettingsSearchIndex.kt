package com.crow.module_main.ui.compose.settings

import android.content.Context
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.base.R as UiR
import com.crow.module_book.R as bookR
import com.crow.module_main.R as MainR

/**
 * 静态设置资源表的一项。
 *
 * 只保存资源 ID 与定位关系，不保存已解析文案：当前语言由页面读取时决定，
 * 无搜索时也不会构建任何字符串索引。
 *
 * @param dependencyKey 条件隐藏时回退到的控制行键，同时用于结果说明依赖
 * @param locateKey 需要定位到其它行（如信息栏子项定位到信息栏）时的目标行键
 * @param trimTitleStart 与控件展示标题一致地去掉资源文案开头的 '>' 和空格
 */
internal data class SettingsSearchItem(
    val key: String,
    val tab: SettingsTab,
    val titleRes: Int,
    val aliasesRes: List<Int> = emptyList(),
    val sectionTitleRes: Int? = null,
    val dependencyKey: String? = null,
    val locateKey: String? = null,
    val trimTitleStart: Boolean = false,
)

/** 搜索命中的具体控件结果，标题为主、页面/依赖说明为副标题 */
internal data class SettingsSearchResult(
    val tab: SettingsTab,
    val itemKey: String,
    val title: String,
    val description: String,
)

private fun item(
    tab: SettingsTab,
    key: String,
    titleRes: Int,
    sectionTitleRes: Int? = null,
    aliasesRes: List<Int> = emptyList(),
    dependencyKey: String? = null,
    locateKey: String? = null,
    trimTitleStart: Boolean = false,
): SettingsSearchItem =
    SettingsSearchItem(
        key = key,
        tab = tab,
        titleRes = titleRes,
        aliasesRes = aliasesRes,
        sectionTitleRes = sectionTitleRes,
        dependencyKey = dependencyKey,
        locateKey = locateKey,
        trimTitleStart = trimTitleStart,
    )

/** 各设置页实际控件与分组标题的静态资源表，顺序与界面展示一致 */
internal val settingsSearchItemsByTab: Map<SettingsTab, List<SettingsSearchItem>> =
    run {
        val interfaceTab = SettingsTab.INTERFACE
        val themeTab = SettingsTab.THEME
        val comicTab = SettingsTab.COMIC
        val novelTab = SettingsTab.NOVEL
        val siteTab = SettingsTab.SITE
        val proxyTab = SettingsTab.PROXY
        val storageTab = SettingsTab.STORAGE
        val backupTab = SettingsTab.BACKUP
        val updateTab = SettingsTab.UPDATE
        mapOf(
            // 账号操作随登录态互斥，只索引始终可用的菜单入口。
            SettingsTab.MINE to emptyList(),
            interfaceTab to
                listOf(
                    item(
                        interfaceTab,
                        "base_ui_start",
                        MainR.string.settings_group_start_shelf,
                        aliasesRes = listOf(UiR.string.base_ui_start),
                    ),
                    item(interfaceTab, "base_ui_start_page", UiR.string.base_ui_start_page, MainR.string.settings_group_start_shelf),
                    item(interfaceTab, "base_ui_recent_first", UiR.string.base_ui_recent_first, MainR.string.settings_group_start_shelf),
                    item(interfaceTab, "base_ui_display", UiR.string.base_ui_display),
                    item(interfaceTab, "base_ui_simplify", UiR.string.base_ui_simplify, UiR.string.base_ui_display),
                    item(interfaceTab, "base_ui_original", UiR.string.base_ui_original, UiR.string.base_ui_display),
                    item(interfaceTab, "base_ui_exact", UiR.string.base_ui_exact, UiR.string.base_ui_display),
                    item(
                        interfaceTab,
                        "settings_cover_style",
                        MainR.string.settings_cover_style,
                        UiR.string.base_ui_display,
                        aliasesRes = listOf(MainR.string.settings_cover_poster, MainR.string.settings_cover_classic),
                    ),
                    item(
                        interfaceTab,
                        "base_ui_columns",
                        MainR.string.settings_grid_columns,
                        UiR.string.base_ui_display,
                        aliasesRes = listOf(UiR.string.base_ui_columns),
                    ),
                    item(interfaceTab, "base_ui_font", UiR.string.base_ui_font),
                    item(
                        interfaceTab,
                        "settings_interface_font_size",
                        MainR.string.settings_interface_font_size,
                        UiR.string.base_ui_font,
                        aliasesRes = listOf(UiR.string.base_ui_font_size),
                    ),
                    item(
                        interfaceTab,
                        "base_ui_detail_size",
                        UiR.string.base_ui_detail_size,
                        UiR.string.base_ui_font,
                        aliasesRes = listOf(UiR.string.base_ui_font_size),
                    ),
                    item(interfaceTab, "base_ui_font_import", UiR.string.base_ui_font_import, UiR.string.base_ui_font),
                ),
            themeTab to
                listOf(
                    item(themeTab, "base_ui_dark_mode", UiR.string.base_ui_dark_mode),
                    item(themeTab, "base_ui_dynamic", UiR.string.base_ui_dynamic),
                    item(themeTab, "base_ui_contrast", UiR.string.base_ui_contrast),
                    item(
                        themeTab,
                        "base_ui_palette",
                        UiR.string.base_ui_palette,
                        aliasesRes = listOf(UiR.string.base_ui_custom_color),
                    ),
                ),
            comicTab to
                listOf(
                    item(comicTab, "book_image", bookR.string.book_image),
                    item(comicTab, "book_resolution", bookR.string.book_resolution, bookR.string.book_image),
                    item(
                        comicTab,
                        "book_prefetch_count",
                        bookR.string.book_prefetch_count,
                        bookR.string.book_image,
                        trimTitleStart = true,
                    ),
                    item(comicTab, "book_reader_group_read", bookR.string.book_reader_group_read),
                    item(
                        comicTab,
                        "book_read_direction",
                        bookR.string.book_read_direction,
                        bookR.string.book_reader_group_read,
                    ),
                    item(
                        comicTab,
                        "book_reader_first_page_alone",
                        bookR.string.book_reader_first_page_alone,
                        bookR.string.book_reader_group_read,
                        dependencyKey = "book_read_direction",
                    ),
                    item(comicTab, "book_reader_group_click", bookR.string.book_reader_group_click),
                    item(
                        comicTab,
                        "book_reader_volume_key_page",
                        bookR.string.book_reader_volume_key_page,
                        bookR.string.book_reader_group_click,
                    ),
                    item(
                        comicTab,
                        "book_reader_reverse_volume_key_page",
                        bookR.string.book_reader_reverse_volume_key_page,
                        bookR.string.book_reader_group_click,
                        aliasesRes = listOf(MainR.string.settings_search_volume_reverse_keywords),
                    ),
                    item(
                        comicTab,
                        "book_reader_area_mode",
                        bookR.string.book_reader_area_mode,
                        bookR.string.book_reader_group_click,
                    ),
                    item(
                        comicTab,
                        "book_reader_area_center_width",
                        bookR.string.book_reader_area_center_width,
                        bookR.string.book_reader_group_click,
                        dependencyKey = "book_reader_area_mode",
                    ),
                    item(
                        comicTab,
                        "book_reader_page_animation",
                        bookR.string.book_reader_page_animation,
                        bookR.string.book_reader_group_click,
                        dependencyKey = "book_reader_area_mode",
                    ),
                    item(
                        comicTab,
                        "book_reader_turn_page_distance",
                        bookR.string.book_reader_turn_page_distance,
                        bookR.string.book_reader_group_click,
                        dependencyKey = "book_reader_area_mode",
                    ),
                    item(
                        comicTab,
                        "book_custom_pixel",
                        bookR.string.book_custom_pixel,
                        bookR.string.book_reader_group_click,
                        dependencyKey = "book_reader_turn_page_distance",
                    ),
                    item(comicTab, "settings_group_reading_assist", MainR.string.settings_group_reading_assist),
                    item(
                        comicTab,
                        "book_reader_keep_screen_on",
                        bookR.string.book_reader_keep_screen_on,
                        MainR.string.settings_group_reading_assist,
                    ),
                    item(
                        comicTab,
                        "book_reader_break_reminder",
                        bookR.string.book_reader_break_reminder,
                        MainR.string.settings_group_reading_assist,
                    ),
                    item(comicTab, "book_reader_group_display", bookR.string.book_reader_group_display),
                    item(
                        comicTab,
                        "book_reader_brightness",
                        bookR.string.book_reader_brightness,
                        bookR.string.book_reader_group_display,
                    ),
                    item(
                        comicTab,
                        "book_reader_theme",
                        bookR.string.book_reader_theme,
                        bookR.string.book_reader_group_display,
                    ),
                    item(
                        comicTab,
                        "book_reader_device_direction",
                        bookR.string.book_reader_device_direction,
                        bookR.string.book_reader_group_display,
                    ),
                    item(
                        comicTab,
                        "book_reader_info_bar",
                        bookR.string.book_reader_info_bar,
                        bookR.string.book_reader_group_display,
                    ),
                    item(
                        comicTab,
                        "book_reader_info_page",
                        bookR.string.book_reader_info_page,
                        bookR.string.book_reader_group_display,
                        locateKey = "book_reader_info_bar",
                    ),
                    item(
                        comicTab,
                        "book_reader_info_time",
                        bookR.string.book_reader_info_time,
                        bookR.string.book_reader_group_display,
                        locateKey = "book_reader_info_bar",
                    ),
                    item(
                        comicTab,
                        "book_reader_info_progress",
                        bookR.string.book_reader_info_progress,
                        bookR.string.book_reader_group_display,
                        locateKey = "book_reader_info_bar",
                    ),
                    item(
                        comicTab,
                        "book_reader_info_chapter",
                        bookR.string.book_reader_info_chapter,
                        bookR.string.book_reader_group_display,
                        locateKey = "book_reader_info_bar",
                    ),
                ),
            novelTab to
                listOf(
                    item(
                        novelTab,
                        "base_ui_turn",
                        bookR.string.book_reader_group_read,
                        aliasesRes = listOf(UiR.string.base_ui_turn),
                    ),
                    item(
                        novelTab,
                        "base_ui_mode",
                        UiR.string.base_ui_mode,
                        bookR.string.book_reader_group_read,
                    ),
                    item(
                        novelTab,
                        "base_ui_dual",
                        UiR.string.base_ui_dual,
                        bookR.string.book_reader_group_read,
                        dependencyKey = "base_ui_mode",
                    ),
                    item(
                        novelTab,
                        "book_novel_dual_half_page",
                        bookR.string.book_novel_dual_half_page,
                        bookR.string.book_reader_group_read,
                        aliasesRes = listOf(bookR.string.book_novel_dual_half_page_hint),
                        dependencyKey = "base_ui_dual",
                    ),
                    item(
                        novelTab,
                        "base_ui_lines",
                        UiR.string.base_ui_lines,
                        bookR.string.book_reader_group_read,
                        dependencyKey = "base_ui_mode",
                    ),
                    item(novelTab, "book_reader_group_click", bookR.string.book_reader_group_click),
                    item(novelTab, "base_ui_tap_turn", UiR.string.base_ui_tap_turn, bookR.string.book_reader_group_click),
                    item(
                        novelTab,
                        "base_ui_volume_turn",
                        bookR.string.book_reader_volume_key_page,
                        bookR.string.book_reader_group_click,
                        aliasesRes = listOf(UiR.string.base_ui_volume_turn),
                    ),
                    item(
                        novelTab,
                        "book_reader_reverse_volume_key_page",
                        bookR.string.book_reader_reverse_volume_key_page,
                        bookR.string.book_reader_group_click,
                        aliasesRes = listOf(MainR.string.settings_search_volume_reverse_keywords),
                    ),
                    item(novelTab, "settings_group_reading_assist", MainR.string.settings_group_reading_assist),
                    item(
                        novelTab,
                        "book_reader_keep_screen_on",
                        bookR.string.book_reader_keep_screen_on,
                        MainR.string.settings_group_reading_assist,
                    ),
                    item(
                        novelTab,
                        "book_reader_break_reminder",
                        bookR.string.book_reader_break_reminder,
                        MainR.string.settings_group_reading_assist,
                    ),
                    item(novelTab, "base_ui_layout", UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_text_size", UiR.string.base_ui_text_size, UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_line_height", UiR.string.base_ui_line_height, UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_paragraph", UiR.string.base_ui_paragraph, UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_margin", UiR.string.base_ui_margin, UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_indent", UiR.string.base_ui_indent, UiR.string.base_ui_layout),
                    item(novelTab, "base_ui_justify", UiR.string.base_ui_justify, UiR.string.base_ui_layout),
                    item(
                        novelTab,
                        "book_novel_auto_format",
                        bookR.string.book_novel_auto_format,
                        UiR.string.base_ui_layout,
                        aliasesRes = listOf(bookR.string.book_novel_auto_format_hint),
                    ),
                    item(novelTab, "base_ui_display", UiR.string.base_ui_display),
                    item(
                        novelTab,
                        "base_ui_reader_theme",
                        UiR.string.base_ui_reader_theme,
                        UiR.string.base_ui_display,
                    ),
                ),
            siteTab to
                listOf(
                    item(siteTab, "base_ui_server_source", UiR.string.base_ui_server_source),
                    item(siteTab, "base_ui_server_current", UiR.string.base_ui_server_current),
                    item(siteTab, "base_ui_server_detail", UiR.string.base_ui_server_detail),
                ),
            proxyTab to
                listOf(
                    item(proxyTab, "base_ui_route", UiR.string.base_ui_route),
                    item(proxyTab, "base_ui_custom_api", UiR.string.base_ui_custom_api),
                    item(proxyTab, "base_ui_custom_key", UiR.string.base_ui_custom_key),
                    item(proxyTab, "base_ui_address", UiR.string.base_ui_address),
                ),
            storageTab to
                listOf(
                    item(storageTab, "base_ui_clear_comic", UiR.string.base_ui_clear_comic),
                    item(storageTab, "base_ui_clear_novel", UiR.string.base_ui_clear_novel),
                    item(storageTab, "base_ui_clear_image_cache", UiR.string.base_ui_clear_image_cache),
                    item(
                        storageTab,
                        "image_cache_cleanup_threshold",
                        MainR.string.image_cache_cleanup_threshold_title,
                    ),
                    item(
                        storageTab,
                        "image_cache_cleanup_period",
                        MainR.string.image_cache_cleanup_period_title,
                    ),
                ),
            backupTab to
                listOf(
                    item(backupTab, "base_ui_local_json", UiR.string.base_ui_local_json),
                    item(backupTab, "base_ui_export", UiR.string.base_ui_export),
                    item(backupTab, "base_ui_restore", UiR.string.base_ui_restore),
                    item(backupTab, "base_ui_dav", UiR.string.base_ui_dav),
                    item(backupTab, "auto_backup_title", MainR.string.auto_backup_title),
                    item(backupTab, "auto_backup_enable", MainR.string.auto_backup_enable),
                    item(backupTab, "auto_backup_interval_title", MainR.string.auto_backup_interval_title),
                    item(backupTab, "auto_backup_cloud_title", MainR.string.auto_backup_cloud_title),
                    item(
                        backupTab,
                        "auto_backup_cloud_enable",
                        MainR.string.auto_backup_cloud_enable,
                        MainR.string.auto_backup_cloud_title,
                        aliasesRes = listOf(MainR.string.auto_backup_cloud_enable_summary),
                    ),
                ),
            updateTab to
                listOf(
                    item(
                        updateTab,
                        "base_action_current_version",
                        UiR.string.base_action_current_version,
                        aliasesRes = listOf(UiR.string.base_action_check_update),
                    ),
                    item(updateTab, "base_action_auto_update", UiR.string.base_action_auto_update),
                    item(updateTab, "base_action_in_app_update", UiR.string.base_action_in_app_update),
                    item(updateTab, "base_action_changes", UiR.string.base_action_changes),
                ),
            SettingsTab.ABOUT to
                listOf(
                    item(SettingsTab.ABOUT, "main_about_project", MainR.string.main_about_project),
                    item(SettingsTab.ABOUT, "main_about_version_history", MainR.string.main_about_version_history),
                    item(SettingsTab.ABOUT, "main_about_feedback", MainR.string.main_about_feedback),
                    item(SettingsTab.ABOUT, "main_about_community", MainR.string.main_about_community),
                ),
        )
    }

private fun SettingsSearchItem.resolvedTitle(resolveString: (Int) -> String): String =
    resolveString(titleRes).let { raw -> if (trimTitleStart) raw.trimStart('>', ' ') else raw }

private fun SettingsSearchItem.resolvedTitle(context: Context): String = resolvedTitle { resId -> context.getString(resId) }

private fun isSettingsItemVisible(item: SettingsSearchItem): Boolean =
    when (item.key) {
        "book_reader_first_page_alone" -> {
            val mode = ReaderSetting.mReaderMode
            mode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR ||
                mode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL
        }

        "book_reader_area_center_width",
        "book_reader_page_animation",
        "book_reader_turn_page_distance",
        -> ReaderSetting.mReaderArea != ComicCategories.CLOSE

        "book_custom_pixel" ->
            ReaderSetting.mReaderArea != ComicCategories.CLOSE &&
                ReaderSetting.mReaderScrollMode == ComicCategories.SCROLL_CUSTOM

        "book_novel_dual_half_page" -> ReaderSetting.mNovelPaged && ReaderSetting.mNovelDualColumn
        "base_ui_dual" -> ReaderSetting.mNovelPaged
        "base_ui_lines" -> !ReaderSetting.mNovelPaged
        else -> true
    }

/** 条件隐藏项沿依赖链回退到当前可见的控制行，信息栏子项固定定位到信息栏行 */
internal fun resolveEffectiveSettingsItem(
    tab: SettingsTab,
    item: SettingsSearchItem,
    isVisible: (SettingsSearchItem) -> Boolean = ::isSettingsItemVisible,
): SettingsSearchItem {
    val tabItems = settingsSearchItemsByTab[tab].orEmpty()
    var current = item
    val visited = HashSet<String>()
    while (visited.add(current.key)) {
        current.locateKey?.let { locateKey ->
            return tabItems.firstOrNull { it.key == locateKey } ?: current
        }
        if (isVisible(current)) return current
        val dependencyKey = current.dependencyKey ?: return current
        current = tabItems.firstOrNull { it.key == dependencyKey } ?: return current
    }
    return current
}

/** 点击结果时解析真正要定位的行标题，限定在目标页内 */
internal fun resolveSettingsLocateTitle(
    context: Context,
    tab: SettingsTab,
    itemKey: String,
): String {
    val item = settingsSearchItemsByTab[tab]?.firstOrNull { it.key == itemKey } ?: return itemKey
    return resolveEffectiveSettingsItem(tab, item).resolvedTitle(context)
}

/**
 * 按当前语言预解析全部控件条目，只在非空查询进入且上下文/配置变化时构建一次。
 *
 * 条件子项仅在实际回退或定位到其它行时附带依赖说明，可见项不再重复说明依赖自身。
 */
internal fun buildSettingsSearchEntries(
    resolveString: (Int) -> String,
    formatString: (Int, String) -> String = { resId, arg -> resolveString(resId).format(arg) },
    isVisible: (SettingsSearchItem) -> Boolean = ::isSettingsItemVisible,
): List<SettingsSearchEntry> {
    val entries = ArrayList<SettingsSearchEntry>(settingsSearchItemsByTab.values.sumOf { it.size })
    settingsSearchItemsByTab.forEach { (tab, items) ->
        val pageTitle = resolveString(tab.titleRes)
        val resolvedTitles = HashMap<String, String>(items.size)
        items.forEach { item ->
            resolvedTitles[item.key] = item.resolvedTitle(resolveString)
        }
        items.forEach { item ->
            val title = resolvedTitles.getValue(item.key)
            val sectionTitle = item.sectionTitleRes?.let(resolveString)
            val aliases =
                if (item.aliasesRes.isEmpty()) {
                    emptyList()
                } else {
                    item.aliasesRes.map(resolveString)
                }
            val effective = resolveEffectiveSettingsItem(tab, item, isVisible)
            val description =
                if (effective.key != item.key) {
                    // 仅实际定位到其它行才展示依赖说明，避免可见项重复说明依赖自身
                    val dependencyTitle = resolvedTitles[effective.key] ?: effective.resolvedTitle(resolveString)
                    val dependencyText = formatString(MainR.string.settings_search_dependency, dependencyTitle)
                    "$pageTitle · $dependencyText"
                } else {
                    pageTitle
                }
            entries +=
                SettingsSearchEntry(
                    key = item.key,
                    tab = tab,
                    pageTitle = pageTitle,
                    sectionTitle = sectionTitle,
                    title = title,
                    aliases = aliases,
                    description = description,
                )
        }
    }
    return entries
}

/** 按已拆分词单次遍历本地化条目生成结果，空白词直接返回空列表 */
internal fun searchSettingsControls(
    entries: List<SettingsSearchEntry>,
    tokens: List<String>,
): List<SettingsSearchResult> {
    if (tokens.isEmpty()) return emptyList()
    return entries.mapNotNull { entry ->
        val matched =
            SettingsSearchMatcher.matchesItem(
                tokens = tokens,
                pageTitle = entry.pageTitle,
                sectionTitle = entry.sectionTitle,
                title = entry.title,
                aliases = entry.aliases,
            )
        if (!matched) return@mapNotNull null
        SettingsSearchResult(
            tab = entry.tab,
            itemKey = entry.key,
            title = entry.title,
            description = entry.description.ifEmpty { entry.pageTitle },
        )
    }
}

/** 非空查询才解析当前语言文案并匹配，空白查询直接返回空列表 */
internal fun searchSettingsControls(
    context: Context,
    query: String,
): List<SettingsSearchResult> {
    val tokens = SettingsSearchMatcher.tokenize(query)
    if (tokens.isEmpty()) return emptyList()
    val entries =
        buildSettingsSearchEntries(
            resolveString = { resId -> context.getString(resId) },
            formatString = { resId, arg -> context.getString(resId, arg) },
        )
    return searchSettingsControls(entries, tokens)
}
