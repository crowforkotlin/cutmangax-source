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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 嵌入详情把章节放在信息下方，独立页面仍按实际宽度选择布局。 */
val LocalEmbeddedDetail = staticCompositionLocalOf { false }

/** 详情页按实际内容视口分栏，嵌入时由外层负责分栏。 */
data class DetailPaneLayout(
    val wide: Boolean,
    val sidebarWidth: Float,
    val gap: Float,
)

fun resolveDetailPaneLayout(
    width: Float,
    height: Float,
    fontScale: Float,
    embedded: Boolean,
): DetailPaneLayout {
    val w = width.coerceAtLeast(0f)
    val scale = maxOf(1f, fontScale)
    val gap = 16f
    val wide = !embedded && height >= 240f && w >= 680f && w >= 540f * scale + gap
    val sidebar = if (wide) minOf(420f * scale, w * 0.42f, w - 300f * scale - gap).coerceAtLeast(0f) else 0f
    return DetailPaneLayout(wide, sidebar, gap)
}

/** 在滚动容器外提供可用高度，避免懒列表的无限高度约束放大封面。 */
val LocalDetailViewportHeight = staticCompositionLocalOf { Dp.Unspecified }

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
    val viewport = LocalDetailViewportHeight.current
    val availableHeight =
        if (viewport == Dp.Unspecified) (LocalConfiguration.current.screenHeightDp - 96).coerceAtLeast(0).toFloat() else viewport.value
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
