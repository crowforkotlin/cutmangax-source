package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig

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
) {
    var chineseConvert by remember { mutableStateOf(MangaXPreferencesConfig.mChineseConvert) }
    var startPage by remember { mutableIntStateOf(MangaXPreferencesConfig.mStartPage.coerceIn(0, 2)) }
    var fontSettings by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleSettings) }
    var fontComic by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleComic) }
    var fontDetail by remember { mutableStateOf(MangaXPreferencesConfig.mFontScaleDetail) }
    var columns by remember { mutableIntStateOf(MangaXPreferencesConfig.mGridColumns) }

    // 与底栏 / 侧栏的命名保持一致；番剧已并入浏览页的 tab，不再单独提供
    val startPageLabels = listOf("主页", "浏览", "书架")
    val gridColumnOptions = listOf("自适应" to 0, "2 列" to 2, "3 列" to 3, "4 列" to 4, "5 列" to 5, "6 列" to 6)
    val detailFontOptions = listOf("小" to 0.90f, "标准" to 1.00f, "偏大" to 1.10f, "大" to 1.20f)
    val fontLabels = listOf("特小" to 0.85f, "小" to 1.00f, "标准" to 1.15f, "大" to 1.30f, "特大" to 1.45f)

    var updatePrefix by remember { mutableStateOf(MangaXPreferencesConfig.mUpdatePrefix) }
    var coverOriginal by remember { mutableStateOf(MangaXPreferencesConfig.mCoverOriginal) }
    var hotAccurate by remember { mutableStateOf(MangaXPreferencesConfig.mHotAccurateDisplay) }
    SettingPageScaffold(title = "界面", onBack = onBack, embedded = embedded) {
        SettingSwitchRow(
            title = "繁体转简体",
            description = "把繁体章节标题与正文转成简体",
            checked = chineseConvert,
            onCheckedChange = {
                chineseConvert = it
                onChineseConvertChange(it)
            },
        )
        SettingSectionTitle("初始页面")
        SettingSelectRow(
            title = "启动页",
            value = startPageLabels[startPage.coerceIn(0, startPageLabels.lastIndex)],
            options = startPageLabels,
            onSelect = { index ->
                startPage = index
                onStartPageChange(index)
            },
        )
        SettingSectionTitle("显示")
        // 按影响面排序：更新排序 > 封面清晰度 > 热度格式 > 列表列数 > 详情字号
        SettingSwitchRow(
            title = "书架更新前置",
            description = "最新更新的作品排在最前面",
            checked = updatePrefix,
            onCheckedChange = {
                updatePrefix = it
                MangaXPreferencesConfig.saveUpdatePrefix(it)
            },
        )
        SettingSwitchRow(
            title = "封面原图显示",
            description = "列表与详情页加载原图，更清晰，也更耗流量",
            checked = coverOriginal,
            onCheckedChange = {
                coverOriginal = it
                MangaXPreferencesConfig.saveCoverOriginal(it)
            },
        )
        SettingSwitchRow(
            title = "热度精准显示",
            description = "显示精确热度，而不是「1.2w」这样的简写",
            checked = hotAccurate,
            onCheckedChange = {
                hotAccurate = it
                MangaXPreferencesConfig.saveHotAccurateDisplay(it)
            },
        )
        val columnIndex = gridColumnOptions.indexOfFirst { it.second == columns }.coerceAtLeast(0)
        SettingSelectRow(
            title = "列表网格列数",
            value = gridColumnOptions[columnIndex].first,
            options = gridColumnOptions.map { it.first },
            onSelect = { index ->
                val picked = gridColumnOptions[index].second
                columns = picked
                onGridColumnsChange(picked)
            },
        )
        val detailFontIndex = detailFontOptions.indexOfFirst { kotlin.math.abs(it.second - fontDetail) < 0.01f }
            .takeIf { it >= 0 } ?: 1
        SettingSelectRow(
            title = "详情页字号",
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
        SettingSectionTitle("字体大小")
        SettingSelectRow(
            title = "界面字体大小",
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
        // 内容与"界面"高度相关，合到这一页可以减少一层跳转
        SettingSectionTitle("字体")
        FontSettingsSection(onFontSelected = onFontSelected, onNotify = onFontNotify)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) {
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
