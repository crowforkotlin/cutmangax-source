package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 界面（Compose 版）：繁简转换、初始页面、字号、列数。
 *
 * 这些项原本散在 XML 布局 + 行尾 PopupMenu 里，
 * 迁到 Compose 后选项用 RadioButton 直接展开，交互更短、颜色自动跟随主题。
 */
@Composable
fun InterfaceSettingsScreen(
    onBack: () -> Unit,
    onChineseConvertChange: (Boolean) -> Unit,
    onStartPageChange: (Int) -> Unit,
    onFontScaleChange: (Float, Float, Float) -> Unit,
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
    var fontSettings by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleSettings) }
    var fontComic by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleComic) }
    var fontDetail by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleDetail) }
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
    val detailFontOptions =
        listOf(
            uiString(UiR.string.base_ui_small) to 0.90f,
            uiString(UiR.string.base_ui_normal) to 1.00f,
            uiString(UiR.string.base_ui_larger) to 1.10f,
            uiString(UiR.string.base_ui_large) to 1.20f,
        )
    val fontLabels =
        listOf(
            uiString(UiR.string.base_ui_tiny) to 0.85f,
            uiString(UiR.string.base_ui_small) to 1.00f,
            uiString(UiR.string.base_ui_normal) to 1.15f,
            uiString(UiR.string.base_ui_large) to 1.30f,
            uiString(UiR.string.base_ui_huge) to 1.45f,
        )

    var updatePrefix by remember { mutableStateOf(MangaXPreferencesConfig.mUpdatePrefix) }
    var coverOriginal by remember { mutableStateOf(MangaXPreferencesConfig.mCoverOriginal) }
    var hotAccurate by remember { mutableStateOf(MangaXPreferencesConfig.mHotAccurateDisplay) }
    var resetGeneration by remember { mutableIntStateOf(0) }
    SettingPageScaffold(title = uiString(UiR.string.base_ui_interface), onBack = onBack, embedded = embedded) {
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_simplify),
            description = uiString(UiR.string.base_ui_simplify_hint),
            checked = chineseConvert,
            onCheckedChange = {
                chineseConvert = it
                onChineseConvertChange(it)
            },
        )
        SettingSectionTitle(uiString(UiR.string.base_ui_start))
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_start_page),
            value = startPageLabels[startPage.coerceIn(0, startPageLabels.lastIndex)],
            options = startPageLabels,
            onSelect = { index ->
                startPage = index
                onStartPageChange(index)
            },
        )
        SettingSectionTitle(uiString(UiR.string.base_ui_display))
        // 按影响面排序：更新排序 > 封面清晰度 > 热度格式 > 列表列数 > 详情字号
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_recent_first),
            description = uiString(UiR.string.base_ui_recent_first_hint),
            checked = updatePrefix,
            onCheckedChange = {
                updatePrefix = it
                MangaXPreferencesConfig.saveUpdatePrefix(it)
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
        val columnIndex = gridColumnOptions.indexOfFirst { it.second == columns }.coerceAtLeast(0)
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_columns),
            value = gridColumnOptions[columnIndex].first,
            options = gridColumnOptions.map { it.first },
            onSelect = { index ->
                val picked = gridColumnOptions[index].second
                columns = picked
                onGridColumnsChange(picked)
            },
        )
        val detailFontIndex =
            detailFontOptions
                .indexOfFirst { kotlin.math.abs(it.second - fontDetail) < 0.01f }
                .takeIf { it >= 0 } ?: 1
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_detail_size),
            value = detailFontOptions[detailFontIndex].first,
            options = detailFontOptions.map { it.first },
            onSelect = { index ->
                val picked = detailFontOptions[index].second
                fontDetail = picked
                onFontScaleChange(fontSettings, fontComic, picked)
            },
        )
        /* 字体大小设置暂时停用：全局缩放适配起来问题太多（设置页、列表、详情页各有一套倍率），
           先回到系统默认字号，等宽屏/自适应那套做完再统一处理。
        SettingSectionTitle(uiString(UiR.string.base_ui_font_size))
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_app_size),
            value = fontLabels[fontLabels.indexOfFirst { kotlin.math.abs(it.second - fontSettings) < 0.01f }.coerceAtLeast(0)].first,
            options = fontLabels.map { it.first },
            onSelect = { index ->
                val value = fontLabels[index].second
                // 只保留一个入口：三处旧偏好同步成同一个值，列表/详情/设置页才会一起变
                fontSettings = value
                fontComic = value
                fontDetail = value
                onFontScaleChange(value, value, value)
            },
        )        */

        // 字体设置排在原有设置项之后：之前是设置首页里的独立入口，
        // 内容与「界面」高度相关，合到这一页可以减少一层跳转
        SettingSectionTitle(uiString(UiR.string.base_ui_font))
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
                fontSettings = MangaXPreferencesConfig.mFontScaleSettings
                fontComic = MangaXPreferencesConfig.mFontScaleComic
                fontDetail = MangaXPreferencesConfig.mFontScaleDetail
                columns = MangaXPreferencesConfig.mGridColumns
                updatePrefix = MangaXPreferencesConfig.mUpdatePrefix
                coverOriginal = MangaXPreferencesConfig.mCoverOriginal
                hotAccurate = MangaXPreferencesConfig.mHotAccurateDisplay
                resetGeneration++
            },
        )
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    // 整行单选并统一左起 24dp；heightIn 放在 padding 之前，保证点击区高度至少 48dp
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun FontRadioGroup(
    title: String,
    current: Float,
    options: List<Pair<String, Float>>,
    onPick: (Float) -> Unit,
) {
    val labels = options.map { it.first }
    val index = options.indexOfFirst { kotlin.math.abs(current - it.second) < 0.01f }.coerceAtLeast(0)
    SettingSelectRow(
        title = title,
        value = labels[index],
        options = labels,
        onSelect = { onPick(options[it].second) },
    )
}
