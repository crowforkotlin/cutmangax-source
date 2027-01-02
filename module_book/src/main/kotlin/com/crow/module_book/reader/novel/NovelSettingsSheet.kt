@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.reader.chrome.ReaderGroupTitle
import com.crow.module_book.reader.chrome.ReaderHint
import com.crow.module_book.reader.chrome.ReaderSectionTitle
import com.crow.module_book.reader.chrome.ReaderSettingsScrollBoundary
import com.crow.module_book.reader.chrome.ReaderSliderRow
import com.crow.module_book.reader.chrome.ReaderSwitchRow
import com.crow.module_book.reader.chrome.ReaderVolumeKeyRows
import com.crow.module_book.ui.compose.BottomSheetSize
import com.crow.module_book.ui.compose.MangaXBottomSheet
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 小说阅读设置。
 *
 * 结构与漫画阅读器的设置页保持一致（分组标题 + 条目标题 + 小字说明 + 两行滑块），
 * 条目换成小说自己的：背景（色板 / 背景图 / 遮罩 / 阅读主题）、排版（字体 / 字号 /
 * 行高 / 段间距 / 留白 / 缩进 / 对齐）、阅读行为（点击翻页 / 音量键）。
 *
 * 用 [MangaXBottomSheet] 而不是新页面：设置页只在阅读器内部开合，关掉时正文列表不重建、
 * 滚动位置不动。所有改动直接写 [ReaderSetting]，Activity 侧的 Compose 状态一改就重排，
 * 不需要重建 Activity，也不需要重新请求正文。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovelSettingsSheet(
    visible: Boolean,
    fontId: String,
    fontSize: Int,
    background: Int,
    readerTheme: Int,
    lineHeight: Int,
    paragraphSpacing: Int,
    sidePadding: Int,
    firstLineIndent: Boolean,
    autoFormat: Boolean,
    justify: Boolean,
    backgroundUri: String,
    backgroundDim: Int,
    tapPage: Boolean,
    tapZones: NovelTapZones,
    onTapZonesChange: (NovelTapZones) -> Unit,
    volumeKeyPage: Boolean,
    reverseVolumeKeyPage: Boolean,
    keepScreenOn: Boolean,
    pageLines: Int,
    paged: Boolean,
    dualColumn: Boolean,
    dualHalfPage: Boolean,
    backgroundCustom: Int,
    textColor: Int,
    onDismiss: () -> Unit,
    onFontIdChange: (String) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onBackgroundChange: (Int) -> Unit,
    onReaderThemeChange: (Int) -> Unit,
    onLineHeightChange: (Int) -> Unit,
    onParagraphSpacingChange: (Int) -> Unit,
    onSidePaddingChange: (Int) -> Unit,
    onFirstLineIndentChange: (Boolean) -> Unit,
    onAutoFormatChange: (Boolean) -> Unit,
    onJustifyChange: (Boolean) -> Unit,
    onBackgroundUriChange: (String) -> Unit,
    onBackgroundDimChange: (Int) -> Unit,
    onTapPageChange: (Boolean) -> Unit,
    onVolumeKeyPageChange: (Boolean) -> Unit,
    onReverseVolumeKeyPageChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onPageLinesChange: (Int) -> Unit,
    onPagedChange: (Boolean) -> Unit,
    onDualColumnChange: (Boolean) -> Unit,
    onDualHalfPageChange: (Boolean) -> Unit,
    onBackgroundCustomChange: (Int) -> Unit,
    onTextColorChange: (Int) -> Unit,
) {
    val backgroundLibrary = rememberNovelBackgroundLibrary(visible, backgroundUri, onBackgroundUriChange, onBackgroundDimChange)

    if (!visible) return

    // 取色器当前在调背景还是字体颜色；null 表示没打开
    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }
    var showTypographyRestore by remember { mutableStateOf(false) }

    MangaXBottomSheet(
        onDismiss = onDismiss,
        size = BottomSheetSize.Fixed,
        transparentScrim = true,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .nestedScroll(ReaderSettingsScrollBoundary)
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(
                        start = dimensionResource(baseR.dimen.base_dp15),
                        end = dimensionResource(baseR.dimen.base_dp15),
                        bottom = dimensionResource(baseR.dimen.base_dp15),
                    ),
        ) {
            Text(
                text = stringResource(R.string.book_reader_settings),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )

            val currentStyle =
                NovelReadingStyle(
                    fontId,
                    fontSize,
                    lineHeight,
                    paragraphSpacing,
                    sidePadding,
                    firstLineIndent,
                    justify,
                    readerTheme,
                    background,
                    backgroundCustom,
                    textColor,
                    backgroundDim,
                    autoFormat,
                )
            NovelProfileSection(
                current = currentStyle,
                onApply = { style ->
                    if (style.fontId != fontId) onFontIdChange(style.fontId)
                    if (style.fontSize != fontSize) onFontSizeChange(style.fontSize)
                    if (style.lineHeight != lineHeight) onLineHeightChange(style.lineHeight)
                    if (style.paragraphSpacing != paragraphSpacing) onParagraphSpacingChange(style.paragraphSpacing)
                    if (style.sidePadding != sidePadding) onSidePaddingChange(style.sidePadding)
                    if (style.firstLineIndent != firstLineIndent) onFirstLineIndentChange(style.firstLineIndent)
                    if (style.autoFormat != autoFormat) onAutoFormatChange(style.autoFormat)
                    if (style.justify != justify) onJustifyChange(style.justify)
                    if (style.readerTheme != readerTheme) onReaderThemeChange(style.readerTheme)
                    if (style.backgroundCustom != backgroundCustom) onBackgroundCustomChange(style.backgroundCustom)
                    if (style.background != background) onBackgroundChange(style.background)
                    if (style.textColor != textColor) onTextColorChange(style.textColor)
                    if (style.backgroundDim != backgroundDim) onBackgroundDimChange(style.backgroundDim)
                },
            )

            // ===== 背景 =====
            ReaderGroupTitle(stringResource(R.string.book_novel_group_background))

            ReaderSectionTitle(stringResource(R.string.book_novel_background))
            ReaderHint(stringResource(R.string.book_novel_background_hint))
            val backgroundLabels = stringArrayResource(R.array.book_novel_background_labels)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (index in 0 until NovelAppearance.count) {
                    NovelBackgroundSwatch(
                        index = index,
                        label = backgroundLabels.getOrNull(index) ?: stringResource(R.string.book_novel_background) + " " + (index + 1),
                        selected = background == index,
                        customArgb = backgroundCustom,
                        onClick = {
                            if (index == NovelAppearance.CUSTOM) {
                                pickerTarget = PickerTarget.Background
                            } else {
                                onBackgroundChange(index)
                            }
                        },
                    )
                }
            }

            ReaderSectionTitle(stringResource(R.string.book_novel_text_color))
            ReaderHint(stringResource(R.string.book_novel_text_color_hint))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = textColor == -1,
                    onClick = { onTextColorChange(-1) },
                    label = { Text(text = uiString(UiR.string.base_ui_background), fontWeight = FontWeight.Bold) },
                )
                FilterChip(
                    selected = textColor != -1,
                    onClick = { pickerTarget = PickerTarget.Text },
                    label = { Text(text = uiString(UiR.string.base_ui_custom), fontWeight = FontWeight.Bold) },
                )
                if (textColor != -1) {
                    Box(
                        modifier =
                            Modifier
                                .size(dimensionResource(baseR.dimen.base_dp24))
                                .background(
                                    NovelAppearance.colorOfArgb(textColor),
                                    androidx.compose.foundation.shape.CircleShape,
                                ).border(
                                    width = dimensionResource(baseR.dimen.base_dp1),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                ),
                    )
                }
            }

            ReaderSectionTitle(stringResource(R.string.book_novel_background_image))
            ReaderHint(stringResource(R.string.book_novel_background_image_hint))
            NovelBackgroundPanel(backgroundLibrary, backgroundDim)
            if (backgroundUri.isNotEmpty()) {
                ReaderSliderRow(
                    label = stringResource(R.string.novel_bg_mask),
                    value = backgroundDim.toFloat(),
                    valueText = stringResource(R.string.book_reader_percent, backgroundDim),
                    range = ReaderSetting.NOVEL_BG_DIM_MIN.toFloat()..ReaderSetting.NOVEL_BG_DIM_MAX.toFloat(),
                    onValueChange = { onBackgroundDimChange(it.toInt()) },
                )
            }

            ReaderSectionTitle(stringResource(R.string.book_novel_theme))
            ReaderHint(stringResource(R.string.book_novel_theme_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                novelThemes.forEach { (value, labelRes) ->
                    FilterChip(
                        selected = readerTheme == value,
                        onClick = { onReaderThemeChange(value) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            // ===== 排版 =====
            ReaderGroupTitle(stringResource(R.string.book_novel_group_typography))
            TextButton(onClick = { showTypographyRestore = true }) {
                Text(stringResource(R.string.book_novel_restore_typography), fontWeight = FontWeight.Bold)
            }

            NovelFontRow(
                fontId = fontId,
                onFontIdChange = onFontIdChange,
            )
            ReaderHint(stringResource(R.string.book_novel_font_hint))

            ReaderSectionTitle(stringResource(R.string.book_novel_font_size))
            ReaderHint(stringResource(R.string.book_novel_font_size_hint, fontSize))
            ReaderSliderRow(
                label = stringResource(R.string.book_novel_font_size),
                value = fontSize.toFloat(),
                valueText = "$fontSize",
                range = ReaderSetting.NOVEL_FONT_MIN.toFloat()..ReaderSetting.NOVEL_FONT_MAX.toFloat(),
                onValueChange = { onFontSizeChange(it.toInt()) },
            )

            ReaderSectionTitle(stringResource(R.string.book_novel_line_height))
            ReaderHint(stringResource(R.string.book_novel_line_height_hint, lineHeight))
            ReaderSliderRow(
                label = stringResource(R.string.book_novel_line_height),
                value = lineHeight.toFloat(),
                valueText = stringResource(R.string.book_novel_times_value, lineHeight),
                range = ReaderSetting.NOVEL_LINE_HEIGHT_MIN.toFloat()..ReaderSetting.NOVEL_LINE_HEIGHT_MAX.toFloat(),
                onValueChange = { onLineHeightChange(it.toInt()) },
            )

            ReaderSectionTitle(stringResource(R.string.book_novel_paragraph_spacing))
            val effectiveSpacing = if (autoFormat) novelAutoParagraphSpacing(fontSize) else paragraphSpacing
            ReaderHint(stringResource(R.string.book_novel_paragraph_spacing_hint, effectiveSpacing))
            ReaderSliderRow(
                label = stringResource(R.string.book_novel_paragraph_spacing),
                value = effectiveSpacing.toFloat(),
                valueText = "$effectiveSpacing",
                range = ReaderSetting.NOVEL_PARA_SPACING_MIN.toFloat()..ReaderSetting.NOVEL_PARA_SPACING_MAX.toFloat(),
                onValueChange = {
                    if (autoFormat) onAutoFormatChange(false)
                    onParagraphSpacingChange(it.toInt())
                },
            )

            ReaderSectionTitle(stringResource(R.string.book_novel_side_padding))
            ReaderHint(stringResource(R.string.book_novel_side_padding_hint, sidePadding))
            ReaderSliderRow(
                label = stringResource(R.string.book_novel_side_padding),
                value = sidePadding.toFloat(),
                valueText = "$sidePadding",
                range = ReaderSetting.NOVEL_SIDE_PADDING_MIN.toFloat()..ReaderSetting.NOVEL_SIDE_PADDING_MAX.toFloat(),
                onValueChange = { onSidePaddingChange(it.toInt()) },
            )

            ReaderSwitchRow(
                title = stringResource(R.string.book_novel_first_line_indent),
                hint = stringResource(R.string.book_novel_first_line_indent_hint),
                checked = autoFormat || firstLineIndent,
                onCheckedChange = {
                    if (autoFormat) onAutoFormatChange(false)
                    onFirstLineIndentChange(it)
                },
            )

            ReaderSwitchRow(
                title = stringResource(R.string.book_novel_justify),
                hint = stringResource(R.string.book_novel_justify_hint),
                checked = justify,
                onCheckedChange = onJustifyChange,
            )

            ReaderSwitchRow(
                title = stringResource(R.string.book_novel_auto_format),
                hint = stringResource(R.string.book_novel_auto_format_hint),
                checked = autoFormat,
                onCheckedChange = onAutoFormatChange,
            )

            // ===== 阅读行为 =====
            ReaderGroupTitle(stringResource(R.string.book_novel_group_behavior))

            ReaderSectionTitle(stringResource(R.string.book_novel_read_mode))
            ReaderHint(stringResource(R.string.book_novel_read_mode_hint))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = !paged,
                    onClick = { onPagedChange(false) },
                    label = { Text(text = stringResource(R.string.book_novel_read_mode_scroll), fontWeight = FontWeight.Bold) },
                )
                FilterChip(
                    selected = paged,
                    onClick = { onPagedChange(true) },
                    label = { Text(text = stringResource(R.string.book_novel_read_mode_paged), fontWeight = FontWeight.Bold) },
                )
            }

            ReaderSwitchRow(
                title = stringResource(R.string.book_novel_tap_page),
                hint =
                    stringResource(
                        if (tapZones == NovelTapZones()) {
                            R.string.book_novel_tap_page_hint
                        } else {
                            R.string.book_tap_custom_hint
                        },
                    ),
                checked = tapPage,
                onCheckedChange = onTapPageChange,
            )

            if (tapPage) {
                var editing by remember { mutableStateOf(false) }
                TextButton(onClick = { editing = true }) { Text(stringResource(R.string.book_tap_edit)) }
                if (editing) {
                    TapZoneEditor(tapZones, onTapZonesChange) { editing = false }
                }
            }

            // 双栏只对逐页模式有意义，且宽屏才真正生效
            if (paged) {
                ReaderSwitchRow(
                    title = stringResource(R.string.book_novel_dual_column),
                    hint = stringResource(R.string.book_novel_dual_column_hint),
                    checked = dualColumn,
                    onCheckedChange = onDualColumnChange,
                )
                if (dualColumn) {
                    ReaderSwitchRow(
                        title = stringResource(R.string.book_novel_dual_half_page),
                        hint = stringResource(R.string.book_novel_dual_half_page_hint),
                        checked = dualHalfPage,
                        onCheckedChange = onDualHalfPageChange,
                    )
                }
            }

            // 翻页距离只对滚动模式有意义：逐页模式一页就是一屏，没有"移动多远"这回事
            if (!paged) {
                ReaderSectionTitle(stringResource(R.string.book_novel_page_distance))
                ReaderHint(stringResource(R.string.book_novel_page_distance_hint))
                ReaderSliderRow(
                    label = stringResource(R.string.book_novel_page_distance),
                    value = pageLines.toFloat(),
                    valueText =
                        if (pageLines <= 0) {
                            stringResource(R.string.book_novel_page_distance_screen)
                        } else {
                            stringResource(R.string.book_novel_page_distance_lines, pageLines)
                        },
                    range = ReaderSetting.NOVEL_PAGE_LINES_MIN.toFloat()..ReaderSetting.NOVEL_PAGE_LINES_MAX.toFloat(),
                    onValueChange = { onPageLinesChange(it.toInt()) },
                )
            }

            ReaderVolumeKeyRows(
                volumeKeyPage = volumeKeyPage,
                reverseVolumeKeyPage = reverseVolumeKeyPage,
                onVolumeKeyPageChange = onVolumeKeyPageChange,
                onReverseVolumeKeyPageChange = onReverseVolumeKeyPageChange,
            )

            ReaderSwitchRow(
                title = stringResource(R.string.book_reader_keep_screen_on),
                hint = stringResource(R.string.book_reader_keep_screen_on_hint),
                checked = keepScreenOn,
                onCheckedChange = onKeepScreenOnChange,
            )

            // ===== 顶栏信息 =====
            // 小说顶栏独立于漫画：状态与持久化都走 NovelInfoOptions，
            // 点击 FilterChip 立即写入并触发重排，不需要确认或重建阅读器。
            ReaderGroupTitle(stringResource(R.string.book_novel_info_options))
            ReaderHint(stringResource(R.string.book_novel_info_options_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                novelInfoOptions.forEach { (flag, labelRes) ->
                    FilterChip(
                        selected = NovelInfoOptions.enabled(flag),
                        onClick = { NovelInfoOptions.toggle(flag) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }
        }

        // 取色器是 AlertDialog（独立窗口），放在可滚动 Column 的**兄弟**位置：
        // 放进 Column 会被 sheet 的滚动区域裁切
        val target = pickerTarget
        if (target != null) {
            NovelColorPickerDialog(
                title =
                    if (target == PickerTarget.Background) {
                        stringResource(R.string.book_novel_background_custom)
                    } else {
                        stringResource(R.string.book_novel_text_color)
                    },
                initialArgb = if (target == PickerTarget.Background) backgroundCustom else textColor,
                onDismiss = { pickerTarget = null },
                onConfirm = { argb ->
                    if (target == PickerTarget.Background) {
                        onBackgroundCustomChange(argb)
                        onBackgroundChange(NovelAppearance.CUSTOM)
                    } else {
                        onTextColorChange(argb)
                    }
                    pickerTarget = null
                },
            )
        }

        if (showTypographyRestore) {
            // 字体默认 id 需与 ReaderSetting.mNovelFontId 初始值及同步缺省值一致；
            // 其余六项直接引用 ReaderSetting 既有默认常量或字段默认值。
            val defaultFontId = "system"
            val onText = stringResource(R.string.book_novel_restore_on)
            val offText = stringResource(R.string.book_novel_restore_off)
            val currentFontName = MangaXFontCatalog.findOrSystem(fontId).name
            val defaultFontName = MangaXFontCatalog.findOrSystem(defaultFontId).name
            val items =
                listOf(
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_font),
                        fontId,
                        defaultFontId,
                        onFontIdChange,
                        currentFontName,
                        defaultFontName,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_font_size),
                        fontSize,
                        ReaderSetting.NOVEL_FONT_DEFAULT,
                        onFontSizeChange,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_line_height),
                        lineHeight,
                        ReaderSetting.NOVEL_LINE_HEIGHT_DEFAULT,
                        onLineHeightChange,
                        stringResource(R.string.book_novel_times_value, lineHeight),
                        stringResource(
                            R.string.book_novel_times_value,
                            ReaderSetting.NOVEL_LINE_HEIGHT_DEFAULT,
                        ),
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_paragraph_spacing),
                        paragraphSpacing,
                        ReaderSetting.NOVEL_PARA_SPACING_DEFAULT,
                        onParagraphSpacingChange,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_side_padding),
                        sidePadding,
                        ReaderSetting.NOVEL_SIDE_PADDING_DEFAULT,
                        onSidePaddingChange,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_first_line_indent),
                        firstLineIndent,
                        true,
                        onFirstLineIndentChange,
                        if (firstLineIndent) onText else offText,
                        onText,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_justify),
                        justify,
                        true,
                        onJustifyChange,
                        if (justify) onText else offText,
                        onText,
                    ),
                    novelTypographyRestoreItem(
                        stringResource(R.string.book_novel_auto_format),
                        autoFormat,
                        false,
                        onAutoFormatChange,
                        if (autoFormat) onText else offText,
                        offText,
                    ),
                )
            NovelTypographyRestoreDialog(items, onDismiss = { showTypographyRestore = false })
        }
    }
}

/** 取色器当前在调哪一项。 */
private enum class PickerTarget { Background, Text }

/** 背景色块：圆形，选中时套一圈主色边框；「跟随主题」用字母 T 表示"不是固定色"。 */
@Composable
private fun NovelBackgroundSwatch(
    index: Int,
    label: String,
    selected: Boolean,
    customArgb: Int,
    onClick: () -> Unit,
) {
    val isCustom = index == NovelAppearance.CUSTOM
    val color = NovelAppearance.colorOf(index)
    val isFollowTheme = color == null && !isCustom
    val fill = NovelAppearance.backgroundColor(index, customArgb)

    Box(
        modifier =
            Modifier
                .size(48.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .clearAndSetSemantics {}
                    .size(dimensionResource(baseR.dimen.base_dp36))
                    .background(fill, CircleShape)
                    .border(
                        width = if (selected) dimensionResource(baseR.dimen.base_dp2_5) else dimensionResource(baseR.dimen.base_dp1),
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        shape = CircleShape,
                    ),
        ) {
            when {
                selected ->
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp18)),
                    )
                // 跟随主题：画一个"T"，表示由主题决定，而不是某个固定色
                isFollowTheme ->
                    Text(
                        text = "T",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                // 自定义：画一个"+"，点开取色器
                isCustom ->
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
        }
    }
}

/** 字体一行：左侧标题、右侧下拉；下拉里是系统字体 + 已安装的自定义字体。 */
@Composable
private fun NovelFontRow(
    fontId: String,
    onFontIdChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 只列「能真的渲染出来」的字体。
    // MangaXFontProvider.fontFamilyOf 在字体文件缺失时返回 null，此时正文会退回主题字体，
    // 用户看到的现象就是"换了字体没反应"——把没装的字体从列表里去掉，并给出说明。
    val installed =
        remember(fontId) {
            MangaXFontCatalog.all().filter { font ->
                font.isSystem || MangaXFontProvider.fontFamilyOf(context, font) != null
            }
        }
    val current = remember(fontId, installed) { MangaXFontCatalog.findOrSystem(fontId) }
    val currentInstalled = installed.any { it.id == current.id }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        Text(
            text = stringResource(R.string.book_novel_font),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(
                    text =
                        if (currentInstalled) {
                            current.name
                        } else {
                            stringResource(R.string.book_novel_font_missing, current.name)
                        },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                installed.forEach { font ->
                    DropdownMenuItem(
                        modifier = Modifier.semantics { selected = font.id == current.id },
                        text = {
                            Text(
                                text = font.name,
                                // 每行用自己的字体渲染，下拉里才看得出差别
                                fontFamily =
                                    remember(font.id) {
                                        MangaXFontProvider.fontFamilyOf(context, font)
                                    },
                            )
                        },
                        onClick = {
                            expanded = false
                            onFontIdChange(font.id)
                        },
                        trailingIcon = {
                            if (font.id == current.id) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 阅读器主题可选项：取值与 `ReaderSetting.THEME_*` 一致。 */
private val novelThemes =
    listOf(
        ReaderSetting.THEME_FOLLOW to R.string.book_reader_theme_follow,
        ReaderSetting.THEME_LIGHT to R.string.book_reader_theme_light,
        ReaderSetting.THEME_DARK to R.string.book_reader_theme_dark,
    )

/** 小说顶栏可切换的信息项，顺序固定，默认状态由 NovelInfoOptions 决定。 */
private val novelInfoOptions =
    listOf(
        NovelInfoOptions.TIME to R.string.book_reader_info_time,
        NovelInfoOptions.BATTERY to R.string.book_novel_info_battery,
        NovelInfoOptions.CHAPTER to R.string.book_reader_info_chapter,
        NovelInfoOptions.PROGRESS to R.string.book_reader_info_progress,
    )

@Composable
private fun TapZoneEditor(
    current: NovelTapZones,
    onApply: (NovelTapZones) -> Unit,
    onDismiss: () -> Unit,
) {
    var zones by remember(current) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.book_tap_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReaderHint(stringResource(R.string.book_tap_edit_hint))
                repeat(3) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(3) { column ->
                            val index = row * 3 + column
                            val action = zones[index]
                            val label =
                                stringResource(
                                    when (action) {
                                        NovelTapZones.Action.NEXT -> R.string.book_next_page
                                        NovelTapZones.Action.PREVIOUS -> R.string.book_prev_page
                                        NovelTapZones.Action.MENU -> R.string.book_tap_menu
                                        NovelTapZones.Action.AUTO -> R.string.book_tap_auto
                                    },
                                )
                            val description = stringResource(R.string.book_tap_cell, row + 1, column + 1, label)
                            Surface(
                                onClick = { zones = zones.cycle(index) },
                                enabled = index != NovelTapZones.CENTER,
                                shape = MaterialTheme.shapes.medium,
                                color =
                                    if (action == NovelTapZones.Action.AUTO) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(4.dp).clearAndSetSemantics { contentDescription = description },
                                    )
                                }
                            }
                        }
                    }
                }
                ReaderSwitchRow(
                    title = stringResource(R.string.book_novel_reverse_tap),
                    hint = stringResource(R.string.book_novel_reverse_hint),
                    checked = zones.reversed,
                    onCheckedChange = { zones = zones.copy(reversed = it) },
                )
                TextButton(onClick = { zones = NovelTapZones() }) { Text(stringResource(R.string.book_tap_reset)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_download_cancel)) } },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(zones)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.book_tap_apply)) }
        },
    )
}

/** 恢复排版对话框：列表与全部恢复确认共用纵向滚动，单项点行恢复，全部恢复二次确认范围。 */
@Composable
private fun NovelTypographyRestoreDialog(
    items: List<NovelTypographyRestoreItem>,
    onDismiss: () -> Unit,
) {
    var confirmingAll by remember { mutableStateOf(false) }
    val changedItems = items.filter { it.changed }
    val confirming = confirmingAll && changedItems.isNotEmpty()
    val titleRes = if (confirming) R.string.book_novel_restore_all_title else R.string.book_novel_restore_typography
    val closeRes = if (confirming) R.string.book_novel_restore_cancel else R.string.book_novel_restore_close
    val dismissAction = { if (confirming) confirmingAll = false else onDismiss() }
    AlertDialog(
        onDismissRequest = dismissAction,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (confirming) {
                    val names =
                        changedItems.joinToString(stringResource(R.string.book_novel_restore_separator)) { it.label }
                    Text(stringResource(R.string.book_novel_restore_all_message, changedItems.size, names))
                } else {
                    Text(
                        stringResource(R.string.book_novel_restore_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    items.forEach { item -> NovelTypographyRestoreRow(item) }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = dismissAction) { Text(stringResource(closeRes)) }
        },
        confirmButton = {
            if (confirming) {
                TextButton(
                    onClick = {
                        // 同一事件内按列表顺序只写变化项，不启动异步任务，避免重复分页
                        restoreNovelTypographyItems(items)
                        confirmingAll = false
                        onDismiss()
                    },
                ) { Text(stringResource(R.string.book_novel_restore_confirm)) }
            } else {
                TextButton(
                    onClick = { if (changedItems.isNotEmpty()) confirmingAll = true },
                    enabled = changedItems.isNotEmpty(),
                ) { Text(stringResource(R.string.book_novel_restore_all)) }
            }
        },
    )
}

/** 默认项禁用且不触发回调，主题色随状态变化，长文案自动换行适配大字窄屏。 */
@Composable
private fun NovelTypographyRestoreRow(item: NovelTypographyRestoreItem) {
    val statusRes =
        if (item.changed) R.string.book_novel_restore_changed else R.string.book_novel_restore_default
    Surface(
        onClick = { restoreNovelTypographyItem(item) },
        enabled = item.changed,
        shape = MaterialTheme.shapes.medium,
        color =
            if (item.changed) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        contentColor =
            if (item.changed) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(item.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.book_novel_restore_values, item.currentValue, item.defaultValue),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(statusRes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}
