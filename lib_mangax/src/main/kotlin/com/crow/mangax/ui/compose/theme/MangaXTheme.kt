package com.crow.mangax.ui.compose.theme

import android.os.Build
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.font.MangaXFontRepository
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt

/**
 * 浅色配色。
 *
 * 旧实现只填了 9 个槽位，剩下的 onSurface / outline / error 等都是 lightColorScheme()
 * 的默认值，与主色不是同一套调色，拼在一起会出现"白字白底"（onSurfaceVariant 与
 * surfaceContainer 同时取白）。这里补齐 Material 3 的全部颜色角色，
 * 每个 on* 都对同名的容器色有足够对比度。
 */
val LightColorPalette: ColorScheme =
    lightColorScheme(
        primary = LightPrimary,
        onPrimary = LightOnPrimary,
        primaryContainer = LightPrimaryContainer,
        onPrimaryContainer = LightOnPrimaryContainer,
        inversePrimary = LightInversePrimary,
        secondary = LightSecondary,
        onSecondary = LightOnSecondary,
        secondaryContainer = LightSecondaryContainer,
        onSecondaryContainer = LightOnSecondaryContainer,
        tertiary = LightTertiary,
        onTertiary = LightOnTertiary,
        tertiaryContainer = LightTertiaryContainer,
        onTertiaryContainer = LightOnTertiaryContainer,
        background = LightBackground,
        onBackground = LightOnBackground,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceVariant,
        surfaceTint = LightPrimary,
        inverseSurface = LightInverseSurface,
        inverseOnSurface = LightInverseOnSurface,
        error = LightError,
        onError = LightOnError,
        errorContainer = LightErrorContainer,
        onErrorContainer = LightOnErrorContainer,
        outline = LightOutline,
        outlineVariant = LightOutlineVariant,
        scrim = Color.Black,
        surfaceBright = LightSurfaceBright,
        surfaceDim = LightSurfaceDim,
        surfaceContainerLowest = LightSurfaceContainerLowest,
        surfaceContainerLow = LightSurfaceContainerLow,
        surfaceContainer = LightSurfaceContainer,
        surfaceContainerHigh = LightSurfaceContainerHigh,
        surfaceContainerHighest = LightSurfaceContainerHighest,
    )

/**
 * 深色配色。取值与 [LightColorPalette] 同源，保证两套配色是"同一块调色板的两端"，
 * 而不是两套各写各的。
 */
val DarkColorPalette: ColorScheme =
    darkColorScheme(
        primary = DarkPrimary,
        onPrimary = DarkOnPrimary,
        primaryContainer = DarkPrimaryContainer,
        onPrimaryContainer = DarkOnPrimaryContainer,
        inversePrimary = DarkInversePrimary,
        secondary = DarkSecondary,
        onSecondary = DarkOnSecondary,
        secondaryContainer = DarkSecondaryContainer,
        onSecondaryContainer = DarkOnSecondaryContainer,
        tertiary = DarkTertiary,
        onTertiary = DarkOnTertiary,
        tertiaryContainer = DarkTertiaryContainer,
        onTertiaryContainer = DarkOnTertiaryContainer,
        background = DarkBackground,
        onBackground = DarkOnBackground,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceVariant,
        surfaceTint = DarkPrimary,
        inverseSurface = DarkInverseSurface,
        inverseOnSurface = DarkInverseOnSurface,
        error = DarkError,
        onError = DarkOnError,
        errorContainer = DarkErrorContainer,
        onErrorContainer = DarkOnErrorContainer,
        outline = DarkOutline,
        outlineVariant = DarkOutlineVariant,
        scrim = Color.Black,
        surfaceBright = DarkSurfaceBright,
        surfaceDim = DarkSurfaceDim,
        surfaceContainerLowest = DarkSurfaceContainerLowest,
        surfaceContainerLow = DarkSurfaceContainerLow,
        surfaceContainer = DarkSurfaceContainer,
        surfaceContainerHigh = DarkSurfaceContainerHigh,
        surfaceContainerHighest = DarkSurfaceContainerHighest,
    )

/**
 * 纯黑（AMOLED）背景。
 *
 * 只压掉最底层的三层容器，卡片仍保留一档浅灰，否则深色下卡片边界完全消失、层次全无。
 * 这是"省电"选项，不是默认：OLED 之外的屏幕上纯黑会让大面积滚动出现拖影感。
 */
internal fun ColorScheme.withBlackBackground(): ColorScheme =
    copy(
        background = Color.Black,
        onBackground = Color(0xFFE5E1E6),
        surface = Color.Black,
        onSurface = Color(0xFFE5E1E6),
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0C),
        surfaceContainer = Color(0xFF111114),
    )

/**
 * 应用主题。
 *
 * 三个参数默认全部取自用户设置，调用方通常不用传：
 * [darkTheme] 跟随"主题"设置（含跟随系统），[seedColor] 是"主题色"，
 * [useBlackBackground] 是"纯黑背景"开关。
 * 颜色一律从 [ColorScheme] 取，不要在业务代码里写 Color.Black / Color.White ——
 * 那两个值不随主题变化，是深色模式里最常见的"看不见字"来源。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaXTheme(
    darkTheme: Boolean = MangaXThemeExt.isDarkMode(),
    useBlackBackground: Boolean = MangaXPreferencesConfig.mBlackBackground,
    useDynamicColor: Boolean = MangaXPreferencesConfig.mDynamicColor,
    seedColor: Color = Color(MangaXPreferencesConfig.mEffectiveSeed),
    /**
     * 自定义色是否按"全色"处理（种子的饱和度也参与配色）。
     *
     * 只有用户选了任意色时才是 true：预设色系必须和 gen-palette.js 生成的 XML 主题
     * 保持同一套颜色，否则同一个色系在 Compose 页和 XML 页会呈现两种鲜艳度。
     */
    useFullSeed: Boolean = MangaXPreferencesConfig.mUsingCustomSeed,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors: ColorScheme =
        if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // 动态色彩：直接用系统壁纸配色，此时调色板不参与。
            // 之前这个开关只被传进 mangaXColorScheme 却没有分支处理，等于开关无效——
            // 页面仍在用调色板算出来的颜色，于是"勾了动态色彩还有部分颜色跟着旧调色板"。
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            val onPrimary = dynamic.onPrimary.textOn(dynamic.primary)
            val readable = if (onPrimary == dynamic.onPrimary) dynamic else dynamic.copy(onPrimary = onPrimary)
            if (darkTheme && useBlackBackground) readable.withBlackBackground() else readable
        } else {
            mangaXColorScheme(
                seedColor = seedColor,
                isDark = darkTheme,
                useBlackBackground = useBlackBackground,
                useDynamicColor = useDynamicColor,
                useFullSeed = useFullSeed,
            )
        }

    // 字体全局一份、立即生效：订阅字体状态，切换后这里重组，MaterialTheme 拿到新的 Typography。
    // 不做成参数，是因为 MangaXTheme 有 6 个调用点，让每一处各传一遍字体族必然漏掉几个。
    val fontState by MangaXFontRepository.state.collectAsStateWithLifecycle()
    val fontFamily = MangaXFontProvider.rememberFontFamily(fontState.selectedId)
    val typography = remember(fontFamily) { mangaXTypography(fontFamily) }

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        content = {
            CompositionLocalProvider(
                LocalContentColor provides colors.onBackground,
                // MaterialTheme 只提供 LocalTypography，不提供 LocalTextStyle：
                // Text 的默认样式就是 LocalTextStyle.current，出厂值是 TextStyle.Default。
                // 于是只写 fontSize / fontWeight、不指定字体族的 Text 拿到的族是 null，
                // 换字体时这些字不会跟着变（主页正文与分区标题就属于这一类）。
                // 这里把选中的族补进默认样式；显式传了 fontFamily 的地方（设置页逐行预览）优先级更高，
                // 因为 TextStyle.merge 的语义是非空参数胜出，不会被这里盖掉。
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = fontFamily),
                // 水波纹沿用旧观感：半透明灰，深浅两套配色下都不刺眼
                LocalRippleConfiguration provides
                    RippleConfiguration(
                        color = MangaxGrey50,
                        rippleAlpha = RippleAlpha(0.5f, 0.5f, 0.5f, 0.5f),
                    ),
            ) {
                content()
            }
        },
    )
}

/**
 * 语义颜色入口。
 *
 * 业务代码只描述"这块区域是什么"，不描述"用什么数字的颜色"：
 * 页面底色、导航容器、顶栏、卡片各自有固定角色，换配色时改这一处即可，
 * 不用去 90 个布局里找 surfaceContainerHigh。
 */
@OptIn(ExperimentalMaterial3Api::class)
object MangaXThemeDefaults {
    /** 页面内容底色：比导航栏更"低"一层，用来衬托卡片 */
    val pageBackground: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerLowest

    /** 底部导航 / 侧边栏容器 */
    val navigationContainer: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainer

    /** 顶栏颜色：滚动前与页面同色，滚动后浮起一档 */
    @Composable
    fun topAppBarColors(containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest): TopAppBarColors =
        TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        )

    /** 纯展示用的卡片（设置项、信息块） */
    @Composable
    fun backgroundCardColors(): CardColors =
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )

    /** 有交互的卡片（漫画条目、专题入口），比纯展示高一层 */
    @Composable
    fun primaryCardColors(): CardColors =
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
}
