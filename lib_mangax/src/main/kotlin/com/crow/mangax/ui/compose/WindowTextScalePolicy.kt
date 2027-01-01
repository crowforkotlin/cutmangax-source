package com.crow.mangax.ui.compose

import com.crow.mangax.tools.extensions.MangaXUiScale

/** 宽窗适当增加字号，大字体时收敛额外倍率以保留可用空间。 */
fun windowTextBoost(
    widthDp: Float,
    systemFontScale: Float,
): Float {
    if (!widthDp.isFinite() || widthDp <= 600f) return 1f
    val widthBoost =
        if (widthDp <= 800f) {
            (widthDp - 600f) / 200f * 0.10f
        } else {
            0.10f + (widthDp - 800f).coerceAtMost(400f) / 400f * 0.07f
        }
    val systemScale = if (systemFontScale.isFinite()) systemFontScale.coerceAtLeast(1f) else 1f
    val attenuation = (1f - (systemScale - 1f) * 0.8f).coerceIn(0.2f, 1f)
    return 1f + widthBoost * attenuation
}

internal fun safeTextPreference(value: Float): Float = if (value.isFinite()) value.coerceIn(MangaXUiScale.MIN, MangaXUiScale.MAX) else 1f

/** 从系统倍率重新计算，避免嵌入详情时重复叠加界面设置。 */
internal fun textDensityScale(
    system: Float,
    boost: Float,
    preference: Float,
): Float = system * boost * safeTextPreference(preference)
