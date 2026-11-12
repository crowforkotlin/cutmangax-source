package com.crow.mangax.ui.compose.theme

import androidx.compose.ui.graphics.Color

/**
 * 品牌种子色。
 *
 * 取一个饱和的蓝作为 primary 的来源：漫画类应用的主体是封面图，界面本身越中性越好，
 * 而"近黑"当 primary 会让所有交互控件（Tab 指示器、Checkbox、Slider）失去强调作用。
 * 因此这里把品牌色收敛成一个种子色，明暗两套配色都由它派生。
 */
val MangaXSeedColor = Color(0xFF2F5BD6)

// ─────────────────────────────────────────────────────────────
// 以下常量保留原有名字与取值：仓库里已有 29 处引用，改名会牵动无关文件。
// 新代码请优先使用 MangaXThemeDefaults 的语义色，不要再直接引用这些原料色。
// ─────────────────────────────────────────────────────────────

val MangaxWhite = Color(0xFFFFFFFF)
val MangaxBlack = Color(0xFF000000)

val MangaXDark = Color(0xFF1C1B20)
val MangaXLight = Color(0xFFFFFFFF)

val MangaXBlue10 = Color(0xffd0ebff)
val MangaxGrey50 = Color(0x809E9E9E)

// ─────────────────────────────────────────────────────────────
// 浅色配色原始色板
// ─────────────────────────────────────────────────────────────

internal val LightPrimary = Color(0xFF2F5BD6)
internal val LightOnPrimary = Color(0xFFFFFFFF)
internal val LightPrimaryContainer = Color(0xFFDAE2FF)
internal val LightOnPrimaryContainer = Color(0xFF00174B)
internal val LightInversePrimary = Color(0xFFB3C5FF)

internal val LightSecondary = Color(0xFF565E71)
internal val LightOnSecondary = Color(0xFFFFFFFF)
internal val LightSecondaryContainer = Color(0xFFDAE2F9)
internal val LightOnSecondaryContainer = Color(0xFF131C2B)

internal val LightTertiary = Color(0xFF705575)
internal val LightOnTertiary = Color(0xFFFFFFFF)
internal val LightTertiaryContainer = Color(0xFFFAD8FD)
internal val LightOnTertiaryContainer = Color(0xFF28132E)

internal val LightBackground = Color(0xFFFDFBFF)
internal val LightOnBackground = Color(0xFF1B1B1F)
internal val LightSurface = Color(0xFFFDFBFF)
internal val LightOnSurface = Color(0xFF1B1B1F)
internal val LightSurfaceVariant = Color(0xFFE1E2EC)
internal val LightOnSurfaceVariant = Color(0xFF44474F)

internal val LightInverseSurface = Color(0xFF303034)
internal val LightInverseOnSurface = Color(0xFFF2F0F4)

internal val LightError = Color(0xFFBA1A1A)
internal val LightOnError = Color(0xFFFFFFFF)
internal val LightErrorContainer = Color(0xFFFFDAD6)
internal val LightOnErrorContainer = Color(0xFF410002)

internal val LightOutline = Color(0xFF75777F)
internal val LightOutlineVariant = Color(0xFFC5C6D0)

internal val LightSurfaceDim = Color(0xFFDDD9E0)
internal val LightSurfaceBright = Color(0xFFFDFBFF)
internal val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val LightSurfaceContainerLow = Color(0xFFF7F2FA)
internal val LightSurfaceContainer = Color(0xFFF1ECF4)
internal val LightSurfaceContainerHigh = Color(0xFFEBE6EE)
internal val LightSurfaceContainerHighest = Color(0xFFE5E1E9)

// ─────────────────────────────────────────────────────────────
// 深色配色原始色板
// ─────────────────────────────────────────────────────────────

internal val DarkPrimary = Color(0xFFB3C5FF)
internal val DarkOnPrimary = Color(0xFF002A78)
internal val DarkPrimaryContainer = Color(0xFF0F3FAF)
internal val DarkOnPrimaryContainer = Color(0xFFDAE2FF)
internal val DarkInversePrimary = Color(0xFF2F5BD6)

internal val DarkSecondary = Color(0xFFBEC6DC)
internal val DarkOnSecondary = Color(0xFF283141)
internal val DarkSecondaryContainer = Color(0xFF3E4759)
internal val DarkOnSecondaryContainer = Color(0xFFDAE2F9)

internal val DarkTertiary = Color(0xFFDDBCE0)
internal val DarkOnTertiary = Color(0xFF3F2844)
internal val DarkTertiaryContainer = Color(0xFF573E5C)
internal val DarkOnTertiaryContainer = Color(0xFFFAD8FD)

internal val DarkBackground = Color(0xFF131316)
internal val DarkOnBackground = Color(0xFFE5E1E6)
internal val DarkSurface = Color(0xFF131316)
internal val DarkOnSurface = Color(0xFFE5E1E6)
internal val DarkSurfaceVariant = Color(0xFF44474F)
internal val DarkOnSurfaceVariant = Color(0xFFC5C6D0)

internal val DarkInverseSurface = Color(0xFFE5E1E6)
internal val DarkInverseOnSurface = Color(0xFF303034)

internal val DarkError = Color(0xFFFFB4AB)
internal val DarkOnError = Color(0xFF690005)
internal val DarkErrorContainer = Color(0xFF93000A)
internal val DarkOnErrorContainer = Color(0xFFFFDAD6)

internal val DarkOutline = Color(0xFF8F9099)
internal val DarkOutlineVariant = Color(0xFF44474F)

internal val DarkSurfaceDim = Color(0xFF131316)
internal val DarkSurfaceBright = Color(0xFF39393C)
internal val DarkSurfaceContainerLowest = Color(0xFF0E0E11)
internal val DarkSurfaceContainerLow = Color(0xFF1B1B1E)
internal val DarkSurfaceContainer = Color(0xFF1F1F23)
internal val DarkSurfaceContainerHigh = Color(0xFF2A2A2E)
internal val DarkSurfaceContainerHighest = Color(0xFF353539)
