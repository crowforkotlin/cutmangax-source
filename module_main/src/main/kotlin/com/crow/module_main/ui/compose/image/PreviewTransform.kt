package com.crow.module_main.ui.compose.image

import kotlin.math.min

internal data class PreviewTransform(
    val scale: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
)

internal data class PreviewBounds(
    val width: Float,
    val height: Float,
    val imageWidth: Float,
    val imageHeight: Float,
) {
    private val fit =
        if (width > 0 && height > 0 && imageWidth > 0 && imageHeight > 0) {
            min(width / imageWidth, height / imageHeight)
        } else {
            0f
        }

    fun transform(
        current: PreviewTransform,
        zoom: Float,
        panX: Float,
        panY: Float,
        focalX: Float,
        focalY: Float,
    ): PreviewTransform {
        if (fit <= 0f || !zoom.isFinite() || zoom <= 0f || !current.scale.isFinite() || current.scale <= 0f) {
            return PreviewTransform()
        }
        val scale = (current.scale * zoom).coerceIn(1f, 4f)
        if (scale == 1f) return PreviewTransform()
        val ratio = scale / current.scale
        val centerX = if (focalX.isFinite()) focalX - width / 2f else 0f
        val centerY = if (focalY.isFinite()) focalY - height / 2f else 0f
        val x = centerX - (centerX - current.x) * ratio + if (panX.isFinite()) panX else 0f
        val y = centerY - (centerY - current.y) * ratio + if (panY.isFinite()) panY else 0f
        // 适配留黑的方向不能按整个视口计算拖动范围。
        val maxX = ((imageWidth * fit * scale - width) / 2f).coerceAtLeast(0f)
        val maxY = ((imageHeight * fit * scale - height) / 2f).coerceAtLeast(0f)
        return PreviewTransform(
            scale,
            if (maxX == 0f) 0f else x.coerceIn(-maxX, maxX),
            if (maxY == 0f) 0f else y.coerceIn(-maxY, maxY),
        )
    }
}
