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

    fun getString(): String {
        return when (MangaXPreferencesConfig.mTheme) {
            SYSTEM -> app.getString(R.string.mangax_theme_system)
            LIGHT -> app.getString(R.string.mangax_theme_light)
            DARK -> app.getString(R.string.mangax_theme_dark)
            else -> app.getString(R.string.mangax_theme_system)
        }
    }

    fun isDarkMode(): Boolean {
        return MangaXPreferencesConfig.mTheme == 2 || (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}