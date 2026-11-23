package com.crow.module_book.reader.novel

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 小说阅读器的外观取值。
 *
 * 背景与文字颜色放在一处算：文字色必须由背景亮度决定，否则用户选浅色背景 + 深色主题时
 * 会得到"白底白字"。这条规则不开放给用户，少一个能配错的地方。
 */
object NovelAppearance {

    /** 预设背景。「跟随主题」用 0，其余是固定色板。 */
    const val FOLLOW_THEME = 0

    private val palette: List<Color> = listOf(
        Color(0xFFF7F1E3), // 米黄（纸色）
        Color(0xFFFFFFFF), // 纯白
        Color(0xFFCCE8CF), // 护眼绿
        Color(0xFFEAEAEA), // 浅灰
        Color(0xFF2B2B2B), // 深灰
        Color(0xFF000000), // 纯黑
    )

    /** 背景可选项数量：1 个「跟随主题」+ 色板。 */
    val count: Int get() = palette.size + 1

    /** 某个下标对应的固定颜色；[FOLLOW_THEME] 返回 null，表示交给主题。 */
    fun colorOf(index: Int): Color? = palette.getOrNull(index - 1)

    /**
     * 实际用于绘制的背景色。
     *
     * 「跟随主题」直接用 `colorScheme.surface`，所以阅读器主题切浅色/深色时它会跟着变。
     */
    @Composable
    @ReadOnlyComposable
    fun backgroundColor(index: Int): Color =
        colorOf(index) ?: MaterialTheme.colorScheme.surface

    /**
     * 正文颜色：按背景亮度选深/浅。
     *
     * 阈值 0.5 是 sRGB 相对亮度的中点；米黄(约 0.90)、护眼绿(约 0.75)、浅灰(约 0.83)
     * 都会走深色字，深灰(约 0.03)、纯黑会走浅色字。
     */
    @Composable
    @ReadOnlyComposable
    fun textColor(index: Int): Color {
        val background = colorOf(index)
            ?: return MaterialTheme.colorScheme.onSurface
        return if (background.luminance() > 0.5f) Color(0xFF1A1A1A) else Color(0xFFE6E6E6)
    }
}
