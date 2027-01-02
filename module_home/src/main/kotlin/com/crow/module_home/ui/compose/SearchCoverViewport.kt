package com.crow.module_home.ui.compose

/** 使用网格视口为首屏预留筛选和文字空间，尺寸不随滚动变化。 */
internal fun resolveSearchCoverWidth(
    viewportHeight: Float,
    fontScale: Float,
    coverPoster: Boolean,
    hasFilterRow: Boolean,
    normalMaxWidth: Float,
    hasAuthor: Boolean = false,
): Float {
    if (!viewportHeight.isFinite() || viewportHeight <= 0f) return normalMaxWidth
    val scale = maxOf(1f, fontScale)
    val rows = if (hasFilterRow) 3 else 2
    // 筛选行和操作行保留触控高度，字号增大时预留额外空间。
    val header = 16f + rows * 48f + rows * (scale - 1.2f).coerceAtLeast(0f) * 24f
    // 经典样式在图下预留标题、作者及副标题的行数，海报文字位于图内。
    val labels = if (coverPoster) 0f else (if (hasAuthor) 112f else 80f) * scale + 4f
    val imageHeight = (viewportHeight - header - 14f - 8f - labels).coerceAtLeast(0f)
    val ratio = if (coverPoster) 9f / 16f else 3f / 4f
    // 极短窗口仍保持可读宽度，由滚动容纳超出的内容。
    return (imageHeight * ratio).coerceIn(minOf(maxOf(108f, 96f * scale), normalMaxWidth), normalMaxWidth)
}
