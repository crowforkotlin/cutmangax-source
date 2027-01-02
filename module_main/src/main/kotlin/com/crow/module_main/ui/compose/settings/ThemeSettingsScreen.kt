package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPalettePresets
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 主题与色彩（Compose 版）。
 *
 * 调色板 = 11 个预设色系 + 1 个自定义入口（彩色圆盘）。
 * 自定义色是**任意色值**：Compose 页面按该色的色相 + 饱和度现算整套配色
 * （见 MangaXTheme 的 useFullSeed）；XML 页面仍受编译期资源限制，
 * 由 MangaXThemeOverlay 按色相吸附到最近一档。
 */
@Composable
fun ThemeSettingsScreen(
    onBack: () -> Unit,
    onDarkModeChange: (Int) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onHighContrastChange: (Boolean) -> Unit,
    onPresetPick: (Int) -> Unit,
    onCustomPick: (Int) -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
    /** 恢复本页默认值；默认空实现兼容其它调用方 */
    onResetDefaults: () -> Unit = {},
) {
    var darkMode by remember { mutableStateOf(MangaXPreferencesConfig.mTheme) }
    var dynamicColor by remember { mutableStateOf(MangaXPreferencesConfig.mDynamicColor) }
    var highContrast by remember { mutableStateOf(MangaXPreferencesConfig.mBlackBackground) }
    var presetSeed by remember { mutableStateOf(MangaXPreferencesConfig.mThemeSeed) }
    var customSeed by remember { mutableStateOf(MangaXPreferencesConfig.mCustomSeed) }
    var showWheel by remember { mutableStateOf(false) }

    val darkModeLabels = listOf(uiString(UiR.string.base_ui_system), uiString(UiR.string.base_ui_light), uiString(UiR.string.base_ui_dark))

    SettingPageScaffold(title = uiString(UiR.string.base_ui_theme), onBack = onBack, embedded = embedded) {
        SettingSelectRow(
            title = uiString(UiR.string.base_ui_dark_mode),
            value = darkModeLabels[darkMode.coerceIn(0, 2)],
            options = darkModeLabels,
            onSelect = { index ->
                darkMode = index
                onDarkModeChange(index)
            },
        )
        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_dynamic),
            description = uiString(UiR.string.base_ui_dynamic_hint),
            checked = dynamicColor,
            onCheckedChange = {
                dynamicColor = it
                onDynamicColorChange(it)
            },
        )

        SettingSwitchRow(
            title = uiString(UiR.string.base_ui_contrast),
            description = uiString(UiR.string.base_ui_black),
            checked = highContrast,
            onCheckedChange = {
                highContrast = it
                onHighContrastChange(it)
            },
        )

        SettingSectionTitle(uiString(UiR.string.base_ui_palette))
        PaletteGrid(
            dynamicColor = dynamicColor,
            presetSeed = presetSeed,
            customSeed = customSeed,
            onPresetClick = { color ->
                presetSeed = color
                customSeed = 0
                onPresetPick(color)
            },
            onCustomClick = { showWheel = true },
        )

        if (dynamicColor) {
            Text(
                text = uiString(UiR.string.base_ui_palette_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = SettingsCompactPadding),
            )
        }
        ResetSettingsRow(
            onReset = {
                onResetDefaults()
                // 回调已写入默认值，重新读取偏好，保证本页控件状态与持久化一致
                darkMode = MangaXPreferencesConfig.mTheme
                dynamicColor = MangaXPreferencesConfig.mDynamicColor
                highContrast = MangaXPreferencesConfig.mBlackBackground
                presetSeed = MangaXPreferencesConfig.mThemeSeed
                customSeed = MangaXPreferencesConfig.mCustomSeed
                showWheel = false
            },
        )
    }

    if (showWheel) {
        ColorWheelDialog(
            initial = if (customSeed != 0) customSeed else presetSeed,
            onDismiss = { showWheel = false },
            onConfirm = { picked ->
                customSeed = picked
                onCustomPick(picked)
                showWheel = false
            },
        )
    }
}

/**
 * 调色板：11 个预设 + 自定义入口。
 *
 * 用 FlowRow 而不是固定列数：色块尺寸固定 64dp，
 * 一行放几个交给屏幕宽度决定，窄屏不会把最后一个色块挤出屏幕。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteGrid(
    dynamicColor: Boolean,
    presetSeed: Int,
    customSeed: Int,
    onPresetClick: (Int) -> Unit,
    onCustomClick: () -> Unit,
) {
    val dimmed = if (dynamicColor) Modifier.alpha(0.35f) else Modifier

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        MangaXPalettePresets.SEEDS.forEach { color ->
            PaletteSwatch(
                baseColor = Color(color),
                selected = !dynamicColor && customSeed == 0 && color == presetSeed,
                enabled = !dynamicColor,
                onClick = { onPresetClick(color) },
                modifier = Modifier.padding(4.dp).then(dimmed),
            )
        }
        CustomSwatch(
            selected = !dynamicColor && customSeed != 0,
            enabled = !dynamicColor,
            onClick = onCustomClick,
            modifier = Modifier.padding(4.dp).then(dimmed),
        )
    }
}

/**
 * 自定义取色：一个完整色盘。
 *
 * 圆盘同时表达色相与饱和度——角度是色相，半径是饱和度（圆心为白，外缘最浓），
 * 指针拖到哪里，取到的就是那一点的颜色。不再单独放饱和度滑杆：
 * 滑杆与圆盘表达的是同一个自由度，两个控件反而互相打架。
 *
 * 明度固定为 1：主题配色的明暗由调色板公式决定（浅色 0.52 / 深色 0.78），
 * 这里再叠一层明度只会让预览和实际结果对不上。圆盘的半径（饱和度）是有效的——
 * 自定义色在 Compose 页面会按它缩放整套配色的鲜艳度。
 */
@Composable
private fun ColorWheelDialog(
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(initial, hsv)
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    // 饱和度有下限：纯白/纯灰没有色相，选到中心会让主题色无从生成
    var sat by remember { mutableFloatStateOf(hsv[1].coerceIn(MIN_SAT, 1f)) }

    val pickedArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 1f))
    val picked = Color(pickedArgb)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(uiString(UiR.string.base_ui_custom_color)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ColorDisc(
                    hue = hue,
                    saturation = sat,
                    onPick = { h, s ->
                        hue = h
                        sat = s
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(picked))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "#%06X".format(0xFFFFFF and pickedArgb),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickedArgb) }) {
                Text(uiString(UiR.string.base_ui_apply), color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_cancel),
                )
            }
        },
    )
}

/**
 * 全色圆盘。
 *
 * 画法是两层叠加：先铺一圈色相扫掠（角度 = 色相），再叠一个中心白、边缘透明的
 * 径向渐变，白色混进去就等于降低饱和度——所以圆盘上每一点正好是 HSV(色相, 半径, 1)，
 * 指针位置、预览色块、取到的 ARGB 三者一致。
 */
@Composable
private fun ColorDisc(
    hue: Float,
    saturation: Float,
    onPick: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier =
            modifier
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val (h, s) = hueSatAt(offset, size.width.toFloat(), size.height.toFloat())
                        onPick(h, s)
                    }
                }.pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        val (h, s) = hueSatAt(change.position, size.width.toFloat(), size.height.toFloat())
                        onPick(h, s)
                    }
                },
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val markerRadius = 9.dp.toPx()

        drawCircle(brush = Brush.sweepGradient(HUE_RING), radius = radius, center = center)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                ),
            radius = radius,
            center = center,
        )

        val angle = Math.toRadians(hue.toDouble())
        // 指针贴边时往里收一点，否则圆环会被画布裁掉一半
        val markerDist = (radius * saturation).coerceAtMost(radius - markerRadius)
        val marker =
            Offset(
                center.x + (markerDist * cos(angle)).toFloat(),
                center.y + (markerDist * sin(angle)).toFloat(),
            )
        // 双层描边：浅色区域靠深色外圈、深色区域靠白圈，指针在整块圆盘上都看得见
        drawCircle(
            color = Color.White,
            radius = markerRadius,
            center = marker,
            style = Stroke(width = 3.dp.toPx()),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.25f),
            radius = markerRadius + 1.dp.toPx(),
            center = marker,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/** 饱和度下限：低于这个值色相不稳定，主题色会跳到红色 */
private const val MIN_SAT = 0.2f

/** 圆盘上的落点 → (色相, 饱和度) */
private fun hueSatAt(
    offset: Offset,
    w: Float,
    h: Float,
): Pair<Float, Float> {
    val dx = offset.x - w / 2f
    val dy = offset.y - h / 2f
    val radius = minOf(w, h) / 2f
    val hue = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() % 360f) + 360f) % 360f
    val sat = (hypot(dx, dy) / radius).coerceIn(MIN_SAT, 1f)
    return hue to sat
}

/** 色环的七个锚点：红→黄→绿→青→蓝→洋红→红 */
private val HUE_RING =
    listOf(
        Color.Red,
        Color.Yellow,
        Color.Green,
        Color.Cyan,
        Color.Blue,
        Color.Magenta,
        Color.Red,
    )
