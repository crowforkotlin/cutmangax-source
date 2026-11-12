package com.crow.mangax.ui.compose.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 全站排版阶梯。
 *
 * 三条约定，改动时请一并遵守：
 *
 * 1. **这里只定义字体、字号、行高、字重，不定义颜色。**
 *    颜色属于 ColorScheme：TextStyle.color 会覆盖 LocalContentColor，
 *    一旦写死，同一个样式放到深色卡片上就会看不见。旧实现曾在
 *    headlineLarge / titleSmall 上写死颜色，已移除。
 *
 * 2. **行高按 1.45 倍给。** 中文是方块字，字形占满字面，行距比英文需要更宽；
 *    M3 默认行高是按拉丁字母给的，直接用会显得"挤成一团"。
 *
 * 3. **字号只在这里出现。** 业务代码不要写 `fontSize = 14.sp`，
 *    改用 MaterialTheme.typography.bodyMedium，方便整体调整。
 *
 * 阶梯（与 XML 侧 base_sp* 对齐）：
 * labelSmall 11 / labelMedium 12 / labelLarge 14
 * bodySmall 12 / bodyMedium 14 / bodyLarge 16
 * titleSmall 14 / titleMedium 16 / titleLarge 20
 * headlineSmall 22 / headlineMedium 26 / headlineLarge 30
 */
private const val CN_LINE_HEIGHT = 1.45f

private fun cnStyle(
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    lineHeight: Int? = null,
) = TextStyle(
    fontSize = size.sp,
    lineHeight = (lineHeight ?: (size * CN_LINE_HEIGHT).toInt()).sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
)

val MangaXTypography: Typography = Typography(
    // 展示级：封面标题、空态大标题
    displayLarge = cnStyle(57, FontWeight.Normal, 64),
    displayMedium = cnStyle(45, FontWeight.Normal, 52),
    displaySmall = cnStyle(36, FontWeight.Normal, 44),

    // 页面级标题
    headlineLarge = cnStyle(30, FontWeight.Medium, 44),
    headlineMedium = cnStyle(26, FontWeight.Medium, 38),
    headlineSmall = cnStyle(22, FontWeight.Medium, 32),

    // 区块标题
    titleLarge = cnStyle(20, FontWeight.Medium, 29),
    titleMedium = cnStyle(16, FontWeight.Medium, 23),
    titleSmall = cnStyle(14, FontWeight.Medium, 20),

    // 正文
    bodyLarge = cnStyle(16, FontWeight.Normal, 23),
    bodyMedium = cnStyle(14, FontWeight.Normal, 20),
    bodySmall = cnStyle(12, FontWeight.Normal, 17),

    // 标签、按钮、角标
    labelLarge = cnStyle(14, FontWeight.Medium, 20),
    labelMedium = cnStyle(12, FontWeight.Medium, 17),
    labelSmall = cnStyle(11, FontWeight.Normal, 16),
)
