@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.base.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** 保留 Material 滑条的手势和读屏行为，使各页面的轨道与滑块尺寸一致。 */
@Composable
fun ThemeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    trackColors: List<Color>? = null,
) {
    val colors = MaterialTheme.colorScheme
    val thumbColor = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    val inactiveColor = colors.onSurface.copy(alpha = if (enabled) 0.18f else 0.12f)
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interactionSource,
        thumb = {
            Box(
                Modifier
                    .size(width = 8.dp, height = 24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(thumbColor),
            )
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val span = valueRange.endInclusive - valueRange.start
                val fraction = if (span > 0f) ((state.value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
                val radius = CornerRadius(size.height / 2f)
                val rtl = layoutDirection == LayoutDirection.Rtl
                val gradient = trackColors?.takeIf { enabled && it.size >= 2 }
                if (gradient != null) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(if (rtl) gradient.asReversed() else gradient),
                        cornerRadius = radius,
                    )
                } else {
                    drawRoundRect(color = inactiveColor, cornerRadius = radius)
                    val edge = size.width * fraction
                    clipRect(
                        left = if (rtl) size.width - edge else 0f,
                        right = if (rtl) size.width else edge,
                    ) {
                        drawRoundRect(color = thumbColor, cornerRadius = radius)
                    }
                }
            }
        },
    )
}
