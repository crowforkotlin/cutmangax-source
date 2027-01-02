@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.model.entity.comic.reader.ReadingBreakInterval
import com.crow.module_book.reader.novel.novelAutoParagraphSpacing
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.module_book.R as bookR
import com.crow.module_main.R as MainR

/**
 * 漫画阅读设置。
 *
 * 这里的每一项都直接读写 [ReaderSetting]，与阅读器内的设置页共用同一份 MMKV 偏好，
 * 所以两边永远一致：在应用设置里改了，下次进阅读器就生效；在阅读器里改了，
 * 回到这里也会看到新值。
 *
 * 分组与阅读器内设置页保持同构（阅读 / 点击与翻页 / 显示），只是多了「图片」这一组
 * 原本就挂在这里的分辨率。
 */
@Composable
fun ComicSettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /** 恢复本页默认值；默认空实现兼容其它调用方 */
    onResetDefaults: () -> Unit = {},
) {
    var resolution by remember { mutableIntStateOf(MangaXPreferencesConfig.mResolution) }
    val resolutionOptions = listOf("800", "1200", "1500")

    // 阅读
    var readingMode by remember { mutableIntStateOf(ReaderSetting.mReaderMode) }
    var firstPageAlone by remember { mutableStateOf(ReaderSetting.mDisplayFirstPageAlone) }
    var prefetchCount by remember { mutableIntStateOf(ReaderSetting.mReaderPrefetchCount) }
    var volumeKeyPage by remember { mutableStateOf(ReaderSetting.mVolumeKeyPage) }
    var reverseVolumeKeyPage by remember { mutableStateOf(ReaderSetting.mReverseVolumeKeyPage) }
    var keepScreenOn by remember { mutableStateOf(ReaderSetting.mKeepScreenOn) }
    var breakReminder by remember { mutableIntStateOf(ReaderSetting.mComicBreakReminderMinutes) }

    // 点击与翻页
    var area by remember { mutableIntStateOf(ReaderSetting.mReaderArea) }
    var areaRatio by remember { mutableIntStateOf(ReaderSetting.mAreaRatio) }
    var areaAnimation by remember { mutableStateOf(ReaderSetting.mReaderAreaAnimation) }
    var scrollMode by remember { mutableIntStateOf(ReaderSetting.mReaderScrollMode) }
    var scrollValue by remember { mutableIntStateOf(ReaderSetting.mReaderScrollValue) }

    // 显示
    var light by remember { mutableIntStateOf(ReaderSetting.mLight) }
    var readerTheme by remember { mutableIntStateOf(ReaderSetting.mReaderTheme) }
    var deviceDirection by remember { mutableIntStateOf(ReaderSetting.mDeviceDirection) }
    var infoPosition by remember { mutableIntStateOf(ReaderSetting.mInfoPosition) }
    var infoShowPage by remember { mutableStateOf(ReaderSetting.mInfoShowPage) }
    var infoShowTime by remember { mutableStateOf(ReaderSetting.mInfoShowTime) }
    var infoShowProgress by remember { mutableStateOf(ReaderSetting.mInfoShowProgress) }
    var infoShowChapter by remember { mutableStateOf(ReaderSetting.mInfoShowChapter) }

    val directions = readingDirectionEntries()
    val areas = areaEntries()
    val scrollModes = scrollModeEntries()
    val themes = readerThemeEntries()
    val devices = deviceDirectionEntries()
    val infoPositions = infoPositionEntries()

    SettingPageScaffold(title = stringResource(bookR.string.book_comic), onBack = onBack, embedded = embedded) {
        // ---- 图片 ----
        SettingSectionTitle(stringResource(bookR.string.book_image))
        SettingSelectRow(
            title = stringResource(bookR.string.book_resolution),
            value = "$resolution",
            options = resolutionOptions,
            onSelect = { index ->
                resolution = resolutionOptions[index].toInt()
                MangaXPreferencesConfig.saveResolution(resolution)
            },
        )
        SettingSliderRow(
            title = stringResource(bookR.string.book_prefetch_count).trimStart('>', ' '),
            valueText = prefetchCount.toString(),
            value = prefetchCount.toFloat(),
            range = 0f..10f,
            onValueChange = {
                prefetchCount = it.toInt()
                ReaderSetting.saveReaderPrefetchCount(prefetchCount)
            },
        )

        // ---- 阅读 ----
        SettingSectionTitle(stringResource(bookR.string.book_reader_group_read))
        SettingSelectRow(
            title = stringResource(bookR.string.book_read_direction),
            value = stringResource(directions.getValue(readingMode)),
            options = directions.values.map { stringResource(it) },
            onSelect = { index ->
                readingMode = directions.keys.elementAt(index)
                ReaderSetting.saveReaderMode(readingMode)
            },
        )
        if (readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR ||
            readingMode == ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL
        ) {
            SettingSwitchRow(
                title = stringResource(bookR.string.book_reader_first_page_alone),
                description = stringResource(bookR.string.book_reader_first_page_alone_hint),
                checked = firstPageAlone,
                onCheckedChange = {
                    firstPageAlone = it
                    ReaderSetting.saveDisplayFirstPageAlone(it)
                },
            )
        }

        // ---- 点击与翻页 ----
        SettingSectionTitle(stringResource(bookR.string.book_reader_group_click))
        VolumeKeyPageRows(
            enabled = volumeKeyPage,
            reversed = reverseVolumeKeyPage,
            onEnabledChange = {
                volumeKeyPage = it
                ReaderSetting.saveVolumeKeyPage(it)
            },
            onReversedChange = {
                reverseVolumeKeyPage = it
                ReaderSetting.saveReverseVolumeKeyPage(it)
            },
        )
        SettingSelectRow(
            title = stringResource(bookR.string.book_reader_area_mode),
            value = stringResource(areas.getValue(area)),
            options = areas.values.map { stringResource(it) },
            onSelect = { index ->
                area = areas.keys.elementAt(index)
                ReaderSetting.saveReaderArea(area)
            },
        )
        if (area != ComicCategories.CLOSE) {
            SettingSliderRow(
                title = stringResource(bookR.string.book_reader_area_center_width),
                valueText = "$areaRatio%",
                value = areaRatio.toFloat(),
                range = ReaderSetting.MIN_AREA_RATIO.toFloat()..ReaderSetting.MAX_AREA_RATIO.toFloat(),
                onValueChange = {
                    areaRatio = it.toInt()
                    ReaderSetting.saveAreaRatio(areaRatio)
                },
            )
            SettingSwitchRow(
                title = stringResource(bookR.string.book_reader_page_animation),
                checked = areaAnimation,
                onCheckedChange = {
                    areaAnimation = it
                    ReaderSetting.saveReaderAreaAnimation(it)
                },
            )
            SettingSelectRow(
                title = stringResource(bookR.string.book_reader_turn_page_distance),
                value = stringResource(scrollModes.getValue(scrollMode)),
                options = scrollModes.values.map { stringResource(it) },
                onSelect = { index ->
                    scrollMode = scrollModes.keys.elementAt(index)
                    ReaderSetting.saveReaderScrollMode(scrollMode)
                },
            )
            if (scrollMode == ComicCategories.SCROLL_CUSTOM) {
                SettingSliderRow(
                    title = stringResource(bookR.string.book_custom_pixel),
                    valueText = "$scrollValue px",
                    value = scrollValue.toFloat(),
                    range = 0f..2000f,
                    onValueChange = {
                        scrollValue = it.toInt()
                        ReaderSetting.saveReaderScrollValue(scrollValue)
                    },
                )
            }
        } else {
            Text(
                text = stringResource(bookR.string.book_reader_area_off_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = SettingsCompactPadding),
            )
        }

        SettingSectionTitle(stringResource(MainR.string.settings_group_reading_assist))
        SettingSwitchRow(
            title = stringResource(bookR.string.book_reader_keep_screen_on),
            description = stringResource(bookR.string.book_reader_keep_screen_on_hint),
            checked = keepScreenOn,
            onCheckedChange = {
                keepScreenOn = it
                ReaderSetting.saveKeepScreenOn(it)
            },
        )
        ReadingBreakReminderRow(
            minutes = breakReminder,
            onMinutesChange = { minutes ->
                ReaderSetting.saveComicBreakReminderMinutes(minutes)
                breakReminder = ReaderSetting.mComicBreakReminderMinutes
            },
        )

        // ---- 显示 ----
        SettingSectionTitle(stringResource(bookR.string.book_reader_group_display))
        SettingSliderRow(
            title = stringResource(bookR.string.book_reader_brightness),
            valueText = "$light%",
            value = light.toFloat(),
            range = 0f..100f,
            onValueChange = {
                light = it.toInt()
                ReaderSetting.saveLight(light)
            },
        )
        SettingSelectRow(
            title = stringResource(bookR.string.book_reader_theme),
            value = stringResource(themes.getValue(readerTheme)),
            options = themes.values.map { stringResource(it) },
            onSelect = { index ->
                readerTheme = themes.keys.elementAt(index)
                ReaderSetting.saveReaderTheme(readerTheme)
            },
        )
        SettingSelectRow(
            title = stringResource(bookR.string.book_reader_device_direction),
            value = stringResource(devices.getValue(deviceDirection)),
            options = devices.values.map { stringResource(it) },
            onSelect = { index ->
                deviceDirection = devices.keys.elementAt(index)
                ReaderSetting.saveDeviceDirection(deviceDirection)
            },
        )
        SettingSelectRow(
            title = stringResource(bookR.string.book_reader_info_bar),
            value = stringResource(infoPositions.getValue(infoPosition)),
            options = infoPositions.values.map { stringResource(it) },
            onSelect = { index ->
                infoPosition = infoPositions.keys.elementAt(index)
                ReaderSetting.saveInfoPosition(infoPosition)
            },
        )
        if (infoPosition != ReaderSetting.INFO_OFF) {
            // 与阅读器内设置页同款：可多选的格子按钮，居中并随屏幕宽度换行
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoContentChip(stringResource(bookR.string.book_reader_info_page), infoShowPage) {
                    infoShowPage = it
                    ReaderSetting.saveInfoShowPage(it)
                }
                InfoContentChip(stringResource(bookR.string.book_reader_info_time), infoShowTime) {
                    infoShowTime = it
                    ReaderSetting.saveInfoShowTime(it)
                }
                InfoContentChip(stringResource(bookR.string.book_reader_info_progress), infoShowProgress) {
                    infoShowProgress = it
                    ReaderSetting.saveInfoShowProgress(it)
                }
                InfoContentChip(stringResource(bookR.string.book_reader_info_chapter), infoShowChapter) {
                    infoShowChapter = it
                    ReaderSetting.saveInfoShowChapter(it)
                }
            }
        }
        ResetSettingsRow(
            onReset = {
                onResetDefaults()
                // 回调已写入默认值并 sync，重新读取偏好，保证本页控件状态一致
                resolution = MangaXPreferencesConfig.mResolution
                readingMode = ReaderSetting.mReaderMode
                firstPageAlone = ReaderSetting.mDisplayFirstPageAlone
                prefetchCount = ReaderSetting.mReaderPrefetchCount
                volumeKeyPage = ReaderSetting.mVolumeKeyPage
                reverseVolumeKeyPage = ReaderSetting.mReverseVolumeKeyPage
                keepScreenOn = ReaderSetting.mKeepScreenOn
                breakReminder = ReaderSetting.mComicBreakReminderMinutes
                area = ReaderSetting.mReaderArea
                areaRatio = ReaderSetting.mAreaRatio
                areaAnimation = ReaderSetting.mReaderAreaAnimation
                scrollMode = ReaderSetting.mReaderScrollMode
                scrollValue = ReaderSetting.mReaderScrollValue
                light = ReaderSetting.mLight
                readerTheme = ReaderSetting.mReaderTheme
                deviceDirection = ReaderSetting.mDeviceDirection
                infoPosition = ReaderSetting.mInfoPosition
                infoShowPage = ReaderSetting.mInfoShowPage
                infoShowTime = ReaderSetting.mInfoShowTime
                infoShowProgress = ReaderSetting.mInfoShowProgress
                infoShowChapter = ReaderSetting.mInfoShowChapter
            },
        )
    }
}

/**
 * 阅读方向选项。
 *
 * 用 [LinkedHashMap] 保证顺序：下拉里按「从上到下 → 从左到右 → 从右到左」排，
 * 与阅读器内设置页同一顺序、同一文案。移除过的两个模式如果当前正被选中，
 * 也放进来当兜底，否则下拉会显示成第一项。
 */
private fun readingDirectionEntries(): LinkedHashMap<Int, Int> {
    val entries =
        linkedMapOf(
            ComicCategories.READER_MODE_STRIPT to bookR.string.book_read_direction_top2bottom_continuous,
            ComicCategories.READER_MODE_PAGE_VERTICAL_TTB to bookR.string.book_read_direction_top2bottom_page,
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR to bookR.string.book_read_direction_left2right_single,
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_LTR to bookR.string.book_read_direction_left2right_double,
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_RTL to bookR.string.book_read_direction_right2left_single,
            ComicCategories.READER_MODE_PAGE_HORIZONTAL_DOUBLE_RTL to bookR.string.book_read_direction_right2left_double,
        )
    val current = ReaderSetting.mReaderMode
    if (!entries.containsKey(current)) {
        when (current) {
            ComicCategories.READER_MODE_STANDARD -> entries[ComicCategories.READER_MODE_STANDARD] = bookR.string.book_comic_standard
            ComicCategories.READER_MODE_PAGE_VERTICAL_BTT ->
                entries[ComicCategories.READER_MODE_PAGE_VERTICAL_BTT] =
                    bookR.string.book_comic_page_vertical_btt
        }
    }
    return entries
}

private fun areaEntries(): LinkedHashMap<Int, Int> =
    linkedMapOf(
        ComicCategories.CLOSE to bookR.string.book_reader_close,
        ComicCategories.AREA_ADAPTIVE to bookR.string.book_reader_adaptive,
        ComicCategories.AREA_LEFT_RIGHT to bookR.string.book_reader_left_right,
        ComicCategories.AREA_L_SHAPE to bookR.string.book_reader_l_shape,
    )

private fun scrollModeEntries(): LinkedHashMap<Int, Int> =
    linkedMapOf(
        ComicCategories.SCROLL_CUSTOM to bookR.string.book_custom_pixel,
        ComicCategories.SCROLL_HALF to bookR.string.book_screen_height_half,
        ComicCategories.PAGE to bookR.string.book_page,
    )

private fun readerThemeEntries(): LinkedHashMap<Int, Int> =
    linkedMapOf(
        ReaderSetting.THEME_FOLLOW to bookR.string.book_reader_theme_follow,
        ReaderSetting.THEME_LIGHT to bookR.string.book_reader_theme_light,
        ReaderSetting.THEME_DARK to bookR.string.book_reader_theme_dark,
    )

private fun deviceDirectionEntries(): LinkedHashMap<Int, Int> =
    linkedMapOf(
        ReaderSetting.DEVICE_FOLLOW_SYSTEM to bookR.string.book_reader_follow_system,
        ReaderSetting.DEVICE_LANDSCAPE to bookR.string.book_reader_landscape,
        ReaderSetting.DEVICE_PORTRAIT to bookR.string.book_reader_portrait,
    )

private fun infoPositionEntries(): LinkedHashMap<Int, Int> =
    linkedMapOf(
        ReaderSetting.INFO_TOP_START to bookR.string.book_reader_info_top_start,
        ReaderSetting.INFO_TOP_END to bookR.string.book_reader_info_top_end,
        ReaderSetting.INFO_BOTTOM_START to bookR.string.book_reader_info_bottom_start,
        ReaderSetting.INFO_BOTTOM_END to bookR.string.book_reader_info_bottom_end,
        ReaderSetting.INFO_OFF to bookR.string.book_reader_close,
    )

/** 轻小说阅读设置：与小说阅读器内设置面板共用同一套 ReaderSetting 偏好 */
@Composable
fun NovelSettingsScreen(
    onBack: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /** 恢复本页默认值；默认空实现兼容其它调用方 */
    onResetDefaults: () -> Unit = {},
) {
    var paged by remember { mutableStateOf(ReaderSetting.mNovelPaged) }
    var dualColumn by remember { mutableStateOf(ReaderSetting.mNovelDualColumn) }
    var dualHalfPage by remember { mutableStateOf(ReaderSetting.mNovelDualHalfPage) }
    var tapPage by remember { mutableStateOf(ReaderSetting.mNovelTapPage) }
    var volumeKeyPage by remember { mutableStateOf(ReaderSetting.mNovelVolumeKeyPage) }
    var reverseVolumeKeyPage by remember { mutableStateOf(ReaderSetting.mNovelReverseVolumeKeyPage) }
    var keepScreenOn by remember { mutableStateOf(ReaderSetting.mKeepScreenOn) }
    var breakReminder by remember { mutableIntStateOf(ReaderSetting.mNovelBreakReminderMinutes) }
    var pageLines by remember { mutableIntStateOf(ReaderSetting.mNovelPageLines) }
    var fontSize by remember { mutableIntStateOf(ReaderSetting.mNovelFontSize) }
    var lineHeight by remember { mutableIntStateOf(ReaderSetting.mNovelLineHeight) }
    var paragraphSpacing by remember { mutableIntStateOf(ReaderSetting.mNovelParagraphSpacing) }
    var sidePadding by remember { mutableIntStateOf(ReaderSetting.mNovelSidePadding) }
    var firstLineIndent by remember { mutableStateOf(ReaderSetting.mNovelFirstLineIndent) }
    var novelAutoFormat by remember { mutableStateOf(ReaderSetting.mNovelAutoFormat) }
    var justify by remember { mutableStateOf(ReaderSetting.mNovelJustify) }
    var novelTheme by remember { mutableIntStateOf(ReaderSetting.mNovelTheme) }

    val pageModes = listOf(uiString(UiR.string.base_ui_vertical), uiString(UiR.string.base_ui_horizontal))
    val themes = readerThemeEntries()
    // 开启自动排版时只展示统一缩进与按字号计算的段距，手动值仍保留在偏好中，关闭后恢复
    val effectiveParagraphSpacing =
        if (novelAutoFormat) novelAutoParagraphSpacing(fontSize) else paragraphSpacing
    val effectiveFirstLineIndent = novelAutoFormat || firstLineIndent

    SettingPageScaffold(title = stringResource(bookR.string.book_novel_section), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(stringResource(bookR.string.book_reader_group_read))
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_mode),
            value = pageModes[if (paged) 1 else 0],
            options = pageModes,
            onSelect = { index ->
                paged = index == 1
                ReaderSetting.saveNovelPaged(paged)
            },
        )
        if (paged) {
            SettingSwitchRow(
                title = uiString(UiR.string.base_ui_dual),
                description = uiString(UiR.string.base_ui_dual_hint),
                checked = dualColumn,
                onCheckedChange = {
                    dualColumn = it
                    ReaderSetting.saveNovelDualColumn(it)
                },
            )
            if (dualColumn) {
                SettingSwitchRow(
                    title = stringResource(bookR.string.book_novel_dual_half_page),
                    description = stringResource(bookR.string.book_novel_dual_half_page_hint),
                    checked = dualHalfPage,
                    onCheckedChange = {
                        dualHalfPage = it
                        ReaderSetting.saveNovelDualHalfPage(it)
                    },
                )
            }
        }
        if (!paged) {
            SettingSliderRow(
                title = uiString(UiR.string.base_ui_lines),
                valueText = if (pageLines == 0) uiString(UiR.string.base_ui_full) else uiString(UiR.string.base_ui_lines_count, pageLines),
                value = pageLines.toFloat(),
                range = ReaderSetting.NOVEL_PAGE_LINES_MIN.toFloat()..ReaderSetting.NOVEL_PAGE_LINES_MAX.toFloat(),
                onValueChange = {
                    pageLines = it.toInt()
                    ReaderSetting.saveNovelPageLines(pageLines)
                },
            )
        }
        SettingSectionTitle(stringResource(bookR.string.book_reader_group_click))
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_tap_turn),
            checked = tapPage,
            onCheckedChange = {
                tapPage = it
                ReaderSetting.saveNovelTapPage(it)
            },
        )
        VolumeKeyPageRows(
            enabled = volumeKeyPage,
            reversed = reverseVolumeKeyPage,
            onEnabledChange = {
                volumeKeyPage = it
                ReaderSetting.saveNovelVolumeKeyPage(it)
            },
            onReversedChange = {
                reverseVolumeKeyPage = it
                ReaderSetting.saveNovelReverseVolumeKeyPage(it)
            },
        )
        SettingSectionTitle(stringResource(MainR.string.settings_group_reading_assist))
        SettingSwitchRow(
            title = stringResource(bookR.string.book_reader_keep_screen_on),
            description = stringResource(bookR.string.book_reader_keep_screen_on_hint),
            checked = keepScreenOn,
            onCheckedChange = {
                keepScreenOn = it
                ReaderSetting.saveKeepScreenOn(it)
            },
        )
        ReadingBreakReminderRow(
            minutes = breakReminder,
            onMinutesChange = { minutes ->
                ReaderSetting.saveNovelBreakReminderMinutes(minutes)
                breakReminder = ReaderSetting.mNovelBreakReminderMinutes
            },
        )

        SettingSectionTitle(uiString(UiR.string.base_ui_layout))
        SettingSliderRow(
            title = uiString(UiR.string.base_ui_text_size),
            valueText = "${fontSize}sp",
            value = fontSize.toFloat(),
            range = ReaderSetting.NOVEL_FONT_MIN.toFloat()..ReaderSetting.NOVEL_FONT_MAX.toFloat(),
            onValueChange = {
                fontSize = it.toInt()
                ReaderSetting.saveNovelFontSize(fontSize)
            },
        )
        SettingSliderRow(
            title = uiString(UiR.string.base_ui_line_height),
            valueText = "$lineHeight%",
            value = lineHeight.toFloat(),
            range = ReaderSetting.NOVEL_LINE_HEIGHT_MIN.toFloat()..ReaderSetting.NOVEL_LINE_HEIGHT_MAX.toFloat(),
            onValueChange = {
                lineHeight = it.toInt()
                ReaderSetting.saveNovelLineHeight(lineHeight)
            },
        )
        SettingSliderRow(
            title = uiString(UiR.string.base_ui_paragraph),
            valueText = "${effectiveParagraphSpacing}dp",
            value = effectiveParagraphSpacing.toFloat(),
            range = ReaderSetting.NOVEL_PARA_SPACING_MIN.toFloat()..ReaderSetting.NOVEL_PARA_SPACING_MAX.toFloat(),
            onValueChange = {
                paragraphSpacing = it.toInt()
                ReaderSetting.saveNovelParagraphSpacing(paragraphSpacing)
                // 手动拖动段距即视为接管排版，关闭自动排版以保留刚设置的手动值
                if (novelAutoFormat) {
                    novelAutoFormat = false
                    ReaderSetting.saveNovelAutoFormat(false)
                }
            },
        )
        SettingSliderRow(
            title = uiString(UiR.string.base_ui_margin),
            valueText = "${sidePadding}dp",
            value = sidePadding.toFloat(),
            range = ReaderSetting.NOVEL_SIDE_PADDING_MIN.toFloat()..ReaderSetting.NOVEL_SIDE_PADDING_MAX.toFloat(),
            onValueChange = {
                sidePadding = it.toInt()
                ReaderSetting.saveNovelSidePadding(sidePadding)
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_indent),
            checked = effectiveFirstLineIndent,
            onCheckedChange = {
                firstLineIndent = it
                ReaderSetting.saveNovelFirstLineIndent(it)
                // 手动切换缩进会关闭自动排版，避免后续编辑继续覆盖手动值
                if (novelAutoFormat) {
                    novelAutoFormat = false
                    ReaderSetting.saveNovelAutoFormat(false)
                }
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_justify),
            checked = justify,
            onCheckedChange = {
                justify = it
                ReaderSetting.saveNovelJustify(it)
            },
        )
        SettingSwitchRow(
            title = stringResource(bookR.string.book_novel_auto_format),
            description = stringResource(bookR.string.book_novel_auto_format_hint),
            checked = novelAutoFormat,
            onCheckedChange = {
                novelAutoFormat = it
                ReaderSetting.saveNovelAutoFormat(it)
            },
        )

        SettingSectionTitle(uiString(UiR.string.base_ui_display))
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_reader_theme),
            value = stringResource(themes.getValue(novelTheme)),
            options = themes.values.map { stringResource(it) },
            onSelect = { index ->
                novelTheme = themes.keys.elementAt(index)
                ReaderSetting.saveNovelTheme(novelTheme)
            },
        )
        ResetSettingsRow(
            onReset = {
                onResetDefaults()
                // 回调已写入默认值并 sync，重新读取偏好，保证本页控件状态一致
                paged = ReaderSetting.mNovelPaged
                dualColumn = ReaderSetting.mNovelDualColumn
                dualHalfPage = ReaderSetting.mNovelDualHalfPage
                tapPage = ReaderSetting.mNovelTapPage
                volumeKeyPage = ReaderSetting.mNovelVolumeKeyPage
                reverseVolumeKeyPage = ReaderSetting.mNovelReverseVolumeKeyPage
                keepScreenOn = ReaderSetting.mKeepScreenOn
                breakReminder = ReaderSetting.mNovelBreakReminderMinutes
                pageLines = ReaderSetting.mNovelPageLines
                fontSize = ReaderSetting.mNovelFontSize
                lineHeight = ReaderSetting.mNovelLineHeight
                paragraphSpacing = ReaderSetting.mNovelParagraphSpacing
                sidePadding = ReaderSetting.mNovelSidePadding
                firstLineIndent = ReaderSetting.mNovelFirstLineIndent
                novelAutoFormat = ReaderSetting.mNovelAutoFormat
                justify = ReaderSetting.mNovelJustify
                novelTheme = ReaderSetting.mNovelTheme
            },
        )
    }
}

/** 漫画与小说设置页共用的休息提醒下拉行，选中值由调用方写回各自偏好。 */
@Composable
private fun ReadingBreakReminderRow(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
) {
    val values = ReadingBreakInterval.options
    // 0 仍显示关闭，其余档位共用同一个分钟模板，避免为每个档位维护重复资源。
    val options =
        values.map { value ->
            if (value == ReadingBreakInterval.OFF) {
                stringResource(bookR.string.book_reader_break_off)
            } else {
                stringResource(bookR.string.book_reader_break_minutes, value)
            }
        }
    val selected = values.indexOf(ReadingBreakInterval.normalizeMinutes(minutes)).coerceAtLeast(0)
    SettingSelectRow(
        title = stringResource(bookR.string.book_reader_break_reminder),
        value = options[selected],
        options = options,
        onSelect = { index ->
            onMinutesChange(values.getOrElse(index) { ReadingBreakInterval.OFF })
        },
    )
}

/** 信息栏内容的一段：与阅读器内设置页的格子按钮同款。 */
@Composable
private fun InfoContentChip(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    FilterChip(
        selected = checked,
        onClick = { onCheckedChange(!checked) },
        label = {
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
            )
        },
    )
}

/** 音量键翻页关闭时保留方向选择，重新启用后继续使用。 */
@Composable
private fun VolumeKeyPageRows(
    enabled: Boolean,
    reversed: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onReversedChange: (Boolean) -> Unit,
) {
    SettingSwitchRow(
        title = stringResource(bookR.string.book_reader_volume_key_page),
        description = stringResource(bookR.string.book_reader_volume_key_page_hint),
        checked = enabled,
        onCheckedChange = onEnabledChange,
    )
    SettingSwitchRow(
        title = stringResource(bookR.string.book_reader_reverse_volume_key_page),
        description = stringResource(bookR.string.book_reader_reverse_volume_key_page_hint),
        checked = reversed,
        enabled = enabled,
        onCheckedChange = onReversedChange,
    )
}
