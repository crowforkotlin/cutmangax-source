package com.crow.module_book.reader.novel

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.ui.helper.NovelProgressStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** 书签独立存储前缀，避免影响阅读进度、历史、备份与同步使用的键。 */
internal const val NOVEL_BOOKMARK_KEY_PREFIX = "novel_bookmark_v1"
internal const val NOVEL_BOOKMARK_EXCERPT_MAX_CODE_POINTS = 48

/**
 * 扁平标量书签：统一位置与进度字段全部展开为标量，避免直接序列化未标注的 NovelLocation。
 * 字段默认值保持向后兼容；损坏或非法字段由严格解码显式失败。
 */
@Serializable
internal data class NovelBookmark(
    val volumeId: String,
    val volumeName: String,
    val chapterIndex: Int,
    val chapterName: String,
    val paragraphIndex: Int,
    val charOffset: Int,
    val excerpt: String,
    val createdAt: Long,
    val index: Int = 0,
    val offset: Int = 0,
    val mode: Int = 0,
) {
    /** 同卷同章同段同字符偏移视为同一位置，用于去重与删除匹配。 */
    val positionKey: String
        get() = "${volumeId.length}:$volumeId:$chapterIndex:$paragraphIndex:$charOffset"

    fun toLocation(): NovelLocation = NovelLocation(chapterIndex, paragraphIndex, charOffset)

    fun toProgress(): NovelProgressStore.Progress =
        NovelProgressStore.Progress(
            chapterIndex = chapterIndex,
            index = index,
            offset = offset,
            mode = mode,
            location = toLocation(),
        )
}

internal data class NovelBookmarkAddResult(
    val bookmarks: List<NovelBookmark>,
    val added: Boolean,
)

internal enum class NovelBookmarkJumpStatus {
    OK,
    VOLUME_UNAVAILABLE,
    INVALID_LOCATION,
}

/** 坏 JSON 或非法字段显式失败，调用方据此保留旧数据并提示重试。 */
internal class NovelBookmarkFormatException : Exception()

internal val novelBookmarkJson: Json =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

private val novelBookmarkListSerializer = ListSerializer(NovelBookmark.serializer())

/**
 * 账号（含空白游客）与作品路径均用长度前缀编码，账号或路径包含分隔符时也不会碰撞。
 */
internal fun novelBookmarkStorageKey(
    account: String,
    pathWord: String,
): String = "$NOVEL_BOOKMARK_KEY_PREFIX:${account.length}:$account:${pathWord.length}:$pathWord"

private fun NovelBookmark.isValidForStorage(): Boolean =
    volumeId.isNotBlank() &&
        chapterIndex >= 0 &&
        paragraphIndex >= 0 &&
        charOffset >= 0 &&
        createdAt >= 0L

/** 只做序列化，保留全部书签；空列表编码为 []，删除最后一个书签时仍会写回。 */
internal fun encodeNovelBookmarks(bookmarks: List<NovelBookmark>): String =
    novelBookmarkJson.encodeToString(novelBookmarkListSerializer, bookmarks)

/**
 * 严格解码：仅 null 视为无书签；空白串、坏 JSON、非法字段或重复位置均显式抛出格式异常，
 * 不静默过滤、截断、覆盖或改写，避免把损坏数据当成空列表覆盖旧数据。
 */
internal fun decodeNovelBookmarks(raw: String?): List<NovelBookmark> {
    if (raw == null) return emptyList()
    if (raw.isBlank()) throw NovelBookmarkFormatException()
    val parsed =
        try {
            novelBookmarkJson.decodeFromString(novelBookmarkListSerializer, raw)
        } catch (failure: IllegalArgumentException) {
            // 异常不携带原始内容，防止坏数据进入日志。
            throw NovelBookmarkFormatException()
        }
    // 单次遍历同时校验字段合法性与位置唯一，重复位置显式失败而非静默覆盖。
    val seenPositionKeys = HashSet<String>(parsed.size)
    for (bookmark in parsed) {
        if (!bookmark.isValidForStorage() || !seenPositionKeys.add(bookmark.positionKey)) {
            throw NovelBookmarkFormatException()
        }
    }
    return parsed
}

/**
 * 写入书签并返回 MMKV.encode 的真实结果；空列表也写 []。
 * baseMMKV 为顶层属性，无需 Context 扩展接收者。
 */
internal fun saveNovelBookmarks(
    account: String,
    pathWord: String,
    bookmarks: List<NovelBookmark>,
): Boolean =
    baseMMKV.encode(
        novelBookmarkStorageKey(account, pathWord),
        encodeNovelBookmarks(bookmarks),
    )

/** 面板打开时按需读取；坏数据会抛出 NovelBookmarkFormatException，由调用方提示重试。 */
internal fun loadNovelBookmarks(
    account: String,
    pathWord: String,
): List<NovelBookmark> = decodeNovelBookmarks(baseMMKV.decodeString(novelBookmarkStorageKey(account, pathWord)))

internal fun addNovelBookmark(
    existing: List<NovelBookmark>,
    bookmark: NovelBookmark,
): NovelBookmarkAddResult {
    if (!bookmark.isValidForStorage()) return NovelBookmarkAddResult(existing, false)
    val key = bookmark.positionKey
    if (existing.any { it.positionKey == key }) return NovelBookmarkAddResult(existing, false)
    val updated =
        (listOf(bookmark) + existing)
            .sortedByDescending { it.createdAt }
    return NovelBookmarkAddResult(updated, true)
}

internal fun removeNovelBookmark(
    existing: List<NovelBookmark>,
    bookmark: NovelBookmark,
): List<NovelBookmark> = existing.filterNot { it.positionKey == bookmark.positionKey }

/**
 * 只从当前位置附近截取短摘要：最多读取上限数量的码点，不拼接整章正文。
 * 段尾或空段回退本段末尾，仍为空时最多查看相邻两段，避免空摘要。
 */
internal fun novelBookmarkExcerpt(
    paragraphs: List<String>,
    location: NovelLocation,
    maxChars: Int = NOVEL_BOOKMARK_EXCERPT_MAX_CODE_POINTS,
): String {
    if (maxChars <= 0 || paragraphs.isEmpty()) return ""
    val index = location.paragraphIndex
    if (index !in paragraphs.indices) return ""
    val paragraph = paragraphs[index]
    val offset = location.charOffset.coerceIn(0, paragraph.length)
    val forward = excerptWindow(paragraph, offset, paragraph.length, maxChars)
    if (forward.isNotEmpty()) return forward
    val tail = excerptWindow(paragraph, 0, paragraph.length, maxChars, fromTail = true)
    if (tail.isNotEmpty()) return tail
    val neighbors = intArrayOf(index + 1, index - 1, index + 2, index - 2)
    for (neighbor in neighbors) {
        val text = paragraphs.getOrNull(neighbor) ?: continue
        val candidate = excerptWindow(text, 0, text.length, maxChars)
        if (candidate.isNotEmpty()) return candidate
    }
    return ""
}

private fun excerptWindow(
    source: String,
    start: Int,
    end: Int,
    maxChars: Int,
    fromTail: Boolean = false,
): String {
    if (source.isEmpty() || maxChars <= 0) return ""
    val safeStart = start.coerceIn(0, source.length)
    val safeEnd = end.coerceIn(safeStart, source.length)
    if (safeStart >= safeEnd) return ""
    val raw =
        if (fromTail) {
            var startIndex = safeEnd
            var count = 0
            while (startIndex > safeStart && count < maxChars) {
                startIndex--
                if (startIndex > safeStart &&
                    Character.isLowSurrogate(source[startIndex]) &&
                    Character.isHighSurrogate(source[startIndex - 1])
                ) {
                    startIndex--
                }
                count++
            }
            source.substring(startIndex, safeEnd)
        } else {
            var startIndex = safeStart
            if (startIndex > 0 &&
                startIndex < source.length &&
                Character.isLowSurrogate(source[startIndex]) &&
                Character.isHighSurrogate(source[startIndex - 1])
            ) {
                startIndex--
            }
            var endIndex = startIndex
            var count = 0
            while (endIndex < safeEnd && count < maxChars) {
                val codePoint = source.codePointAt(endIndex)
                val step = Character.charCount(codePoint)
                if (endIndex + step > safeEnd) break
                endIndex += step
                count++
            }
            source.substring(startIndex, endIndex)
        }
    return cleanExcerptWindow(raw)
}

private fun cleanExcerptWindow(window: String): String {
    if (window.isEmpty()) return ""
    val builder = StringBuilder()
    var index = 0
    var pendingSpace = false
    while (index < window.length) {
        val codePoint = window.codePointAt(index)
        index += Character.charCount(codePoint)
        if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
            if (builder.isNotEmpty()) pendingSpace = true
        } else {
            if (pendingSpace) {
                builder.append(' ')
                pendingSpace = false
            }
            builder.appendCodePoint(codePoint)
        }
    }
    val cleaned = trimExcerptStart(trimExcerptEnd(builder.toString()))
    return cleaned.trim()
}

private fun isExcerptJoiner(codePoint: Int): Boolean =
    codePoint == 0x200D ||
        codePoint == 0x200B ||
        codePoint == 0xFE0E ||
        codePoint == 0xFE0F ||
        codePoint in 0x1F3FB..0x1F3FF ||
        Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(codePoint) == Character.COMBINING_SPACING_MARK.toInt()

private fun trimExcerptStart(text: String): String {
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        if (!isExcerptJoiner(codePoint)) break
        index += Character.charCount(codePoint)
    }
    return if (index == 0) text else text.substring(index)
}

private fun trimExcerptEnd(text: String): String {
    var end = text.length
    while (end > 0) {
        val codePoint = text.codePointBefore(end)
        if (!isExcerptJoiner(codePoint)) break
        end -= Character.charCount(codePoint)
    }
    return if (end == text.length) text else text.substring(0, end)
}

/**
 * 用真实落位进度与统一位置生成书签；进度位置与传入位置不一致或正文越界时返回 null。
 */
internal fun createNovelBookmark(
    volumeId: String,
    volumeName: String,
    chapterName: String,
    progress: NovelProgressStore.Progress,
    location: NovelLocation,
    paragraphs: List<String>,
    createdAt: Long = System.currentTimeMillis(),
): NovelBookmark? {
    if (volumeId.isBlank()) return null
    if (location.chapterIndex != progress.chapterIndex) return null
    if (progress.location != null && progress.location != location) return null
    if (location.validIn(paragraphs) == null) return null
    return NovelBookmark(
        volumeId = volumeId,
        volumeName = volumeName.ifBlank { volumeId },
        chapterIndex = location.chapterIndex,
        paragraphIndex = location.paragraphIndex,
        charOffset = location.charOffset,
        chapterName = chapterName.ifBlank { (location.chapterIndex + 1).toString() },
        excerpt = novelBookmarkExcerpt(paragraphs, location),
        createdAt = createdAt,
        index = progress.index,
        offset = progress.offset,
        mode = progress.mode,
    )
}

/**
 * 跳转前校验账号之外的可判定条件：目标卷是否仍可用，当前卷内位置是否落在正文范围内。
 * 跨卷时只能检查标量合法性，具体正文边界在目标卷真正加载后再校验。
 */
internal fun checkNovelBookmarkJump(
    bookmark: NovelBookmark,
    currentVolumeId: String,
    volumeIds: List<String>,
    currentChapters: List<List<String>>? = null,
): NovelBookmarkJumpStatus {
    val volumeId = bookmark.volumeId
    if (volumeId.isBlank()) return NovelBookmarkJumpStatus.VOLUME_UNAVAILABLE
    val sameVolume = volumeId == currentVolumeId
    if (!sameVolume && volumeId !in volumeIds) return NovelBookmarkJumpStatus.VOLUME_UNAVAILABLE
    if (bookmark.chapterIndex < 0 || bookmark.paragraphIndex < 0 || bookmark.charOffset < 0) {
        return NovelBookmarkJumpStatus.INVALID_LOCATION
    }
    if (sameVolume) {
        val paragraphs =
            currentChapters?.getOrNull(bookmark.chapterIndex)
                ?: return NovelBookmarkJumpStatus.INVALID_LOCATION
        if (bookmark.toLocation().validIn(paragraphs) == null) {
            return NovelBookmarkJumpStatus.INVALID_LOCATION
        }
    }
    return NovelBookmarkJumpStatus.OK
}

internal fun formatNovelBookmarkTime(
    timestamp: Long,
    locale: Locale = Locale.getDefault(),
): String {
    if (timestamp <= 0L) return ""
    val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    return formatter.format(Date(timestamp))
}
