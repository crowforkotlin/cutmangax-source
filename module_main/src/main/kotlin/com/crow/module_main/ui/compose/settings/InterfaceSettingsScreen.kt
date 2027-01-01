package com.crow.module_main.ui.compose.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crow.mangax.model.MangaXPreferencesConfig
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.module_main.R as MainR

/**
 * 界面设置中的启动、显示和字体选项。
 */
@Composable
fun InterfaceSettingsScreen(
    onBack: () -> Unit,
    onChineseConvertChange: (Boolean) -> Unit,
    onStartPageChange: (Int) -> Unit,
    onFontScaleChange: (Float, Float) -> Unit,
    onGridColumnsChange: (Int) -> Unit,
    /** 字体选中后由宿主重建 Activity：XML 页面里已建好的控件不会自己换字 */
    onFontSelected: () -> Unit = {},
    /** 短提示（字体下载失败、无可删文件） */
    onFontNotify: (String) -> Unit = {},
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /** 恢复本页默认值；默认空实现兼容其它调用方 */
    onResetDefaults: () -> Unit = {},
) {
    var chineseConvert by remember { mutableStateOf(MangaXPreferencesConfig.mChineseConvert) }
    var startPage by remember { mutableIntStateOf(MangaXPreferencesConfig.mStartPage.coerceIn(0, 2)) }
    var fontInterface by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleInterface) }
    var fontDetail by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleDetail) }
    var posterCover by remember { mutableStateOf(MangaXPreferencesConfig.mPosterCover) }
    var columns by remember { mutableIntStateOf(MangaXPreferencesConfig.mGridColumns) }

    // 与底栏 / 侧栏的命名保持一致；番剧已并入浏览页的 tab，不再单独提供
    val startPageLabels = listOf(uiString(UiR.string.base_ui_home), uiString(UiR.string.base_ui_browse), uiString(UiR.string.base_ui_shelf))
    val gridColumnOptions =
        listOf(
            uiString(UiR.string.base_ui_adaptive) to 0,
            uiString(UiR.string.base_ui_grid_count, 2) to 2,
            uiString(UiR.string.base_ui_grid_count, 3) to 3,
            uiString(UiR.string.base_ui_grid_count, 4) to 4,
            uiString(UiR.string.base_ui_grid_count, 5) to 5,
            uiString(UiR.string.base_ui_grid_count, 6) to 6,
        )
    val fontOptions =
        listOf(
            uiString(UiR.string.base_ui_small) to 0.90f,
            uiString(UiR.string.base_ui_normal) to 1.00f,
            uiString(UiR.string.base_ui_larger) to 1.10f,
            uiString(UiR.string.base_ui_large) to 1.20f,
        )
    var updatePrefix by remember { mutableStateOf(MangaXPreferencesConfig.mUpdatePrefix) }
    var coverOriginal by remember { mutableStateOf(MangaXPreferencesConfig.mCoverOriginal) }
    var hotAccurate by remember { mutableStateOf(MangaXPreferencesConfig.mHotAccurateDisplay) }
    var resetGeneration by remember { mutableIntStateOf(0) }
    SettingPageScaffold(title = uiString(SettingsTab.INTERFACE.titleRes), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(uiString(MainR.string.settings_group_start_shelf))
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_start_page),
            value = startPageLabels[startPage.coerceIn(0, startPageLabels.lastIndex)],
            options = startPageLabels,
            onSelect = { index ->
                startPage = index
                onStartPageChange(index)
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_recent_first),
            description = uiString(UiR.string.base_ui_recent_first_hint),
            checked = updatePrefix,
            onCheckedChange = {
                updatePrefix = it
                MangaXPreferencesConfig.saveUpdatePrefix(it)
            },
        )
        SettingSectionTitle(uiString(UiR.string.base_ui_display))
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_simplify),
            description = uiString(UiR.string.base_ui_simplify_hint),
            checked = chineseConvert,
            onCheckedChange = {
                chineseConvert = it
                onChineseConvertChange(it)
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_original),
            description = uiString(UiR.string.base_ui_original_hint),
            checked = coverOriginal,
            onCheckedChange = {
                coverOriginal = it
                MangaXPreferencesConfig.saveCoverOriginal(it)
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_exact),
            description = uiString(UiR.string.base_ui_exact_hint),
            checked = hotAccurate,
            onCheckedChange = {
                hotAccurate = it
                MangaXPreferencesConfig.saveHotAccurateDisplay(it)
            },
        )
        val coverOptions = listOf(uiString(MainR.string.settings_cover_poster), uiString(MainR.string.settings_cover_classic))
        SettingSelectRow(
            title = uiString(MainR.string.settings_cover_style),
            value = coverOptions[if (posterCover) 0 else 1],
            options = coverOptions,
            onSelect = { index ->
                posterCover = index == 0
                MangaXPreferencesConfig.savePosterCover(posterCover)
            },
        )
        val columnIndex = gridColumnOptions.indexOfFirst { it.second == columns }.coerceAtLeast(0)
        SettingSelectRow(
            title = uiString(MainR.string.settings_grid_columns),
            value = gridColumnOptions[columnIndex].first,
            options = gridColumnOptions.map { it.first },
            onSelect = { index ->
                val picked = gridColumnOptions[index].second
                columns = picked
                onGridColumnsChange(picked)
            },
        )
        SettingSectionTitle(uiString(UiR.string.base_ui_font))
        val interfaceFontIndex =
            fontOptions.indexOfFirst { kotlin.math.abs(it.second - fontInterface) < 0.01f }.takeIf { it >= 0 } ?: 1
        SettingSelectRow(
            title = uiString(MainR.string.settings_interface_font_size),
            value = fontOptions[interfaceFontIndex].first,
            options = fontOptions.map { it.first },
            onSelect = { index ->
                val picked = fontOptions[index].second
                fontInterface = picked
                onFontScaleChange(picked, fontDetail)
            },
        )
        val detailFontIndex =
            fontOptions
                .indexOfFirst { kotlin.math.abs(it.second - fontDetail) < 0.01f }
                .takeIf { it >= 0 } ?: 1
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_detail_size),
            value = fontOptions[detailFontIndex].first,
            options = fontOptions.map { it.first },
            onSelect = { index ->
                val picked = fontOptions[index].second
                fontDetail = picked
                onFontScaleChange(fontInterface, picked)
            },
        )
        // 重置后换 key 重建字体区，避免其内部 remember 仍停留在旧字体
        key(resetGeneration) {
            FontSettingsSection(onFontSelected = onFontSelected, onNotify = onFontNotify)
        }
        ResetSettingsRow(
            onReset = {
                onResetDefaults()
                // 回调已写入默认值，重新读取偏好，保证本页控件状态与持久化一致
                chineseConvert = MangaXPreferencesConfig.mChineseConvert
                startPage = MangaXPreferencesConfig.mStartPage.coerceIn(0, 2)
                fontInterface = MangaXPreferencesConfig.mFontScaleInterface
                fontDetail = MangaXPreferencesConfig.mFontScaleDetail
                columns = MangaXPreferencesConfig.mGridColumns
                posterCover = MangaXPreferencesConfig.mPosterCover
                updatePrefix = MangaXPreferencesConfig.mUpdatePrefix
                coverOriginal = MangaXPreferencesConfig.mCoverOriginal
                hotAccurate = MangaXPreferencesConfig.mHotAccurateDisplay
                resetGeneration++
            },
        )
    }
}
