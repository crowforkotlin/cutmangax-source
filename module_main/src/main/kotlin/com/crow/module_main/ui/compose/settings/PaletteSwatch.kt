package com.crow.module_main.ui.compose.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * 调色板色块。
 *
 * 结构：
 * 64dp 圆角方块（surfaceContainer）里嵌一个 48dp 圆，圆内是同一色相的三个明度块，
 * 选中时中心浮出 primaryContainer 圆 + 对勾，并用尺寸动画过渡。
 *
 * 三个明度块不用 HCT 数值（本仓库没有 materialkolor），
 * 而是沿用本仓库的色相/明度关系，保证色块预览与选中后的主题观感一致。
 */
@Composable
fun PaletteSwatch(
    baseColor: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SwatchCard(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        circle = {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .drawBehind { drawCircle(tone(baseColor, 0.82f)) },
            ) {
                // 两个 24dp 方块被父级 CircleShape 裁掉外角，视觉上就是圆的左下 / 右下两瓣
                Surface(
                    color = tone(baseColor, 0.92f),
                    modifier = Modifier.align(Alignment.BottomStart).size(24.dp),
                ) {}
                Surface(
                    color = tone(baseColor, 0.60f),
                    modifier = Modifier.align(Alignment.BottomEnd).size(24.dp),
                ) {}
            }
        },
    )
}

/**
 * 自定义色入口。
 *
 * 自定义色用同一个卡片外壳装一个完整色环，表示"任意色"；
 * 外观与预设块一致，选中态也复用同一套勾选动画。
 */
@Composable
fun CustomSwatch(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SwatchCard(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        circle = {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.sweepGradient(HUE_RING),
                            radius = size.minDimension / 2f,
                        )
                    },
            )
        },
    )
}

/** 卡片外壳：圆角底 + 内容 + 选中态勾选 */
@Composable
private fun SwatchCard(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circle: @Composable () -> Unit,
) {
    val containerSize by animateDpAsState(if (selected) 28.dp else 0.dp, label = "swatch_container")
    val iconSize by animateDpAsState(if (selected) 16.dp else 0.dp, label = "swatch_icon")
    // 在 @Composable 作用域里先取色：drawBehind 的 lambda 不是 @Composable，读不了 MaterialTheme
    val checkContainerColor = MaterialTheme.colorScheme.primaryContainer
    val checkIconColor = MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        modifier =
            modifier
                .size(64.dp)
                .semantics {
                    this.selected = selected
                    role = Role.RadioButton
                },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        enabled = enabled,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.Center)) { circle() }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .size(containerSize)
                        .drawBehind { drawCircle(checkContainerColor) },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize).align(Alignment.Center),
                    tint = checkIconColor,
                )
            }
        }
    }
}

/** 同色相、指定明度的颜色 */
private fun tone(
    base: Color,
    lightness: Float,
): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    val sat = hsv[1].coerceIn(0.30f, 0.80f) * 0.72f
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], sat, lightness)))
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
