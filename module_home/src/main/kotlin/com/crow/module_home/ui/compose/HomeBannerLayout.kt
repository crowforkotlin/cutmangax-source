package com.crow.module_home.ui.compose

import com.crow.base.tools.extensions.WindowSizeClass
import kotlin.math.ceil

/** 横幅尺寸与完整可见张数。 */
internal data class HomeBannerStripLayout(
    val cardWidth: Float,
    val cardHeight: Float,
    val visibleCount: Int,
    val horizontalPadding: Float = 16f,
)

internal const val HOME_BANNER_GAP = 12f
internal const val HOME_POSTER_GAP = 14f
internal const val HOME_POSTER_PADDING = 16f
internal const val HOME_BANNER_RATIO = 900f / 435f

/** 没有已加载轮播时使用首屏的默认数量。 */
internal fun homeSkeletonBannerCount(cachedCount: Int): Int = cachedCount.takeIf { it > 0 } ?: 5

internal fun homeBannerSize(
    width: Float,
    viewport: Float,
    ratio: Float,
): Pair<Float, Float> {
    if (!ratio.isFinite() || ratio <= 0f) return 0f to 0f
    val available = width.coerceAtLeast(0f)
    val height = minOf(available / ratio, viewport.coerceAtLeast(0f), minOf(360f, maxOf(96f, viewport * 0.44f)))
    return minOf(available, height * ratio) to height
}

internal fun homeBannerStripLayout(
    width: Float,
    viewport: Float,
    count: Int,
    ratio: Float = HOME_BANNER_RATIO,
): HomeBannerStripLayout? {
    if (!width.isFinite() || !viewport.isFinite() || width <= 0f || viewport <= 0f || count <= 0) return null
    if (!ratio.isFinite() || ratio <= 0f) return null
    val padding = minOf(HOME_POSTER_PADDING, width * 0.04f)
    val available = width - padding * 2
    val maxCardWidth = homeBannerSize(width, viewport, ratio).first
    val preferredSlots =
        when {
            count == 2 && available >= 260f * 2 + HOME_BANNER_GAP -> 2
            width >= 1400f -> 3
            width >= 700f -> 2
            else -> 1
        }
    // 短窗限制单图高度时增加完整张数，避免大片留白。
    val requiredSlots = ceil((available + HOME_BANNER_GAP) / (maxCardWidth + HOME_BANNER_GAP)).toInt()
    val slots = minOf(count, maxOf(preferredSlots, requiredSlots))
    val cardWidth = minOf((available - HOME_BANNER_GAP * (slots - 1)) / slots, maxCardWidth).coerceAtLeast(0f)
    val stripWidth = cardWidth * slots + HOME_BANNER_GAP * (slots - 1)
    return HomeBannerStripLayout(cardWidth, cardWidth / ratio, slots, (width - stripWidth) / 2)
}

internal fun homePosterWidth(
    width: Float,
    fontScale: Float,
): Float {
    if (!width.isFinite() || width <= 0f) return 0f
    val scale = if (fontScale.isFinite()) maxOf(1f, fontScale) else 1f
    val available = (width - HOME_POSTER_PADDING * 2).coerceAtLeast(0f)
    if (available == 0f) return width
    val preferredWidth = (96f + (width - 420f).coerceIn(0f, 780f) * 0.11f) * scale
    val slots = ((available + HOME_POSTER_GAP) / (preferredWidth + HOME_POSTER_GAP)).toInt().coerceIn(1, 8)
    return minOf((available - HOME_POSTER_GAP * (slots - 1)) / slots, 210f * scale)
}

internal fun homeTopicColumns(width: Float): Int = if (width >= WindowSizeClass.WIDTH_MEDIUM) 2 else 1

/** 按可见整张数分配实际像素，余数留在边缘间距内。 */
internal fun bannerPageWidth(
    availableSpace: Int,
    pageSpacing: Int,
    visibleCount: Int,
): Int = ((availableSpace - pageSpacing * (visibleCount - 1)) / visibleCount).coerceAtLeast(1)

internal fun canScrollBannerStrip(
    count: Int,
    layout: HomeBannerStripLayout,
): Boolean = count > layout.visibleCount

/** 有限轮播在两端转向，末端由实际可滚动状态判断。 */
internal data class BannerStep(
    val page: Int,
    val forward: Boolean,
)

internal fun nextBannerStep(
    current: Int,
    forward: Boolean,
    canScrollForward: Boolean,
    canScrollBackward: Boolean,
    pageCount: Int,
): BannerStep? {
    if (pageCount < 2) return null
    val direction =
        when {
            forward && !canScrollForward -> false
            !forward && !canScrollBackward -> true
            else -> forward
        }
    if (direction && canScrollForward) {
        val next = (current + 1).coerceAtMost(pageCount - 1)
        if (next > current) return BannerStep(next, true)
    }
    if (!direction && canScrollBackward) {
        val next = (current - 1).coerceAtLeast(0)
        // 末端吸附位置可能仍是第零页。
        if (next < current || current == 0) return BannerStep(next, false)
    }
    return null
}
