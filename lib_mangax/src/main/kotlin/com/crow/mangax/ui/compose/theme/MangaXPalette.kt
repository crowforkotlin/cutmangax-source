package com.crow.mangax.ui.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.crow.mangax.model.MangaXPalettePresets
import kotlin.math.abs
import android.graphics.Color as AndroidColor

/**
 * 由种子色得到整套配色。
 *
 * 采用 Material 式**色调阶梯**：同一个色相派生一套明度档位（tone 0~100），
 * 浅色与深色只是取不同档位——浅色 primary 取 tone 40、容器取 tone 90，
 * 深色 primary 取 tone 80、容器取 tone 30。这样"换深色模式"变的是深浅，不是换了一套颜色。
 *
 * 这里的公式必须与 .toolchain/gen-palette.js **逐项一致**：那份脚本生成 XML 主题
 * （设置页、详情页等）用的颜色，这里生成 Compose 页面用的颜色。两边一旦不同，
 * 同一个色系在"主页标题"和"设置页标题"上就会呈现两种鲜艳度。
 *
 * 唯一的例外是自定义色（见 [useFullSeed]）：XML 主题只能在编译期按色相吸附到最近一档，
 * 而 Compose 页面可以按任意色值现算，所以自定义色在这里用完整种子色，XML 页面仍是预设色。
 */
private const val SAT = 0.70f
private const val MED_SAT = 0.28f

/**
 * 预设种子色本身的饱和度（`#2FDA68` 一类，约 0.78）。
 *
 * 自定义色按 `用户饱和度 / PRESET_SEED_SAT` 折算，这样"选一个和预设一样浓的颜色"
 * 会得到和预设完全相同的鲜艳度，选淡一点就淡一点，选浓也封顶在 [SAT]。
 */
private const val PRESET_SEED_SAT = 0.78f

/**
 * 将不透明主题色用作文字时，保留达到 4.5:1 对比度的颜色。
 */
fun Color.textOn(background: Color): Color {
    val original = toArgb()
    val adjusted = ContrastColors.textOn(original, background.toArgb())
    return if (adjusted == original) this else Color(adjusted)
}

fun mangaXColorScheme(
    seedColor: Color,
    isDark: Boolean,
    useBlackBackground: Boolean,
    useDynamicColor: Boolean,
    /**
     * 种子色是否是用户自定义的任意色。
     *
     * 为 true 时把种子的饱和度也带进配色（"全色"）；预设色系必须保持 false，
     * 否则 11 档预设的 Compose 颜色会和 gen-palette.js 生成的 XML 主题对不上。
     */
    useFullSeed: Boolean = false,
): ColorScheme {
    val base = presetColorScheme(seedColor, isDark, useFullSeed)
    // 自定义色：用户选中的颜色就是"界面里最显眼、用得最多的那个颜色"，
    // 直接把它锚定成 primary，其余角色仍由同一套色调阶梯从它的色相派生。
    // 这样调色盘里预览的是什么颜色，应用后阅读按钮/标题就是什么颜色；
    // 预设色系不受影响（预设的 primary 必须与 gen-palette.js 生成的 XML 主题一致）。
    val anchored = if (useFullSeed) base.anchoredPrimary(seedColor) else base
    return if (isDark && useBlackBackground) anchored.withBlackBackground() else anchored
}

/**
 * 把 [seed] 本身当作 primary，并按对比度补上 onPrimary。
 *
 * 只改动这两个角色：容器色、次级色仍用 [presetColorScheme] 算出来的结果，
 * 保证自定义色与预设色系在"同一套关系"下派生，只是主色不再被重新调亮/调暗。
 */
private fun ColorScheme.anchoredPrimary(seed: Color): ColorScheme {
    // 去掉可能的 alpha，避免半透明种子把按钮底色画成透的
    val primary = Color(seed.red, seed.green, seed.blue)
    val onPrimary = Color(ContrastColors.foregroundFor(primary.toArgb()))
    return copy(primary = primary, onPrimary = onPrimary, surfaceTint = primary)
}

/** 由种子色算出该色系对应的色相与饱和度 */
private fun hsvOf(seed: Color): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(seed.toArgb(), hsv)
    return hsv
}

/**
 * HSL → Color。
 *
 * 用 HSL 而不是 HSV：tone 是"明度档位"，只有 HSL 的 L 才与它一一对应；
 * 若用 HSV 的 V，同样数值在饱和色上会明显偏亮，和 gen-palette.js 的 hslToHex 也对不上。
 */
private fun hsl(
    h: Float,
    s: Float,
    l: Float,
): Color {
    val hue = ((h % 360f) + 360f) % 360f / 360f
    val sat = s.coerceIn(0f, 1f)
    val light = l.coerceIn(0f, 1f)
    if (sat == 0f) return Color(light, light, light)

    val q = if (light < 0.5f) light * (1 + sat) else light + sat - light * sat
    val p = 2 * light - q

    fun channel(t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return Color(channel(hue + 1f / 3f), channel(hue), channel(hue - 1f / 3f))
}

/** 取色调阶梯上的一档：tone 0 = 全黑，100 = 全白，与 Material 的 tone 同义 */
private fun tone(
    hue: Float,
    chroma: Float,
    tone: Int,
): Color = hsl(hue, chroma, tone / 100f)

/**
 * 与 XML 侧同源的配色。
 *
 * 品牌蓝直接用手写色板（逐槽校对过对比度），其余色系按色调阶梯计算。
 * 每个角色都有固定的 tone，浅色/深色只是换一套 tone，不换色相。
 */
private fun presetColorScheme(
    seed: Color,
    isDark: Boolean,
    useFullSeed: Boolean,
): ColorScheme {
    if (seed.toArgb() == MangaXPalettePresets.DEFAULT) {
        return if (isDark) DarkColorPalette else LightColorPalette
    }

    val hsv = hsvOf(seed)
    val hue = hsv[0]
    val sat =
        if (useFullSeed) {
            (hsv[1] / PRESET_SEED_SAT * SAT).coerceIn(0.10f, SAT)
        } else {
            SAT
        }
    // 中级色按同一比例缩放，保证"自定义淡色"下次级信息也跟着变淡；
    // 预设色系直接取常量，避免浮点误差让两边公式出现末位差
    val medSat = if (useFullSeed) sat * (MED_SAT / SAT) else MED_SAT
    val accentHue = hue + 55f

    return if (isDark) {
        darkColorScheme(
            // 深色：强调色取 tone 80，容器取 tone 30，文字取 tone 90
            primary = tone(hue, sat * 0.85f, 80),
            onPrimary = tone(hue, sat * 0.85f, 20),
            primaryContainer = tone(hue, sat, 30),
            onPrimaryContainer = tone(hue, sat * 0.9f, 90),
            inversePrimary = tone(hue, sat * 0.85f, 40),
            secondary = tone(hue, medSat, 80),
            onSecondary = tone(hue, medSat, 20),
            secondaryContainer = tone(hue, medSat, 30),
            onSecondaryContainer = tone(hue, medSat, 90),
            tertiary = tone(accentHue, sat * 0.55f, 80),
            onTertiary = tone(accentHue, sat * 0.55f, 20),
            tertiaryContainer = tone(accentHue, sat * 0.55f, 30),
            onTertiaryContainer = tone(accentHue, sat * 0.55f, 90),
            background = tone(hue, 0.16f, 10),
            onBackground = tone(hue, 0.02f, 90),
            surface = tone(hue, 0.16f, 10),
            onSurface = tone(hue, 0.02f, 90),
            surfaceVariant = tone(hue, 0.10f, 30),
            onSurfaceVariant = tone(hue, 0.08f, 80),
            surfaceTint = tone(hue, sat * 0.85f, 80),
            inverseSurface = tone(hue, 0.02f, 90),
            inverseOnSurface = tone(hue, 0.02f, 20),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = tone(hue, 0.08f, 60),
            outlineVariant = tone(hue, 0.08f, 30),
            scrim = Color.Black,
            surfaceBright = tone(hue, 0.20f, 34),
            surfaceDim = tone(hue, 0.16f, 10),
            surfaceContainerLowest = tone(hue, 0.16f, 10),
            surfaceContainerLow = tone(hue, 0.17f, 14),
            surfaceContainer = tone(hue, 0.18f, 18),
            surfaceContainerHigh = tone(hue, 0.19f, 22),
            surfaceContainerHighest = tone(hue, 0.20f, 28),
        )
    } else {
        lightColorScheme(
            // 浅色：强调色取 tone 40，容器取 tone 90，文字取 tone 10
            primary = tone(hue, sat, 40),
            onPrimary = tone(hue, sat, 100),
            primaryContainer = tone(hue, sat * 0.45f, 90),
            onPrimaryContainer = tone(hue, sat * 0.9f, 10),
            inversePrimary = tone(hue, sat * 0.85f, 72),
            secondary = tone(hue, medSat, 40),
            onSecondary = tone(hue, medSat, 100),
            secondaryContainer = tone(hue, medSat, 90),
            onSecondaryContainer = tone(hue, medSat, 10),
            tertiary = tone(accentHue, sat * 0.55f, 40),
            onTertiary = tone(accentHue, sat * 0.55f, 100),
            tertiaryContainer = tone(accentHue, sat * 0.55f, 90),
            onTertiaryContainer = tone(accentHue, sat * 0.55f, 10),
            background = tone(hue, 0.16f, 95),
            onBackground = tone(hue, 0.02f, 10),
            surface = tone(hue, 0.16f, 95),
            onSurface = tone(hue, 0.02f, 10),
            surfaceVariant = tone(hue, 0.10f, 90),
            onSurfaceVariant = tone(hue, 0.08f, 30),
            surfaceTint = tone(hue, sat, 40),
            inverseSurface = tone(hue, 0.02f, 20),
            inverseOnSurface = tone(hue, 0.02f, 95),
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            outline = tone(hue, 0.08f, 50),
            outlineVariant = tone(hue, 0.06f, 80),
            scrim = Color.Black,
            surfaceBright = tone(hue, 0.16f, 100),
            surfaceDim = tone(hue, 0.16f, 84),
            surfaceContainerLowest = tone(hue, 0.16f, 95),
            surfaceContainerLow = tone(hue, 0.18f, 92),
            surfaceContainer = tone(hue, 0.19f, 90),
            surfaceContainerHigh = tone(hue, 0.21f, 88),
            surfaceContainerHighest = tone(hue, 0.23f, 86),
        )
    }
}
