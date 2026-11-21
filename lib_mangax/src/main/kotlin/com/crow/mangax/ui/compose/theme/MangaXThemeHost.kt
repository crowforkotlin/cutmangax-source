package com.crow.mangax.ui.compose.theme

import android.app.Activity
import android.content.Context
import com.crow.mangax.R
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt

/**
 * XML 主题的宿主注册点。
 *
 * 24 套预设样式（`App.Theme.Preset.*`）与解析器 `MangaXThemeOverlay` 都在 `:app`，
 * 而需要跟随主题的 XML 控件（阅读器信息栏、底部设置面板、错误页）在 `:module_book`。
 * 让 `module_book` 依赖 `:app` 会把整个应用反向拖进库里，所以改成注册式：
 * `:app` 启动时把解析器注入进来，`module_book` 只调用 [applyTo]。
 *
 * 未注册时 [applyTo] 只设基础主题，行为与注册前完全一致——这也是回退开关。
 */
object MangaXThemeHost {

    private var mResolver: ((Context) -> Int)? = null

    /** 由 `:app` 在 Application 启动时注入；传 null 表示撤销注册。 */
    fun install(resolver: ((Context) -> Int)?) {
        mResolver = resolver
    }

    /**
     * 在 `super.onCreate` 之前调用。
     *
     * 主题必须在 `setContentView` 之前定下来：之后再 `setTheme` 不会重绘已经 inflate
     * 的控件，`colorPrimary` 之类的属性只对之后创建的 View 生效。
     */
    fun applyTo(activity: Activity) {
        activity.setTheme(R.style.MangaX_Theme_Material3)
        mResolver?.invoke(activity)?.let(activity::setTheme)
        if (MangaXPreferencesConfig.mBlackBackground && MangaXThemeExt.isDarkMode()) {
            activity.theme.applyStyle(R.style.MangaX_Theme_Overlay_Black, true)
        }
    }
}
