package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** 嵌入详情把章节放在信息下方，独立页面仍按实际宽度选择布局。 */
val LocalEmbeddedDetail = staticCompositionLocalOf { false }

internal data class DetailHeaderLayout(
    val coverWidth: Float,
    val sideBySide: Boolean,
)

internal fun detailHeaderLayout(
    width: Float,
    fontScale: Float,
    availableHeight: Float = Float.POSITIVE_INFINITY,
): DetailHeaderLayout {
    val available = width.coerceAtLeast(0f)
    val scale = maxOf(1f, fontScale)
    val heightLimitedWidth = availableHeight.coerceAtLeast(0f) * 0.4f * 0.75f
    val cover = minOf(available, (available * 0.32f).coerceIn(96f, 180f), heightLimitedWidth)
    val sideBySide = available - cover - 10f >= 160f * scale
    return DetailHeaderLayout(cover, sideBySide)
}

/** 按容器剩余空间安排封面与信息，避免大字号把文字挤成窄列。 */
@Composable
fun DetailCoverAndMeta(
    modifier: Modifier = Modifier,
    cover: @Composable (Modifier) -> Unit,
    meta: @Composable () -> Unit,
) {
    val scale = LocalDensity.current.fontScale
    // 懒列表的高度约束可能无限，使用随窗口变化的配置高度并预留顶栏空间。
    val availableHeight = (LocalConfiguration.current.screenHeightDp - 96).coerceAtLeast(0).toFloat()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layout = detailHeaderLayout(maxWidth.value, scale, availableHeight)
        if (layout.sideBySide) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                cover(Modifier.width(layout.coverWidth.dp))
                Box(Modifier.weight(1f)) { meta() }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                cover(Modifier.width(layout.coverWidth.dp))
                Box(Modifier.fillMaxWidth()) { meta() }
            }
        }
    }
}
