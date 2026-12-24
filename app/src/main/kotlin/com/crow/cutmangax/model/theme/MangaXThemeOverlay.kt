package com.crow.cutmangax.model.theme

import android.content.Context
import android.os.Build
import com.crow.cutmangax.R
import com.crow.mangax.model.MangaXPalettePresets
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt

/**
 * 把用户选的种子色映射到一套 XML 页面用的主题覆盖样式。
 *
 * XML 的 `colorPrimary`、`colorSurface*` 只能在主题里静态声明，
 * 所以预生成 24 套样式（色环每 15° 一档），由 MainActivity 在 onCreate 里 `setTheme()`。
 *
 * 三种取值来源，优先级从高到低：
 * 1. 动态色彩（Android 12+）：读系统壁纸强调色，吸附到最近的一档
 * 2. 高对比度 + 深色：在预设主题上叠加纯黑 Overlay
 * 3. 用户手选/自定义的色系
 */
object MangaXThemeOverlay {
    /** 取当前应使用的主题样式 */
    fun resolveTheme(context: Context? = null): Int {
        // 自定义色在 XML 侧只能吸附到最近的一档（主题是编译期资源）
        val index =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MangaXPreferencesConfig.mDynamicColor) {
                dynamicPresetIndex(context)
            } else if (MangaXPreferencesConfig.mUsingCustomSeed) {
                MangaXPalettePresets.nearestIndex(MangaXPreferencesConfig.mEffectiveSeed)
            } else {
                MangaXPalettePresets.indexOf(MangaXPreferencesConfig.mThemeSeed)
            }
        return MangaXPresetStyles.THEMES[index]
    }

    /**
     * 系统壁纸强调色 → 最近的一档。
     *
     * 之前用 `Resources.getSystem().getIdentifier(...)` 取 system_accent1_500，
     * 那个方式在多数机型上拿不到值（返回 0），于是永远回落到品牌蓝——
     * 表现就是"开了动态色彩，除了 Compose 页面以外还是默认蓝"。
     * 改为直接读 android.R.color.system_accent1_500（API 31+ 公开资源）。
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    private fun dynamicPresetIndex(context: Context?): Int {
        val ctx = context ?: return MangaXPalettePresets.BRAND_INDEX
        val accent =
            runCatching { ctx.getColor(android.R.color.system_accent1_500) }
                .getOrElse { return MangaXPalettePresets.BRAND_INDEX }
        return MangaXPalettePresets.nearestIndex(accent)
    }

    /**
     * 是否需要叠加纯黑覆盖层。
     *
     * 只按"高对比度 + 深色"判断：浅色下没有"纯黑背景"的语义。
     */
    fun shouldApplyBlackOverlay(): Boolean = MangaXPreferencesConfig.mBlackBackground && MangaXThemeExt.isDarkMode()
}
