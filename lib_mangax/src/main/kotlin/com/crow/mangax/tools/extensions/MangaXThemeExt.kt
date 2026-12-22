@file:Suppress("MemberVisibilityCanBePrivate")

package com.crow.mangax.tools.extensions

import android.content.res.Configuration
import com.crow.base.application.app
import com.crow.mangax.R
import com.crow.mangax.model.MangaXPreferencesConfig

object MangaXThemeExt {
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2

    fun getString(): String =
        when (MangaXPreferencesConfig.mTheme) {
            SYSTEM -> app.getString(R.string.mangax_theme_system)
            LIGHT -> app.getString(R.string.mangax_theme_light)
            DARK -> app.getString(R.string.mangax_theme_dark)
            else -> app.getString(R.string.mangax_theme_system)
        }

    /**
     * 当前是否深色。
     *
     * 必须优先看应用内设置：用户在设置里选了"浅色"，而系统是深色时，
     * 旧实现会落进系统分支返回 true，导致页面是浅色、文字按深色取色（白字看不见）。
     * 只有"跟随系统"才去读系统配置。
     */
    fun isDarkMode(): Boolean =
        when (MangaXPreferencesConfig.mTheme) {
            DARK -> true
            LIGHT -> false
            else -> (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }

    /**
     * 取当前主题里某个属性的颜色。
     *
     * 用于"必须跟随调色板、但只能用运行期颜色"的地方：
     * 预设只覆盖主题属性（colorPrimary 等），并不会改写 colors.xml 里的静态色值，
     * 所以想跟随主题就必须从 theme 解析，而不能 getColor(R.color.xxx)。
     */
    fun themeColor(
        context: android.content.Context,
        attrRes: Int,
        fallback: Int = 0,
    ): Int {
        val value = android.util.TypedValue()
        return if (context.theme.resolveAttribute(attrRes, value, true)) value.data else fallback
    }
}
