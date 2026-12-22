package com.crow.module_book.reader.novel

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily

/**
 * 小说阅读器的排版参数。
 *
 * 打成一个对象传进 [NovelReaderScreen]，而不是十几个散参数：这些值总是一起变化
 * （用户在同一个设置页里调），分组之后调用点也好读。
 */
data class NovelTypography(
    val fontFamily: FontFamily?,
    /** 字号（sp）。 */
    val fontSize: Int,
    /** 行高百分比，180 = 行高是字号的 1.8 倍。 */
    val lineHeightPercent: Int,
    /** 段间距（dp）。 */
    val paragraphSpacing: Int,
    /** 两侧留白（dp）。 */
    val sidePadding: Int,
    val firstLineIndent: Boolean,
    val justify: Boolean,
) {
    /** 行高（sp）：Compose 的 lineHeight 是绝对值，所以这里换算一次。 */
    val lineHeightSp: Float get() = fontSize * lineHeightPercent / 100f
}

/**
 * 待恢复的章内位置。
 *
 * 只在换章时消费一次；放在这里而不是直接用 `NovelProgressStore.Progress`，
 * 是为了让 reader.novel 这层不依赖 ui.helper。
 */
data class NovelRestore(
    val paragraphIndex: Int,
    val offset: Int,
)

/**
 * 小说阅读器的配色与背景图。
 */
data class NovelPalette(
    val background: Color,
    val text: Color,
    /** 背景图 URI，空串表示不用图。 */
    val imageUri: String,
    /** 背景图遮罩不透明度（0..80 百分比）。 */
    val imageDim: Int,
)

/**
 * 小说阅读器的外观取值。
 *
 * 背景与文字颜色放在一处算：文字色必须由背景亮度决定，否则用户选浅色背景 + 深色主题时
 * 会得到"白底白字"。这条规则不开放给用户，少一个能配错的地方。
 */
object NovelAppearance {
    /** 预设背景。「跟随主题」用 0，其余是固定色板，最后一个是自定义。 */
    const val FOLLOW_THEME = 0

    /** 自定义背景的下标：色板之后的那一格。 */
    const val CUSTOM = 7

    private val palette: List<Color> =
        listOf(
            Color(0xFFF7F1E3), // 米黄（纸色）
            Color(0xFFFFFFFF), // 纯白
            Color(0xFFCCE8CF), // 护眼绿
            Color(0xFFEAEAEA), // 浅灰
            Color(0xFF2B2B2B), // 深灰
            Color(0xFF000000), // 纯黑
        )

    /** 背景可选项数量：1 个「跟随主题」+ 色板 + 1 个自定义。 */
    val count: Int get() = palette.size + 2

    /** 某个下标对应的固定颜色；[FOLLOW_THEME] 与 [CUSTOM] 返回 null，由调用方另行决定。 */
    fun colorOf(index: Int): Color? = if (index == CUSTOM) null else palette.getOrNull(index - 1)

    /** 取色器里的 ARGB 转 Compose 颜色。 */
    fun colorOfArgb(argb: Int): Color = Color(argb)

    /** ARGB 转 #RRGGBB 文本，给取色器显示用。 */
    fun hexOf(argb: Int): String = String.format("#%06X", 0xFFFFFF and argb)

    /**
     * 实际用于绘制的背景色。
     *
     * 「跟随主题」直接用 `colorScheme.surface`，所以阅读器主题切浅色/深色时它会跟着变。
     */
    @Composable
    @ReadOnlyComposable
    fun backgroundColor(
        index: Int,
        customArgb: Int = 0xFFF7F1E3.toInt(),
    ): Color =
        when (index) {
            CUSTOM -> Color(customArgb)
            FOLLOW_THEME -> MaterialTheme.colorScheme.surface
            else -> colorOf(index) ?: MaterialTheme.colorScheme.surface
        }

    /**
     * 正文颜色。
     *
     * 用户显式指定了 [overrideArgb] 就用它；否则按背景亮度自动取深/浅。
     * 阈值 0.5 是 sRGB 相对亮度的中点；米黄(约 0.90)、护眼绿(约 0.75)、浅灰(约 0.83)
     * 都会走深色字，深灰(约 0.03)、纯黑会走浅色字。
     */
    @Composable
    @ReadOnlyComposable
    fun textColor(
        index: Int,
        customArgb: Int = 0xFFF7F1E3.toInt(),
        overrideArgb: Int = -1,
    ): Color {
        if (overrideArgb != -1) return Color(overrideArgb)
        val background = backgroundColor(index, customArgb)
        return if (background.luminance() > 0.5f) Color(0xFF1A1A1A) else Color(0xFFE6E6E6)
    }
}
