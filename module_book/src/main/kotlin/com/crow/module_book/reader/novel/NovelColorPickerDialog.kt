@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crow.base.ui.compose.ThemeSlider
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 取色器。
 *
 * 用 HSV 三个滑块而不是色轮：滑块能精确调、能复现，也不需要引入第三方取色库。
 * 背景与字体颜色共用这一个对话框，标题区分。
 */
@Composable
fun NovelColorPickerDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    // 黑色和白色无法反推出原色相，三个滑条须独立保留选择。
    val initial = remember(initialArgb) { hsvOf(initialArgb) }
    var hue by remember(initialArgb) { mutableStateOf(initial.first) }
    var saturation by remember(initialArgb) { mutableStateOf(initial.second) }
    var value by remember(initialArgb) { mutableStateOf(initial.third) }

    val color = Color.hsv(hue, saturation, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .height(dimensionResource(baseR.dimen.base_dp40))
                                .fillMaxWidth(0.35f)
                                .background(color, RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)))
                                .border(
                                    width = dimensionResource(baseR.dimen.base_dp1),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)),
                                ),
                    )
                    Text(
                        text = NovelAppearance.hexOf(color.toArgb()),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                PickerSlider(
                    label = uiString(UiR.string.base_ui_hue),
                    value = hue,
                    valueText = "${hue.toInt()}°",
                    range = 0f..360f,
                    trackColors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                    onValueChange = { hue = it },
                )
                PickerSlider(
                    label = uiString(UiR.string.base_ui_saturation),
                    value = saturation,
                    valueText = "${(saturation * 100).toInt()}%",
                    range = 0f..1f,
                    onValueChange = { saturation = it },
                )
                PickerSlider(
                    label = uiString(UiR.string.base_ui_brightness),
                    value = value,
                    valueText = "${(value * 100).toInt()}%",
                    range = 0f..1f,
                    onValueChange = { value = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(color.toArgb()) }) {
                Text(
                    text =
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_confirm),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text =
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_cancel),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
private fun PickerSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    trackColors: List<Color>? = null,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ThemeSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            trackColors = trackColors,
            modifier =
                Modifier.semantics {
                    contentDescription = label
                    stateDescription = valueText
                },
        )
    }
}

/** 色相使用角度，保证预览与滑条刻度采用同一量纲。 */
internal fun hsvOf(argb: Int): Triple<Float, Float, Float> {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue =
        when {
            delta == 0f -> 0f
            max == r -> ((g - b) / delta % 6f + 6f) % 6f / 6f
            max == g -> ((b - r) / delta + 2f) / 6f
            else -> ((r - g) / delta + 4f) / 6f
        }
    val saturation = if (max == 0f) 0f else delta / max
    return Triple(hue * 360f, saturation, max)
}
