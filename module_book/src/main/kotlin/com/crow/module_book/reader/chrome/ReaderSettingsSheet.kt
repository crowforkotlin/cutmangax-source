@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.crow.base.ui.compose.ThemeSlider
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.ui.compose.BottomSheetSize
import com.crow.module_book.ui.compose.MangaXBottomSheet
import com.crow.base.R as baseR

// 滚到末尾后的向上余量留在设置列表内，避免弹层继续处理滚动和惯性。
internal object ReaderSettingsScrollBoundary : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = Offset(x = 0f, y = available.y.coerceAtMost(0f))

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity = Velocity(x = 0f, y = available.y.coerceAtMost(0f))
}

/**
 * 阅读设置页。
 *
 * 用 [MangaXBottomSheet] 而不是新 Activity / DialogFragment：设置页只在控件层内部
 * 开合，不碰 Activity 与 Fragment 的生命周期，所以打开再关闭时阅读列表不会重建、
 * 滚动位置与当前页都保持原样。
 *
 * 颜色与字体来自外层 [com.crow.mangax.ui.compose.theme.MangaXTheme]——ModalBottomSheet
 * 是同一棵组合树的子组合，MaterialTheme 与 LocalTextStyle 会一起带进来。
 *
 * 分三组：阅读（读什么、怎么排）、点击与翻页（点屏幕发生什么）、显示（观感）。
 * 「翻页动画」「翻页距离」之所以和分区方式同组，是因为分区方式为「关闭」时点击不触发
 * 翻页，这两项也就没有意义——放在一起才能用一条隐藏规则说清楚。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderSettingsSheet(
    visible: Boolean,
    readingMode: Int,
    brightness: Float,
    deviceDirection: Int,
    areaRatio: Int,
    firstPageAlone: Boolean,
    readerTheme: Int,
    prefetchCount: Int,
    area: Int,
    areaAnimation: Boolean,
    scrollMode: Int,
    scrollValue: Int,
    volumeKeyPage: Boolean,
    reverseVolumeKeyPage: Boolean,
    keepScreenOn: Boolean,
    infoPosition: Int,
    infoShowPage: Boolean,
    infoShowTime: Boolean,
    infoShowProgress: Boolean,
    infoShowChapter: Boolean,
    onDismiss: () -> Unit,
    onModePick: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onDeviceDirectionPick: (Int) -> Unit,
    onAreaRatioChange: (Int) -> Unit,
    onFirstPageAloneChange: (Boolean) -> Unit,
    onReaderThemeChange: (Int) -> Unit,
    onPrefetchChange: (Int) -> Unit,
    onAreaChange: (Int) -> Unit,
    onAreaAnimationChange: (Boolean) -> Unit,
    onScrollModeChange: (Int) -> Unit,
    onScrollValueChange: (Int) -> Unit,
    onVolumeKeyPageChange: (Boolean) -> Unit,
    onReverseVolumeKeyPageChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onInfoPositionChange: (Int) -> Unit,
    onInfoContentChange: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    perComicModeRemember: Boolean? = null,
    onPerComicModeChange: (Boolean) -> Unit = {},
) {
    if (!visible) return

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

            // ===== 阅读 =====
            ReaderGroupTitle(stringResource(R.string.book_reader_group_read))

            ReaderDirectionRow(
                readingMode = readingMode,
                onModePick = onModePick,
            )

            // 身份缺失时传 null，直接隐藏开关，避免写入无归属的覆盖记录。
            if (perComicModeRemember != null) {
                ReaderSwitchRow(
                    title = stringResource(R.string.book_reader_per_comic_mode),
                    hint = stringResource(R.string.book_reader_per_comic_mode_hint),
                    checked = perComicModeRemember,
                    onCheckedChange = onPerComicModeChange,
                )
            }

            // 只有双列模式才有「一面两页」的分组，所以这个开关只在双列下出现
            if (readingMode == 6 || readingMode == 7) {
                ReaderSwitchRow(
                    title = stringResource(R.string.book_reader_first_page_alone),
                    hint = stringResource(R.string.book_reader_first_page_alone_hint),
                    checked = firstPageAlone,
                    onCheckedChange = onFirstPageAloneChange,
                )
            }

            ReaderSectionTitle(stringResource(R.string.book_prefetch_count).trimStart('>', ' '))
            ReaderHint(stringResource(R.string.book_prefetch_tips))
            ReaderSliderRow(
                label = stringResource(R.string.book_prefetch_count).trimStart('>', ' '),
                value = prefetchCount.toFloat(),
                valueText = prefetchCount.toString(),
                range = 0f..10f,
                onValueChange = { onPrefetchChange(it.toInt()) },
            )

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

            // ===== 点击与翻页 =====
            ReaderGroupTitle(stringResource(R.string.book_reader_group_click))

            ReaderSectionTitle(stringResource(R.string.book_reader_area_mode))
            ReaderHint(stringResource(R.string.book_reader_area_mode_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                areas.forEach { (value, labelRes) ->
                    FilterChip(
                        selected = area == value,
                        onClick = { onAreaChange(value) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            if (area == 0) {
                // 分区关闭时下面三项都没有意义，用一句说明代替
                ReaderHint(
                    text = stringResource(R.string.book_reader_area_off_hint),
                    modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp5)),
                )
            } else {
                ReaderSectionTitle(stringResource(R.string.book_reader_area_center_width))
                ReaderHint(stringResource(R.string.book_reader_area_width_hint))
                ReaderSliderRow(
                    label = stringResource(R.string.book_reader_area_center_width),
                    value = areaRatio.toFloat(),
                    valueText = stringResource(R.string.book_reader_percent, areaRatio),
                    range = ReaderSetting.MIN_AREA_RATIO.toFloat()..ReaderSetting.MAX_AREA_RATIO.toFloat(),
                    onValueChange = { onAreaRatioChange(it.toInt()) },
                )

                ReaderSectionTitle(stringResource(R.string.book_reader_page_animation))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf(false to R.string.book_reader_close, true to R.string.book_enable).forEach { (value, labelRes) ->
                        FilterChip(
                            selected = areaAnimation == value,
                            onClick = { onAreaAnimationChange(value) },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                        )
                    }
                }

                ReaderSectionTitle(stringResource(R.string.book_reader_turn_page_distance))
                ReaderHint(stringResource(R.string.book_reader_turn_page_distance_hint))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    scrollModes.forEach { (value, labelRes) ->
                        FilterChip(
                            selected = scrollMode == value,
                            onClick = { onScrollModeChange(value) },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                        )
                    }
                }
                if (scrollMode == 1) {
                    ReaderSliderRow(
                        label = stringResource(R.string.book_reader_turn_page_distance),
                        value = scrollValue.toFloat(),
                        valueText = stringResource(R.string.book_reader_pixel_value, scrollValue),
                        range = 0f..2000f,
                        onValueChange = { onScrollValueChange(it.toInt()) },
                    )
                }
            }

            // ===== 显示 =====
            ReaderGroupTitle(stringResource(R.string.book_reader_group_display))

            ReaderSectionTitle(stringResource(R.string.book_reader_brightness))
            ReaderSliderRow(
                label = stringResource(R.string.book_reader_brightness),
                value = brightness,
                valueText = stringResource(R.string.book_reader_percent, brightness.toInt()),
                range = 0f..100f,
                onValueChange = { onBrightnessChange(it.toInt()) },
            )

            ReaderSectionTitle(stringResource(R.string.book_reader_theme))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                readerThemes.forEach { (value, labelRes) ->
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

            ReaderSectionTitle(stringResource(R.string.book_reader_device_direction))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                deviceDirections.forEach { (value, labelRes) ->
                    FilterChip(
                        selected = deviceDirection == value,
                        onClick = { onDeviceDirectionPick(value) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            ReaderSectionTitle(stringResource(R.string.book_reader_info_bar))
            ReaderHint(stringResource(R.string.book_reader_info_bar_position_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                infoPositions.forEach { (value, labelRes) ->
                    FilterChip(
                        selected = infoPosition == value,
                        onClick = { onInfoPositionChange(value) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }
            if (infoPosition != 4) {
                ReaderSectionTitle(stringResource(R.string.book_reader_info_bar_content))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    infoContents.forEach { item ->
                        val checked =
                            when (item.index) {
                                0 -> infoShowPage
                                1 -> infoShowTime
                                2 -> infoShowProgress
                                else -> infoShowChapter
                            }
                        FilterChip(
                            selected = checked,
                            onClick = {
                                onInfoContentChange(
                                    if (item.index == 0) !checked else infoShowPage,
                                    if (item.index == 1) !checked else infoShowTime,
                                    if (item.index == 2) !checked else infoShowProgress,
                                    if (item.index == 3) !checked else infoShowChapter,
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 阅读方向的可选项：取值必须与 `ComicCategories` 的常量一致。
 *
 * 文案统一写成「方向(形态)」，按翻页方向分组排列：
 * 从上到下（连续 / 翻页）、从左到右（单页 / 双列）、从右到左（单页 / 双列）。
 *
 * 「经典」（竖向列表 + 上一话/下一话按钮）与「从下至上(翻页)」没有列进来；
 * 「适配宽度」「横向连续」需要改各模式 Fragment 的排版逻辑，不在本次范围。
 */
private val readingDirections =
    listOf(
        0 to R.string.book_read_direction_top2bottom_continuous,
        4 to R.string.book_read_direction_top2bottom_page,
        2 to R.string.book_read_direction_left2right_single,
        6 to R.string.book_read_direction_left2right_double,
        3 to R.string.book_read_direction_right2left_single,
        7 to R.string.book_read_direction_right2left_double,
    )

/**
 * 不在下拉里、但仍可能被旧设置选中的模式的名字。
 *
 * 保留名字是为了当前值仍能正确显示，而不是回退成列表第一项。
 */
private val readingDirectionsLegacy =
    mapOf(
        1 to R.string.book_comic_standard,
        5 to R.string.book_comic_page_vertical_btt,
    )

/** 点击区域的可选项：取值与 `ComicCategories.AREA_*` / `CLOSE` 一致。 */
private val areas =
    listOf(
        0 to R.string.book_reader_close,
        1 to R.string.book_reader_adaptive,
        2 to R.string.book_reader_left_right,
        3 to R.string.book_reader_l_shape,
    )

/** 翻页距离模式：取值与 `ComicCategories.SCROLL_CUSTOM` / `SCROLL_HALF` / `PAGE` 一致。 */
private val scrollModes =
    listOf(
        1 to R.string.book_custom_pixel,
        2 to R.string.book_screen_height_half,
        3 to R.string.book_page,
    )

/** 信息栏位置：取值与 `ReaderSetting.INFO_*` 一致。 */
private val infoPositions =
    listOf(
        ReaderSetting.INFO_TOP_START to R.string.book_reader_info_top_start,
        ReaderSetting.INFO_TOP_END to R.string.book_reader_info_top_end,
        ReaderSetting.INFO_BOTTOM_START to R.string.book_reader_info_bottom_start,
        ReaderSetting.INFO_BOTTOM_END to R.string.book_reader_info_bottom_end,
        ReaderSetting.INFO_OFF to R.string.book_reader_close,
    )

/** 信息栏内容四段，index 用于回调里区分。 */
private val infoContents =
    listOf(
        InfoContentItem(0, R.string.book_reader_info_page),
        InfoContentItem(1, R.string.book_reader_info_time),
        InfoContentItem(2, R.string.book_reader_info_progress),
        InfoContentItem(3, R.string.book_reader_info_chapter),
    )

private data class InfoContentItem(
    val index: Int,
    val labelRes: Int,
)

/** 阅读器主题的可选项：取值与 `ReaderSetting.THEME_*` 一致。 */
private val readerThemes =
    listOf(
        ReaderSetting.THEME_FOLLOW to R.string.book_reader_theme_follow,
        ReaderSetting.THEME_LIGHT to R.string.book_reader_theme_light,
        ReaderSetting.THEME_DARK to R.string.book_reader_theme_dark,
    )

/** 屏幕方向的可选项：取值与 `ReaderSetting.DEVICE_*` 一致。 */
private val deviceDirections =
    listOf(
        ReaderSetting.DEVICE_FOLLOW_SYSTEM to R.string.book_reader_follow_system,
        ReaderSetting.DEVICE_LANDSCAPE to R.string.book_reader_landscape,
        ReaderSetting.DEVICE_PORTRAIT to R.string.book_reader_portrait,
    )

/**
 * 阅读方向一行：左侧标题、右侧下拉。
 *
 * 形式是「左侧标题 + 右侧下拉」：
 * 只在需要时展开一个菜单，比六七个常驻 chip 更省空间。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderDirectionRow(
    readingMode: Int,
    onModePick: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel =
        readingDirections.firstOrNull { it.first == readingMode }?.second
            ?: readingDirectionsLegacy[readingMode]
            ?: readingDirections.first().second

    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        Text(
            text = stringResource(R.string.book_read_direction),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 8.dp).align(Alignment.CenterVertically),
        )
        Box(Modifier.align(Alignment.CenterVertically)) {
            TextButton(onClick = { expanded = true }) {
                Text(
                    text = stringResource(currentLabel),
                    fontWeight = FontWeight.Bold,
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
                readingDirections.forEach { (mode, labelRes) ->
                    DropdownMenuItem(
                        modifier = Modifier.semantics { selected = readingMode == mode },
                        text = { Text(stringResource(labelRes)) },
                        onClick = {
                            expanded = false
                            onModePick(mode)
                        },
                        trailingIcon = {
                            if (readingMode == mode) {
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

/** 主开关关闭时保留反转选择，启用后继续使用原选择。 */
@Composable
internal fun ReaderVolumeKeyRows(
    volumeKeyPage: Boolean,
    reverseVolumeKeyPage: Boolean,
    onVolumeKeyPageChange: (Boolean) -> Unit,
    onReverseVolumeKeyPageChange: (Boolean) -> Unit,
) {
    ReaderSwitchRow(
        title = stringResource(R.string.book_reader_volume_key_page),
        hint = stringResource(R.string.book_reader_volume_key_page_hint),
        checked = volumeKeyPage,
        onCheckedChange = onVolumeKeyPageChange,
    )
    ReaderSwitchRow(
        title = stringResource(R.string.book_reader_reverse_volume_key_page),
        hint = stringResource(R.string.book_reader_reverse_volume_key_page_hint),
        checked = reverseVolumeKeyPage,
        enabled = volumeKeyPage,
        onCheckedChange = onReverseVolumeKeyPageChange,
    )
}

/** 带说明文字与开关的一行。 */
@Composable
internal fun ReaderSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(baseR.dimen.base_dp10))
                .heightIn(min = 48.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

/**
 * 分组标题：大分类用 primary 色，上方一条分隔线把它和上一组断开。
 *
 * 与 [ReaderSectionTitle]（组内条目标题，用 onSurfaceVariant）刻意区分：
 * 大分类有颜色，条目只是说明性文字，避免一页全是彩色标题、层级糊在一起。
 */
@Composable
internal fun ReaderGroupTitle(text: String) {
    HorizontalDivider(
        modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp15)),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp10)),
    )
}

/** 组内条目标题：不上色，只比正文重一点。 */
@Composable
internal fun ReaderSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier.padding(
                top = dimensionResource(baseR.dimen.base_dp15),
                bottom = dimensionResource(baseR.dimen.base_dp2_5),
            ),
    )
}

/** 条目下方的小字说明。 */
@Composable
internal fun ReaderHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
    )
}

/**
 * 带数值的滑块行。
 *
 * 数值直接显示在标题右侧而不是用 Slider 的浮标：设置页里同时有多根滑块，
 * 浮标会互相遮挡，而且用户改完想确认当前值时不希望再拖一次。
 */
@Composable
internal fun ReaderSliderRow(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    // 数值单独一行靠右，滑块单独一行占满内容宽度：两端都与上面的条目文字对齐
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
        ThemeSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        stateDescription = valueText
                    },
        )
    }
}
