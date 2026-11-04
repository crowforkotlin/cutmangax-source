package com.crow.mangax.ui.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// Light color palette
val LightColorPalette = lightColorScheme(
    primary = MangaXDark,
    primaryContainer = MangaXLight,
    onPrimary = MangaXLight,
    surfaceContainerHigh = MangaXLight,
    surfaceContainer = MangaXLight,
    onSurfaceVariant = MangaxWhite,
    surfaceContainerLow = MangaxWhite,
    onBackground = MangaXLight,
    surfaceContainerHighest = MangaXBlue10
)

// Dark color palette
val DarkColorPalette = darkColorScheme(
    primary = MangaXLight,
    primaryContainer = MangaXDark,
    onPrimary = MangaXDark,
    surfaceContainerHigh = MangaXDark,
    surfaceContainer = MangaXDark,
    onSurfaceVariant = MangaxBlack,
    surfaceContainerLow = MangaXDark,
    onBackground = MangaXDark,
    surfaceContainerHighest = MangaXDark
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaXTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tp = MaterialTheme.typography
    val colors: ColorScheme
    val typography: Typography
    if (darkTheme) {
        typography = tp.copy(
            headlineLarge = tp.headlineLarge.copy(color = MangaxWhite),
            titleSmall = tp.titleSmall.copy(color = MangaxWhite)
        )
        colors = DarkColorPalette
    } else {
        typography = tp.copy(
            headlineLarge = MaterialTheme.typography.headlineLarge.copy(color = MangaxBlack),
            titleSmall = tp.titleSmall.copy(color = MangaxBlack)
        )
        colors = LightColorPalette
    }

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        content = {
            CompositionLocalProvider(
                LocalContentColor provides if (darkTheme) Color.White else Color.Black,
                LocalRippleConfiguration provides RippleConfiguration(color = MangaxGrey50, rippleAlpha = RippleAlpha(0.5f, 0.5f, 0.5f,0.5f))
            ) {
                content()
            }
        }
    )
}
