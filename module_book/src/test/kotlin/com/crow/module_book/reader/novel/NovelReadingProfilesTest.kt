package com.crow.module_book.reader.novel

import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelReadingProfilesTest {
    private fun style(
        fontId: String = "system",
        fontSize: Int = 18,
        lineHeight: Int = 180,
        paragraphSpacing: Int = 10,
        sidePadding: Int = 18,
        firstLineIndent: Boolean = true,
        justify: Boolean = true,
        readerTheme: Int = ReaderSetting.THEME_FOLLOW,
        background: Int = NovelAppearance.FOLLOW_THEME,
        backgroundCustom: Int = 0xFFF7F1E3.toInt(),
        textColor: Int = -1,
        backgroundDim: Int = 40,
    ): NovelReadingStyle =
        NovelReadingStyle(
            fontId = fontId,
            fontSize = fontSize,
            lineHeight = lineHeight,
            paragraphSpacing = paragraphSpacing,
            sidePadding = sidePadding,
            firstLineIndent = firstLineIndent,
            justify = justify,
            readerTheme = readerTheme,
            background = background,
            backgroundCustom = backgroundCustom,
            textColor = textColor,
            backgroundDim = backgroundDim,
        )

    private fun profile(
        name: String,
        readingStyle: NovelReadingStyle = style(),
    ): NovelReadingProfile = NovelReadingProfile(name, readingStyle)

    @Test
    fun constantsMatchContract() {
        assertEquals(6, NovelReadingProfiles.MAX_COUNT)
        assertEquals(20, NovelReadingProfiles.MAX_NAME_LENGTH)
    }

    @Test
    fun presetDayUsesLightThemeAndPaperBackground() {
        val source = customTypography()
        val result = source.withPreset(NovelPreset.DAY)
        assertTypographyKept(source, result)
        assertEquals(ReaderSetting.THEME_LIGHT, result.readerTheme)
        assertEquals(1, result.background)
        assertEquals(-1, result.textColor)
        assertEquals(0, result.backgroundDim)
    }

    @Test
    fun presetNightUsesDarkThemeAndDefaultDim() {
        val source = customTypography()
        val result = source.withPreset(NovelPreset.NIGHT)
        assertTypographyKept(source, result)
        assertEquals(ReaderSetting.THEME_DARK, result.readerTheme)
        assertEquals(5, result.background)
        assertEquals(-1, result.textColor)
        assertEquals(ReaderSetting.NOVEL_BG_DIM_DEFAULT, result.backgroundDim)
    }

    @Test
    fun presetEyeCareUsesLightThemeAndGreenBackground() {
        val source = customTypography()
        val result = source.withPreset(NovelPreset.EYE_CARE)
        assertTypographyKept(source, result)
        assertEquals(ReaderSetting.THEME_LIGHT, result.readerTheme)
        assertEquals(3, result.background)
        assertEquals(-1, result.textColor)
        assertEquals(0, result.backgroundDim)
    }

    @Test
    fun presetDoesNotMutateSourceStyle() {
        val source = customTypography()
        source.withPreset(NovelPreset.NIGHT)
        assertEquals(ReaderSetting.THEME_FOLLOW, source.readerTheme)
        assertEquals(NovelAppearance.FOLLOW_THEME, source.background)
        assertEquals(7, source.textColor)
        assertEquals(55, source.backgroundDim)
    }

    private fun customTypography(): NovelReadingStyle =
        style(
            fontId = "custom-font",
            fontSize = 24,
            lineHeight = 220,
            paragraphSpacing = 16,
            sidePadding = 30,
            firstLineIndent = false,
            justify = false,
            readerTheme = ReaderSetting.THEME_FOLLOW,
            background = NovelAppearance.FOLLOW_THEME,
            backgroundCustom = 0xFF123456.toInt(),
            textColor = 7,
            backgroundDim = 55,
        )

    private fun assertTypographyKept(
        source: NovelReadingStyle,
        result: NovelReadingStyle,
    ) {
        assertEquals(source.fontId, result.fontId)
        assertEquals(source.fontSize, result.fontSize)
        assertEquals(source.lineHeight, result.lineHeight)
        assertEquals(source.paragraphSpacing, result.paragraphSpacing)
        assertEquals(source.sidePadding, result.sidePadding)
        assertEquals(source.firstLineIndent, result.firstLineIndent)
        assertEquals(source.justify, result.justify)
        assertEquals(source.backgroundCustom, result.backgroundCustom)
    }

    @Test
    fun encodeAndDecodeRoundTripTrimsNames() {
        val profiles =
            listOf(
                profile("  日间  "),
                profile("夜间", style(fontId = "serif", fontSize = 22, textColor = 0xFF102030.toInt())),
            )
        val payload = NovelReadingProfiles.encodeProfiles(profiles)
        assertNotNull(payload)
        assertEquals(
            listOf(profiles[0].copy(name = "日间"), profiles[1]),
            NovelReadingProfiles.decodeProfiles(payload),
        )
    }

    @Test
    fun encodeAcceptsEmptyListAsEmptyArray() {
        assertEquals("[]", NovelReadingProfiles.encodeProfiles(emptyList()))
        assertTrue(NovelReadingProfiles.decodeProfiles("[]").isEmpty())
    }

    @Test
    fun encodeAcceptsUpToSixProfilesAndRejectsSeventh() {
        val six = (1..6).map { profile("预设$it") }
        val payload = NovelReadingProfiles.encodeProfiles(six)
        assertNotNull(payload)
        assertEquals(six, NovelReadingProfiles.decodeProfiles(payload))
        assertNull(NovelReadingProfiles.encodeProfiles(six + profile("预设7")))
    }

    @Test
    fun encodeRejectsInvalidNames() {
        val invalidNames =
            listOf(
                "",
                "   ",
                "\u3000",
                "换\n行",
                "制\t表",
                "空\u0000格",
                "删\u007F除",
                "a".repeat(NovelReadingProfiles.MAX_NAME_LENGTH + 1),
            )
        for (name in invalidNames) {
            assertNull("应拒绝名称: $name", NovelReadingProfiles.encodeProfiles(listOf(profile(name))))
        }
    }

    @Test
    fun encodeAcceptsNameAtLengthBoundaryAndTrimsOuterSpaces() {
        val maxName = "字".repeat(NovelReadingProfiles.MAX_NAME_LENGTH)
        val padded = "  $maxName  "
        val payload = NovelReadingProfiles.encodeProfiles(listOf(profile(padded)))
        assertNotNull(payload)
        val loaded = NovelReadingProfiles.decodeProfiles(payload)
        assertEquals(1, loaded.size)
        assertEquals(maxName, loaded[0].name)
    }

    @Test
    fun encodeRejectsDuplicateNamesAfterTrim() {
        assertNull(NovelReadingProfiles.encodeProfiles(listOf(profile("同名"), profile(" 同名 "))))
        // 名称唯一按 trim 后的精确文本判断，大小写不同视为不同名称
        assertNotNull(NovelReadingProfiles.encodeProfiles(listOf(profile("Name"), profile("name"))))
    }

    @Test
    fun encodeRejectsOutOfRangeStyleFields() {
        val invalidStyles =
            listOf(
                style(fontSize = ReaderSetting.NOVEL_FONT_MIN - 1),
                style(fontSize = ReaderSetting.NOVEL_FONT_MAX + 1),
                style(lineHeight = ReaderSetting.NOVEL_LINE_HEIGHT_MIN - 1),
                style(lineHeight = ReaderSetting.NOVEL_LINE_HEIGHT_MAX + 1),
                style(paragraphSpacing = ReaderSetting.NOVEL_PARA_SPACING_MIN - 1),
                style(paragraphSpacing = ReaderSetting.NOVEL_PARA_SPACING_MAX + 1),
                style(sidePadding = ReaderSetting.NOVEL_SIDE_PADDING_MIN - 1),
                style(sidePadding = ReaderSetting.NOVEL_SIDE_PADDING_MAX + 1),
                style(readerTheme = -1),
                style(readerTheme = ReaderSetting.THEME_DARK + 1),
                style(background = -1),
                style(background = NovelAppearance.CUSTOM + 1),
                style(backgroundDim = ReaderSetting.NOVEL_BG_DIM_MIN - 1),
                style(backgroundDim = ReaderSetting.NOVEL_BG_DIM_MAX + 1),
                style(fontId = ""),
                style(fontId = "   "),
                style(fontId = "字\n体"),
                style(fontId = "f".repeat(129)),
            )
        for (invalid in invalidStyles) {
            assertNull(NovelReadingProfiles.encodeProfiles(listOf(profile("预设", invalid))))
        }
    }

    @Test
    fun encodeAcceptsStyleBoundaryValues() {
        val validStyles =
            listOf(
                style(fontSize = ReaderSetting.NOVEL_FONT_MIN),
                style(fontSize = ReaderSetting.NOVEL_FONT_MAX),
                style(lineHeight = ReaderSetting.NOVEL_LINE_HEIGHT_MIN),
                style(lineHeight = ReaderSetting.NOVEL_LINE_HEIGHT_MAX),
                style(paragraphSpacing = ReaderSetting.NOVEL_PARA_SPACING_MIN),
                style(paragraphSpacing = ReaderSetting.NOVEL_PARA_SPACING_MAX),
                style(sidePadding = ReaderSetting.NOVEL_SIDE_PADDING_MIN),
                style(sidePadding = ReaderSetting.NOVEL_SIDE_PADDING_MAX),
                style(readerTheme = ReaderSetting.THEME_FOLLOW),
                style(readerTheme = ReaderSetting.THEME_DARK),
                style(background = NovelAppearance.FOLLOW_THEME),
                style(background = NovelAppearance.CUSTOM),
                style(backgroundDim = ReaderSetting.NOVEL_BG_DIM_MIN),
                style(backgroundDim = ReaderSetting.NOVEL_BG_DIM_MAX),
                style(fontId = "f".repeat(128)),
            )
        for (valid in validStyles) {
            assertNotNull(NovelReadingProfiles.encodeProfiles(listOf(profile("预设", valid))))
        }
    }

    @Test
    fun decodeRejectsNullBlankCorruptAndMissingFields() {
        assertTrue(NovelReadingProfiles.decodeProfiles(null).isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("").isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("   ").isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("not-json").isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("{}").isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("[null]").isEmpty())
        assertTrue(NovelReadingProfiles.decodeProfiles("""[{"name":"缺样式"}]""").isEmpty())
    }

    @Test
    fun decodeRejectsPayloadLargerThanLimit() {
        val oversized = " ".repeat(NovelReadingProfiles.MAX_JSON_LENGTH + 1)
        assertTrue(NovelReadingProfiles.decodeProfiles(oversized).isEmpty())
    }

    @Test
    fun decodeLimitsCountAndKeepsFirstUniqueNames() {
        val rawProfiles =
            listOf(
                profile("甲", style(fontSize = 20)),
                profile(" 甲 ", style(fontSize = 30)),
                profile("乙"),
                profile("甲"),
                profile("丙"),
                profile("丁"),
                profile("戊"),
                profile("己"),
                profile("庚"),
            )
        val loaded = NovelReadingProfiles.decodeProfiles(Json.encodeToString(rawProfiles))
        assertEquals(listOf("甲", "乙", "丙", "丁", "戊", "己"), loaded.map { it.name })
        assertEquals(20, loaded[0].style.fontSize)
    }

    @Test
    fun decodeSkipsInvalidNamesAndSanitizesOutOfRangeStyle() {
        val rawProfiles =
            listOf(
                profile("   "),
                profile("坏\n名"),
                profile("a".repeat(21)),
                profile(
                    " 越界 ",
                    style(
                        fontId = "",
                        fontSize = -5,
                        lineHeight = 9999,
                        paragraphSpacing = -100,
                        sidePadding = 1000,
                        readerTheme = 99,
                        background = -10,
                        backgroundCustom = 0xFF010203.toInt(),
                        textColor = 0xFF445566.toInt(),
                        backgroundDim = 999,
                    ),
                ),
            )
        val loaded = NovelReadingProfiles.decodeProfiles(Json.encodeToString(rawProfiles))
        assertEquals(1, loaded.size)
        val safe = loaded[0]
        assertEquals("越界", safe.name)
        assertEquals("system", safe.style.fontId)
        assertEquals(ReaderSetting.NOVEL_FONT_MIN, safe.style.fontSize)
        assertEquals(ReaderSetting.NOVEL_LINE_HEIGHT_MAX, safe.style.lineHeight)
        assertEquals(ReaderSetting.NOVEL_PARA_SPACING_MIN, safe.style.paragraphSpacing)
        assertEquals(ReaderSetting.NOVEL_SIDE_PADDING_MAX, safe.style.sidePadding)
        assertEquals(ReaderSetting.THEME_DARK, safe.style.readerTheme)
        assertEquals(NovelAppearance.FOLLOW_THEME, safe.style.background)
        assertEquals(0xFF010203.toInt(), safe.style.backgroundCustom)
        assertEquals(0xFF445566.toInt(), safe.style.textColor)
        assertEquals(ReaderSetting.NOVEL_BG_DIM_MAX, safe.style.backgroundDim)
    }

    @Test
    fun decodeClampsHighValuesToUpperBounds() {
        val raw =
            Json.encodeToString(
                listOf(
                    profile(
                        "高位",
                        style(
                            fontSize = 99,
                            lineHeight = 9999,
                            paragraphSpacing = 99,
                            sidePadding = 999,
                            readerTheme = 9,
                            background = 99,
                            backgroundDim = 999,
                        ),
                    ),
                ),
            )
        val safe = NovelReadingProfiles.decodeProfiles(raw).single().style
        assertEquals(ReaderSetting.NOVEL_FONT_MAX, safe.fontSize)
        assertEquals(ReaderSetting.NOVEL_LINE_HEIGHT_MAX, safe.lineHeight)
        assertEquals(ReaderSetting.NOVEL_PARA_SPACING_MAX, safe.paragraphSpacing)
        assertEquals(ReaderSetting.NOVEL_SIDE_PADDING_MAX, safe.sidePadding)
        assertEquals(ReaderSetting.THEME_DARK, safe.readerTheme)
        assertEquals(NovelAppearance.CUSTOM, safe.background)
        assertEquals(ReaderSetting.NOVEL_BG_DIM_MAX, safe.backgroundDim)
    }

    @Test
    fun decodeIgnoresUnknownKeys() {
        val raw =
            """
            [
              {
                "name": "兼容",
                "extra": 1,
                "style": {
                  "fontId": "system",
                  "fontSize": 18,
                  "lineHeight": 180,
                  "paragraphSpacing": 10,
                  "sidePadding": 18,
                  "firstLineIndent": true,
                  "justify": true,
                  "readerTheme": 1,
                  "background": 1,
                  "backgroundCustom": -1,
                  "textColor": -1,
                  "backgroundDim": 0,
                  "future": "ignored"
                }
              }
            ]
            """.trimIndent()
        val loaded = NovelReadingProfiles.decodeProfiles(raw)
        assertEquals(1, loaded.size)
        assertEquals("兼容", loaded[0].name)
        assertTrue(loaded[0].style.firstLineIndent)
        assertEquals(false, loaded[0].style.autoFormat)
    }

    @Test
    fun autoFormatSurvivesRoundTripAndBuiltInPresets() {
        val original = style().copy(autoFormat = true)
        val encoded = NovelReadingProfiles.encodeProfiles(listOf(profile("自动", original)))
        assertEquals(original, NovelReadingProfiles.decodeProfiles(encoded).single().style)
        for (preset in NovelPreset.entries) {
            assertTrue(original.withPreset(preset).autoFormat)
        }
    }
}
