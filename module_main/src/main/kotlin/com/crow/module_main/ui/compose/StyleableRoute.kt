@file:Suppress("FunctionName")

package com.crow.module_main.ui.compose

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.module_main.ui.compose.styleable.StyleableScreen
import com.crow.module_main.ui.compose.styleable.StyleableUiState
import com.crow.module_main.ui.compose.styleable.ThemePickerDialog

/**
 * 样式（个性化）页的路由标识。
 *
 * 常量放在对象里而不是文件顶层：本包还有关于 / 版本历史两个 Route 各需要一个 `BASE`，
 * Kotlin 不允许同一包里出现多个同名顶层 `const val`。
 */
object StyleableRouteNav {
    const val BASE = "settings/styleable"
}

/**
 * 样式（个性化）页的 Compose Route。
 *
 * 对应旧的 [com.crow.module_main.ui.fragment.StyleableFragment]：页面只有一行"主题设置"，
 * 点击打开主题选择弹窗；选中后既写偏好、也立刻切一次 AppCompat 夜间模式。
 *
 * 两者的分工不能省：只存偏好不切模式要等重启才生效，只切模式不存偏好重启就丢了。
 * 夜间模式不属于 Compose 层（`AppCompatDelegate` 管的是 Activity 级配置），
 * 所以这条动作留在宿主这里。
 */
@Composable
fun StyleableRoute(onBack: () -> Unit) {
    // 弹窗当前选中的主题单独存一份：mTheme 是普通属性，不是 Compose 状态，
    // 直接读它的话选完不会触发重组，弹窗里的选中态会停在旧值上
    var currentTheme by remember { mutableStateOf(MangaXPreferencesConfig.mTheme) }
    var dialogVisible by remember { mutableStateOf(false) }

    // 行尾提示跟着主题变：选完立刻回到页面时旧文案会停在原主题上
    var state by remember { mutableStateOf(StyleableUiState(themeTip = MangaXThemeExt.getString())) }

    fun applyTheme(theme: Int) {
        when (theme) {
            MangaXThemeExt.LIGHT -> {
                MangaXPreferencesConfig.saveTheme(MangaXThemeExt.LIGHT)
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }

            MangaXThemeExt.DARK -> {
                MangaXPreferencesConfig.saveTheme(MangaXThemeExt.DARK)
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }

            else -> {
                MangaXPreferencesConfig.saveTheme(MangaXThemeExt.SYSTEM)
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }
        currentTheme = MangaXPreferencesConfig.mTheme
        state = state.copy(themeTip = MangaXThemeExt.getString())
        dialogVisible = false
    }

    StyleableScreen(
        state = state,
        onBack = onBack,
        onThemeClick = { dialogVisible = true },
    )
    ThemePickerDialog(
        visible = dialogVisible,
        current = currentTheme,
        onPick = { applyTheme(it) },
        onClose = { dialogVisible = false },
    )
}
