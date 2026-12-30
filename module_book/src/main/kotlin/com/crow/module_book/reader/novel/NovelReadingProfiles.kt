package com.crow.module_book.reader.novel

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 阅读预设保存的完整样式快照。
 *
 * 只记录字体标识与样式数值，不携带背景图等文件路径，避免预设间接引用外部资源。
 */
@Serializable
internal data class NovelReadingStyle(
    val fontId: String,
    val fontSize: Int,
    val lineHeight: Int,
    val paragraphSpacing: Int,
    val sidePadding: Int,
    val firstLineIndent: Boolean,
    val justify: Boolean,
    val readerTheme: Int,
    val background: Int,
    val backgroundCustom: Int,
    val textColor: Int,
    val backgroundDim: Int,
    val autoFormat: Boolean = false,
)

@Serializable
internal data class NovelReadingProfile(
    val name: String,
    val style: NovelReadingStyle,
)

internal enum class NovelPreset { DAY, NIGHT, EYE_CARE }

private const val AUTO_TEXT_COLOR = -1
private const val PRESET_BACKGROUND_DAY = 1
private const val PRESET_BACKGROUND_EYE_CARE = 3
private const val PRESET_BACKGROUND_NIGHT = 5
private const val MAX_FONT_ID_LENGTH = 128
private const val DEFAULT_FONT_ID = "system"

private val fontSizeRange = ReaderSetting.NOVEL_FONT_MIN..ReaderSetting.NOVEL_FONT_MAX
private val lineHeightRange = ReaderSetting.NOVEL_LINE_HEIGHT_MIN..ReaderSetting.NOVEL_LINE_HEIGHT_MAX
private val paragraphSpacingRange = ReaderSetting.NOVEL_PARA_SPACING_MIN..ReaderSetting.NOVEL_PARA_SPACING_MAX
private val sidePaddingRange = ReaderSetting.NOVEL_SIDE_PADDING_MIN..ReaderSetting.NOVEL_SIDE_PADDING_MAX
private val themeRange = ReaderSetting.THEME_FOLLOW..ReaderSetting.THEME_DARK
private val backgroundRange = NovelAppearance.FOLLOW_THEME..NovelAppearance.CUSTOM
private val backgroundDimRange = ReaderSetting.NOVEL_BG_DIM_MIN..ReaderSetting.NOVEL_BG_DIM_MAX

/**
 * 套用阅读预设。
 *
 * 只调整主题、背景色、字色和遮罩；字体、字号、排版与自定义背景色保持用户原值。
 * 字色固定为 -1，由背景亮度自动决定深浅；翻页方式与背景图不在样式内，不会被改动。
 */
internal fun NovelReadingStyle.withPreset(preset: NovelPreset): NovelReadingStyle =
    when (preset) {
        // 日间：浅色主题配米黄纸色背景，不加遮罩
        NovelPreset.DAY ->
            copy(
                readerTheme = ReaderSetting.THEME_LIGHT,
                background = PRESET_BACKGROUND_DAY,
                textColor = AUTO_TEXT_COLOR,
                backgroundDim = 0,
            )
        // 夜间：深色主题配深灰背景，沿用默认遮罩压暗背景图
        NovelPreset.NIGHT ->
            copy(
                readerTheme = ReaderSetting.THEME_DARK,
                background = PRESET_BACKGROUND_NIGHT,
                textColor = AUTO_TEXT_COLOR,
                backgroundDim = ReaderSetting.NOVEL_BG_DIM_DEFAULT,
            )
        // 护眼：浅色主题配护眼绿背景，不加遮罩
        NovelPreset.EYE_CARE ->
            copy(
                readerTheme = ReaderSetting.THEME_LIGHT,
                background = PRESET_BACKGROUND_EYE_CARE,
                textColor = AUTO_TEXT_COLOR,
                backgroundDim = 0,
            )
    }

internal object NovelReadingProfiles {
    const val MAX_COUNT = 6
    const val MAX_NAME_LENGTH = 20

    // 独立存储键，不复用设置项键，重置现有设置时不会误删阅读预设
    private const val KEY = "B-NOVEL-READING-PROFILES"

    // 读入长度上限，阻止异常大文本进入 JSON 解析
    internal const val MAX_JSON_LENGTH = 16 * 1024

    private val json =
        Json {
            ignoreUnknownKeys = true
        }

    fun load(): List<NovelReadingProfile> = decodeProfiles(baseMMKV.getString(KEY, null))

    fun save(profiles: List<NovelReadingProfile>): Boolean {
        val payload = encodeProfiles(profiles) ?: return false
        return baseMMKV.encode(KEY, payload)
    }

    /** 校验并序列化预设；名称会先 trim，任何非法项都会使整次保存失败。 */
    internal fun encodeProfiles(profiles: List<NovelReadingProfile>): String? {
        val normalized = normalizeForSave(profiles) ?: return null
        val payload = json.encodeToString(normalized)
        return payload.takeIf { it.length <= MAX_JSON_LENGTH }
    }

    /** 解码并清洗预设；损坏、超长、越界和重名数据都不会直接透出。 */
    internal fun decodeProfiles(raw: String?): List<NovelReadingProfile> {
        if (raw.isNullOrEmpty() || raw.length > MAX_JSON_LENGTH) return emptyList()
        val decoded =
            try {
                json.decodeFromString<List<NovelReadingProfile>>(raw)
            } catch (_: IllegalArgumentException) {
                return emptyList()
            }
        val result = ArrayList<NovelReadingProfile>(MAX_COUNT)
        val names = HashSet<String>()
        for (profile in decoded) {
            if (result.size >= MAX_COUNT) break
            val safe = sanitizeForLoad(profile) ?: continue
            if (!names.add(safe.name)) continue
            result += safe
        }
        return result
    }

    private fun normalizeForSave(profiles: List<NovelReadingProfile>): List<NovelReadingProfile>? {
        if (profiles.size > MAX_COUNT) return null
        val names = HashSet<String>(profiles.size)
        val result = ArrayList<NovelReadingProfile>(profiles.size)
        for (profile in profiles) {
            val name = normalizeName(profile.name) ?: return null
            if (!names.add(name)) return null
            if (!isValidStyle(profile.style)) return null
            result += NovelReadingProfile(name, profile.style)
        }
        return result
    }

    private fun sanitizeForLoad(profile: NovelReadingProfile): NovelReadingProfile? {
        val name = normalizeName(profile.name) ?: return null
        return NovelReadingProfile(name, sanitizeStyle(profile.style))
    }

    private fun normalizeName(raw: String): String? {
        // 控制字符在 trim 前检查，避免把换行、制表符等当作首尾空白吞掉
        if (raw.any { it.isISOControl() }) return null
        val name = raw.trim()
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH) return null
        return name
    }

    private fun isValidStyle(style: NovelReadingStyle): Boolean {
        if (!isValidFontId(style.fontId)) return false
        if (style.fontSize !in fontSizeRange) return false
        if (style.lineHeight !in lineHeightRange) return false
        if (style.paragraphSpacing !in paragraphSpacingRange) return false
        if (style.sidePadding !in sidePaddingRange) return false
        if (style.readerTheme !in themeRange) return false
        if (style.background !in backgroundRange) return false
        return style.backgroundDim in backgroundDimRange
    }

    private fun isValidFontId(fontId: String): Boolean {
        if (fontId.isBlank()) return false
        if (fontId.length > MAX_FONT_ID_LENGTH) return false
        return fontId.none { it.isISOControl() }
    }

    private fun sanitizeStyle(style: NovelReadingStyle): NovelReadingStyle =
        style.copy(
            fontId = style.fontId.takeIf(::isValidFontId) ?: DEFAULT_FONT_ID,
            fontSize = style.fontSize.coerceIn(fontSizeRange),
            lineHeight = style.lineHeight.coerceIn(lineHeightRange),
            paragraphSpacing = style.paragraphSpacing.coerceIn(paragraphSpacingRange),
            sidePadding = style.sidePadding.coerceIn(sidePaddingRange),
            readerTheme = style.readerTheme.coerceIn(themeRange),
            background = style.background.coerceIn(backgroundRange),
            backgroundDim = style.backgroundDim.coerceIn(backgroundDimRange),
        )
}
