package com.crow.mangax.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * 公用升降序按钮。
 *
 * 双箭头沿用目录原有比例，仅高亮当前生效的一侧；图标使用主题色、圆头细线与 48dp 点击区，
 * 保证与目录其他图标按钮的视觉重量一致。
 */
@Composable
public fun SortDirectionButton(
    descending: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Box(
        modifier =
            modifier
                .size(detailActionHitSize)
                .clip(RoundedCornerShape(detailActionCornerRadius))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(detailActionIconSize)) {
            val stroke = detailActionStrokeWidth.toPx()
            // 左侧上箭头代表升序，右侧下箭头代表降序；未生效的一侧降低透明度
            val upColor = if (descending) inactiveColor else activeColor
            val downColor = if (descending) activeColor else inactiveColor

            fun drawArrowLine(
                startX: Float,
                startY: Float,
                endX: Float,
                endY: Float,
                color: Color,
            ) {
                drawLine(
                    color = color,
                    start = Offset(size.width * startX, size.height * startY),
                    end = Offset(size.width * endX, size.height * endY),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

            drawArrowLine(0.3f, 0.8f, 0.3f, 0.2f, upColor)
            drawArrowLine(0.3f, 0.2f, 0.14f, 0.4f, upColor)
            drawArrowLine(0.3f, 0.2f, 0.46f, 0.4f, upColor)
            drawArrowLine(0.7f, 0.2f, 0.7f, 0.8f, downColor)
            drawArrowLine(0.7f, 0.8f, 0.54f, 0.6f, downColor)
            drawArrowLine(0.7f, 0.8f, 0.86f, 0.6f, downColor)
        }
    }
}
