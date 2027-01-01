package com.crow.mangax.tools.extensions

/** 海报网格使用实际容器宽度，包含两侧留白与列间距。 */
const val POSTER_GRID_HORIZONTAL_PADDING_DP = 16f
const val POSTER_GRID_SPACING_DP = 14f

fun resolvePosterGridColumns(
    availableWidth: Float,
    fontScale: Float,
    preferredColumns: Int,
    windowWidth: Float = availableWidth,
): Int {
    val scale = maxOf(1f, fontScale)
    val contentWidth = (availableWidth - 2 * POSTER_GRID_HORIZONTAL_PADDING_DP).coerceAtLeast(0f)
    // 普通字号保持手机三列，宽窗分栏按窗口与容器的宽度差平滑增加可读宽度。
    val paneAllowance = (windowWidth - availableWidth - 120f).coerceIn(0f, 240f) / 240f * 44f
    val automaticWidth = 100f + (availableWidth - 360f).coerceIn(0f, 240f) * 0.2f + paneAllowance
    val minWidth =
        if (preferredColumns > 0) {
            100f * scale
        } else {
            automaticWidth * maxOf(1f, scale / 1.3f)
        }
    val readableColumns = ((contentWidth + POSTER_GRID_SPACING_DP) / (minWidth + POSTER_GRID_SPACING_DP)).toInt().coerceAtLeast(1)
    return if (preferredColumns > 0) {
        preferredColumns.coerceIn(2, 6).coerceAtMost(readableColumns)
    } else {
        readableColumns.coerceAtMost(6)
    }
}

/** 图文列表按实际容器宽度分列，普通字号不重复缩减可用列数。 */
fun resolveWorkListColumns(
    availableWidth: Float,
    fontScale: Float,
    windowWidth: Float = availableWidth,
): Int {
    val width = minOf(availableWidth, windowWidth).coerceAtLeast(0f)
    val contentWidth = (width - 2 * POSTER_GRID_HORIZONTAL_PADDING_DP).coerceAtLeast(0f)
    // 窄窗口保留正文宽度，宽窗口逐渐增加每列的阅读空间。
    val baseWidth = 334f + (width - 720f).coerceIn(0f, 280f) / 280f * 26f
    val minWidth = baseWidth * maxOf(1f, fontScale / 1.3f)
    return ((contentWidth + POSTER_GRID_SPACING_DP) / (minWidth + POSTER_GRID_SPACING_DP)).toInt().coerceIn(1, 5)
}

/** 封面随卡片宽度增长，短窗口和大字号保留正文空间。 */
fun resolveWorkListCoverWidth(
    contentWidth: Float,
    windowHeight: Float,
    fontScale: Float,
): Float {
    val width = contentWidth.coerceAtLeast(0f)
    val heightLimit = (windowHeight * 0.48f).coerceIn(120f, 240f)
    val textWidth = minOf(width * 0.68f, 160f * maxOf(1f, fontScale / 1.2f))
    return minOf(width * 0.35f, 168f, heightLimit * 0.7f, (width - 12f - textWidth).coerceAtLeast(0f))
}
