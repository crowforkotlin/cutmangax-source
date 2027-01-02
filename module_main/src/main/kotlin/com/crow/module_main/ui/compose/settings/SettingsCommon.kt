@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_main.ui.compose.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crow.base.ui.compose.ThemeSlider
import kotlinx.coroutines.delay

// 一行文字时保留舒展的点击区域，多行和大字号交给内容撑高。
internal val SettingsRowMinHeight = 60.dp
internal val SettingsRowPadding = 15.dp
internal val SettingsCompactPadding = 10.dp

private const val SETTINGS_LOCATE_HIGHLIGHT_MS = 650L
private const val SETTINGS_LOCATE_FADE_MS = 250

/** 一次性定位请求：限定目标页，序号用于区分同页重复点击 */
internal data class SettingsLocateRequest(
    val tab: SettingsTab,
    val targetTitle: String,
    val sequence: Long,
)

/** 仅注入详情页内部的定位目标，避免根页菜单与标签导航被误触发 */
internal data class SettingsLocateTarget(
    val title: String,
    val sequence: Long,
    val onConsumed: (Long) -> Unit,
)

internal val LocalSettingsLocate = staticCompositionLocalOf<SettingsLocateTarget?> { null }

/** 只有标题命中的控件根节点才申请滚动与高亮，避免所有行监听或嵌套重复定位 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.settingsLocateEffect(title: String): Modifier {
    val target = LocalSettingsLocate.current
    return if (target != null && target.title == title) {
        val requester = remember { BringIntoViewRequester() }
        val highlight = remember { Animatable(0f) }
        var positioned by remember { mutableStateOf(false) }
        LaunchedEffect(target.sequence, positioned) {
            if (!positioned) return@LaunchedEffect
            // 等布局完成后再滚动，避免新进入详情页时坐标尚未确定
            requester.bringIntoView()
            highlight.snapTo(1f)
            delay(SETTINGS_LOCATE_HIGHLIGHT_MS)
            highlight.animateTo(0f, tween(SETTINGS_LOCATE_FADE_MS))
            target.onConsumed(target.sequence)
        }
        val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = highlight.value * 0.18f)
        this
            .bringIntoViewRequester(requester)
            .onGloballyPositioned { positioned = true }
            .background(highlightColor)
    } else {
        this
    }
}

/**
 * 设置页的通用组件。
 *
 * 与 XML 版最大的区别：颜色全部来自 [MaterialTheme.colorScheme]，
 * 换主题色时自动跟随，不需要 recreate，也不需要预生成主题样式。
 * 这是迁移到 Compose 的核心收益。
 */
@Composable
fun SettingSectionTitle(
    text: String,
    horizontalPadding: Dp = 24.dp,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsLocateEffect(text)
                .semantics { heading() }
                .padding(start = horizontalPadding, end = horizontalPadding, top = 25.dp, bottom = 7.5.dp),
    )
}

/** 跳转行：标题 + 可选副标题 + 可选当前值 + 箭头 */
@Composable
fun SettingRow(
    title: String,
    description: String? = null,
    value: String? = null,
    showArrow: Boolean = true,
    /** 标题左侧的图标；为空时不占位，行的缩进与原来完全一致 */
    icon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsLocateEffect(title)
                .then(
                    when {
                        onClick == null -> Modifier
                        onLongClick == null -> Modifier.clickable(onClick = onClick)
                        else ->
                            Modifier.combinedClickable(
                                onClick = onClick,
                                onLongClick = onLongClick,
                                onLongClickLabel = onLongClickLabel,
                            )
                    },
                ).heightIn(min = SettingsRowMinHeight)
                .padding(horizontal = 24.dp, vertical = SettingsRowPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = MaterialTheme.colorScheme
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        if (value == null) {
            SettingLabels(title, description, colors.onSurface, colors.onSurfaceVariant, Modifier.weight(1f))
        } else {
            SettingValueLabels(title, description, value, Modifier.weight(1f))
        }
        if (showArrow) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun SettingRadioRow(
    title: String,
    selected: Boolean,
    description: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = SettingsRowMinHeight)
                .padding(horizontal = 24.dp, vertical = SettingsCompactPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        SettingLabels(
            title = title,
            description = description,
            titleColor = if (selected) colors.primary else colors.onSurface,
            descriptionColor = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 一级菜单和双栏导航共用的条目，只有双栏条目具有选中语义。 */
@Composable
fun SettingNavRow(
    title: String,
    selected: Boolean?,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    description: String? = null,
    showArrow: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (selected == true) colors.onSecondaryContainer else colors.onSurface
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected == true) colors.secondaryContainer else Color.Transparent)
                .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
                .clickable(onClick = onClick)
                .heightIn(min = SettingsRowMinHeight)
                .padding(horizontal = 16.dp, vertical = 12.5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected == true) foreground else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected == true) FontWeight.SemiBold else FontWeight.Normal,
                color = foreground,
            )
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected == true) foreground else colors.onSurfaceVariant,
                )
            }
        }
        if (showArrow) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 开关行 */
@Composable
fun SettingSwitchRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val titleColor = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val descriptionColor = if (enabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.38f)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsLocateEffect(title)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ).heightIn(min = SettingsRowMinHeight)
                .padding(horizontal = 24.dp, vertical = SettingsRowPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabels(title, description, titleColor, descriptionColor, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 值与标题宽度不足时分行，保持值在阅读方向的末端。 */
@Composable
private fun SettingValueLabels(
    title: String,
    description: String?,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    SettingValueLayout(
        modifier = modifier,
        label = { SettingLabels(title, description, colors.onSurface, colors.onSurfaceVariant) },
        value = { Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.primary) },
    )
}

/** 单次测量标题和值，空间不足时分行，按阅读方向放置。 */
@Composable
private fun SettingValueLayout(
    modifier: Modifier,
    stackedValue: Boolean = false,
    label: @Composable () -> Unit,
    value: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Box { label() }
            Box { value() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val labelPlaceable = measurables[0].measure(loose)
        val valuePlaceable = measurables[1].measure(loose)
        val gap = 8.dp.roundToPx()
        val combinedWidth = labelPlaceable.width + gap + valuePlaceable.width
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(constraints.minWidth, combinedWidth)
        val stacked = stackedValue || combinedWidth > width
        val verticalGap = if (stacked) 4.dp.roundToPx() else 0
        val contentHeight =
            if (stacked) {
                labelPlaceable.height + verticalGap + valuePlaceable.height
            } else {
                maxOf(labelPlaceable.height, valuePlaceable.height)
            }
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            if (stacked) {
                labelPlaceable.placeRelative(0, 0)
                val valueX = if (stackedValue) 0 else width - valuePlaceable.width
                valuePlaceable.placeRelative(valueX, labelPlaceable.height + verticalGap)
            } else {
                labelPlaceable.placeRelative(0, (height - labelPlaceable.height) / 2)
                valuePlaceable.placeRelative(width - valuePlaceable.width, (height - valuePlaceable.height) / 2)
            }
        }
    }
}

@Composable
private fun SettingLabels(
    title: String,
    description: String?,
    titleColor: Color,
    descriptionColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodySmall, color = descriptionColor)
        }
    }
}

/**
 * 选择行：标题 + 当前值（主题色），点击在行右下角弹出选单。
 *
 * 不再把选项一股脑铺在页面上：选项多了页面会变成表单，而且默认收起时
 * 用户只需要看到"当前选了什么"。也不画箭头——箭头在 Material 里表示"进入下一页"，
 * 这里是就地选择，两者语义不同。
 */
@Composable
fun SettingSelectRow(
    title: String,
    value: String,
    options: List<String>,
    enabled: Boolean = true,
    stackedValue: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // 行被禁用时收起已展开的选单，避免恢复启用后选单意外再次弹出
    LaunchedEffect(enabled) {
        if (!enabled) {
            expanded = false
        }
    }
    val colors = MaterialTheme.colorScheme
    val titleColor =
        if (enabled) {
            colors.onSurface
        } else {
            colors.onSurface.copy(alpha = 0.38f)
        }
    val valueColor =
        if (enabled) {
            colors.primary
        } else {
            colors.primary.copy(alpha = 0.38f)
        }
    SettingValueLayout(
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsLocateEffect(title)
                .clickable(enabled = enabled) { expanded = true }
                .heightIn(min = SettingsRowMinHeight)
                .padding(horizontal = 24.dp, vertical = 17.5.dp),
        stackedValue = stackedValue,
        label = {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
        },
        value = {
            Box {
                Text(
                    text = value,
                    style = if (stackedValue) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = valueColor,
                )
                SettingSelectMenu(
                    expanded = expanded && enabled,
                    value = value,
                    options = options,
                    onDismiss = { expanded = false },
                    onSelect = { index ->
                        expanded = false
                        onSelect(index)
                    },
                )
            }
        },
    )
}

@Composable
private fun BoxScope.SettingSelectMenu(
    expanded: Boolean,
    value: String,
    options: List<String>,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.align(Alignment.BottomEnd),
    ) {
        options.forEachIndexed { index, label ->
            DropdownMenuItem(
                modifier = Modifier.semantics { selected = label == value },
                text = {
                    Text(
                        text = label,
                        color =
                            if (label == value) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                },
                onClick = { onSelect(index) },
            )
        }
    }
}

/**
 * 带数值显示的滑块行。
 *
 * 数值放右侧而不是用 Slider 的浮标：设置页里连续几根滑块时浮标会互相遮挡，
 * 而且用户想确认当前值时不该再拖一次。
 */
@Composable
fun SettingSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    // 标题与数值一行、滑块单独一行：滑块要占满可用宽度才好拖，
    // 和标题挤一行只剩半截。
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .settingsLocateEffect(title)
                .padding(top = SettingsCompactPadding, bottom = 5.dp),
    ) {
        SettingValueLabels(title, null, valueText, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        // 左右与其它行同一内边距：滑块两端要和上面的标题、右侧数值对齐，
        // 不能顶到屏幕边缘
        ThemeSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .semantics {
                        contentDescription = title
                        stateDescription = valueText
                    },
        )
    }
}

internal val LocalSettingsPageScroll = staticCompositionLocalOf<ScrollState?> { null }

@Composable
fun SettingPageScaffold(
    title: String,
    onBack: () -> Unit,
    embedded: Boolean = false,
    content: @Composable () -> Unit,
) {
    val pageScroll = LocalSettingsPageScroll.current ?: rememberScrollState()
    SettingsPageFrame(title, onBack, embedded) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(pageScroll)
                .padding(bottom = 24.dp),
        ) {
            content()
        }
    }
}

/** 右栏已由外层提供标题和系统栏留白，支持自带下拉刷新的详情共用同一外壳。 */
@Composable
internal fun SettingsPageFrame(
    title: String,
    onBack: () -> Unit,
    embedded: Boolean,
    content: @Composable () -> Unit,
) {
    if (embedded) {
        content()
        return
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { content() }
    }
}

/** 圆形色块，选中时描边 */
@Composable
fun ColorDot(
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (selected) {
                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    } else {
                        Modifier
                    },
                ),
    )
}
