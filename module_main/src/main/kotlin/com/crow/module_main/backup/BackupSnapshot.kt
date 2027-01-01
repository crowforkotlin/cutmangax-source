package com.crow.module_main.backup

import com.crow.base.application.AppMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** 备份文本超过字节上限；异常不携带原始备份内容，由调用方转换为本地化提示。 */
class BackupTooLargeException(
    message: String? = "backup exceeds maximum size",
) : IllegalArgumentException(message)

/**
 * 本机可迁移数据快照。
 *
 * 刻意只包含用户配置、阅读进度、已下载书目清单与用户主动导入的字体、小说背景图，排除站点 Token、API 密钥、
 * 远程签名配置（含字体清单与锁）和设备相册 URI；背景图按字节备份，恢复时写入新的私有文件，不迁移本机路径。
 */
@Serializable
data class BackupSnapshot(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val appPrefs: AppPrefsBackup = AppPrefsBackup(),
    val readerPrefs: ReaderPrefsBackup = ReaderPrefsBackup(),
    val chapters: List<ChapterProgressBackup> = emptyList(),
    val comicPages: List<ComicPageProgressBackup> = emptyList(),
    val novelPositions: List<NovelPositionBackup> = emptyList(),
    val downloadedBooks: List<DownloadedBookBackup> = emptyList(),
    /** 自导入字体及其文件字节（Base64）；旧版备份没有这一项，恢复时保持本机现有字体不动。 */
    val importedFonts: List<ImportedFontBackup> = emptyList(),
    val novelBackground: NovelBackgroundBackup? = null,
    /** 导出时因文件缺失或超过体积上限没能写进备份的自定义资源数量，只用于提示。 */
    val omittedFonts: Int = 0,
    val omittedBackground: Boolean = false,
) {
    /** 备份原文是否包含可恢复的应用设置；旧版部分备份缺失该段时不能写入默认值覆盖本机设置。 */
    @Transient
    var hasAppPrefs: Boolean = true

    /** 备份原文是否包含可恢复的阅读设置；旧版部分备份缺失该段时不能写入默认值覆盖本机设置。 */
    @Transient
    var hasReaderPrefs: Boolean = true

    companion object {
        const val FORMAT = "cutmangax-backup"
        const val CURRENT_VERSION = 2
    }
}

@Serializable
data class AppPrefsBackup(
    val theme: Int = 0,
    val themeSeed: Int = 0xFF2F5BD6.toInt(),
    val customSeed: Int = 0,
    val blackBackground: Boolean = false,
    val dynamicColor: Boolean = false,
    val startPage: Int = 0,
    val fontScaleSettings: Float = 1.15f,
    val fontScaleComic: Float = 1f,
    val fontScaleDetail: Float = 1f,
    val fontFamilyId: String = "system",
    val gridColumns: Int = 0,
    val posterCover: Boolean = true,
    val updatePrefix: Boolean = true,
    val hotAccurateDisplay: Boolean = false,
    val chineseConvert: Boolean = true,
    val coverOriginal: Boolean = false,
    val resolution: Int = 1500,
    val apiProxyEnable: Boolean = false,
    val apiImageProxyEnable: Boolean = false,
    val copyMangaSite: String = "",
    val copyDetailSite: String = "",
    val hotMangaSite: String = "",
    val dynamicSite: Boolean = true,
    val dynamicRoute: Boolean = true,
    val copyRoute: String = "1",
    val hotRoute: String = "1",
    val appMode: Int = 0,
    val autoCheckUpdate: Boolean = true,
    val inAppUpdate: Boolean = true,
    /** v2 新增；旧版备份没有这一项，恢复时保持本机当前值。 */
    val comicChapterReverse: Boolean? = null,
    /** 旧备份没有页面显示偏好时保留本机设置。 */
    val workListMask: Int? = null,
)

@Serializable
data class ReaderPrefsBackup(
    val light: Int = 100,
    val readerMode: Int = 0,
    val prefetchCount: Int = 2,
    val readerArea: Int = 1,
    val readerAreaAnimation: Boolean = true,
    val readerScrollMode: Int = 2,
    val readerScrollValue: Int = 500,
    val volumeTopMode: Int = 0,
    val volumeBottomMode: Int = 0,
    val readerUpdateWhen: String = "",
    val deviceDirection: Int = 0,
    val areaRatio: Int = 33,
    val firstPageAlone: Boolean = false,
    val readerTheme: Int = 0,
    val volumeKeyPage: Boolean = true,
    val keepScreenOn: Boolean = true,
    val infoPosition: Int = 0,
    val infoShowPage: Boolean = true,
    val infoShowTime: Boolean = true,
    val infoShowProgress: Boolean = true,
    val infoShowChapter: Boolean = true,
    val novelFontId: String = "system",
    val novelFontSize: Int = 18,
    val novelBackground: Int = 0,
    val novelTheme: Int = 0,
    val novelLineHeight: Int = 180,
    val novelParagraphSpacing: Int = 10,
    val novelSidePadding: Int = 18,
    val novelFirstLineIndent: Boolean = true,
    val novelJustify: Boolean = true,
    val novelBackgroundDim: Int = 40,
    val novelPageLines: Int = 0,
    val novelBackgroundCustom: Int = 0xFFF7F1E3.toInt(),
    val novelTextColor: Int = -1,
    val novelPaged: Boolean = false,
    val novelDualColumn: Boolean = true,
    val novelDualHalfPage: Boolean = false,
    val novelTimedSeconds: Int = 10,
    val novelAutoScrollMode: Int = 1,
    val novelAutoScrollCustomSpeed: Int = 28,
    val novelTapPage: Boolean = true,
    val novelReverseTap: Boolean = false,
    val novelTapZones: String? = null,
    val novelVolumeKeyPage: Boolean = true,
    val novelAutoFormat: Boolean = false,
    /** 旧备份缺少音量键方向时保持默认正向。 */
    val reverseVolumeKeyPage: Boolean = false,
    val novelReverseVolumeKeyPage: Boolean = false,
)

/** 旧记录缺失时间时保留为 0，不能把导入时间当成阅读时间。 */
@Serializable
data class ChapterProgressBackup(
    val bookUuid: String,
    val bookName: String,
    val chapterType: Int,
    val chapterName: String,
    val chapterCurrentUuid: String,
    val chapterNextUuid: String? = null,
    val chapterPrevUuid: String? = null,
    val updatedAtMillis: Long = 0L,
    val account: String = "",
    val pathWord: String? = null,
)

@Serializable
data class ComicPageProgressBackup(
    val account: String,
    val comicUuid: String,
    val chapterUuid: String,
    val chapterId: Int,
    val chapterPagePosition: Int,
    val chapterPagePositionOffset: Int,
    val updatedAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
)

@Serializable
data class NovelPositionBackup(
    val account: String,
    val pathword: String,
    val volumeId: String,
    val chapterIndex: Int,
    val index: Int,
    val offset: Int,
    val mode: Int,
    val paragraph: Int? = null,
    val character: Int? = null,
    val updatedAtMillis: Long,
)

@Serializable
data class DownloadedBookBackup(
    val isNovel: Boolean,
    val id: String,
    val name: String,
    val pathword: String = "",
    val count: Int = 0,
)

@Serializable
data class ImportedFontBackup(
    val id: String,
    val name: String = "",
    val fileName: String,
    val size: Long = 0L,
    val importedAt: Long = 0L,
    val dataBase64: String,
)

@Serializable
data class NovelBackgroundBackup(
    val fileName: String = "",
    val dataBase64: String,
)

/**
 * 备份 JSON 编解码器。
 *
 * 读取时校验格式标识、版本号与数据字段，拒绝把无关 JSON、空头部或高于当前版本 Schema 的文件写进数据库。
 */
object BackupCodec {
    /** 编解码与流式读取共用的 UTF-8 字节上限。 */
    const val MAX_BYTES: Long = 32L * 1024 * 1024

    private val json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    @JvmOverloads
    fun encode(
        snapshot: BackupSnapshot,
        maxBytes: Long = MAX_BYTES,
    ): String {
        val text = json.encodeToString(BackupSnapshot.serializer(), snapshot)
        if (utf8ExceedsLimit(text, maxBytes)) throw BackupTooLargeException()
        return text
    }

    @JvmOverloads
    fun decode(
        raw: String,
        maxBytes: Long = MAX_BYTES,
    ): Result<BackupSnapshot> =
        runCatching {
            if (utf8ExceedsLimit(raw, maxBytes)) throw BackupTooLargeException()
            val presence = BackupEnvelopeScanner(raw).validate()
            val parsed =
                try {
                    json.decodeFromString(BackupSnapshot.serializer(), raw)
                } catch (e: SerializationException) {
                    // 解析异常可能附带原始备份片段，不能直接显示在界面上。
                    throw IllegalArgumentException(AppMessage.BACKUP_INVALID(), e)
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException(AppMessage.BACKUP_INVALID(), e)
                }
            if (parsed.format != BackupSnapshot.FORMAT ||
                parsed.version !in 1..BackupSnapshot.CURRENT_VERSION
            ) {
                throw IllegalArgumentException(AppMessage.BACKUP_INVALID())
            }
            parsed.hasAppPrefs = presence.hasAppPrefs
            parsed.hasReaderPrefs = presence.hasReaderPrefs
            parsed
        }

    /**
     * 从输入流读取 UTF-8 备份文本。
     *
     * 声明的长度只用于提前拒绝，实际读取始终按字节上限截断；不信任未知或偏小的长度。
     */
    @JvmOverloads
    fun readText(
        input: InputStream,
        declaredLength: Long = -1L,
        maxBytes: Long = MAX_BYTES,
    ): String {
        if (maxBytes < 0L || declaredLength > maxBytes) throw BackupTooLargeException()
        // 用有界输入流边读边严格解码，避免整份备份在字节数组、解码缓冲和字符串之间多次复制。
        val bounded = BoundedBackupInputStream(input, maxBytes)
        val decoder =
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
        val reader = InputStreamReader(bounded, decoder)
        val buffer = CharArray(8192)
        val output = StringBuilder()
        try {
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                if (read > 0) output.append(buffer, 0, read)
            }
        } catch (e: CharacterCodingException) {
            throw IllegalArgumentException("invalid UTF-8", e)
        }
        return output.toString()
    }

    private fun utf8ExceedsLimit(
        text: String,
        maxBytes: Long,
    ): Boolean {
        if (maxBytes < 0L) return true
        // 每个 UTF-16 码元至少对应 1 个 UTF-8 字节，字符数超过上限即可直接拒绝。
        if (text.length.toLong() > maxBytes) return true
        // 单个码元最多 3 个 UTF-8 字节，必然放得下时不再逐字符扫描。
        if (text.length.toLong() * 3L <= maxBytes) return false
        var bytes = 0L
        var index = 0
        while (index < text.length) {
            val code = text[index].code
            when {
                code < 0x80 -> bytes += 1
                code < 0x800 -> bytes += 2
                isSurrogatePairAt(text, index) -> {
                    bytes += 4
                    index++
                }
                else -> bytes += 3
            }
            if (bytes > maxBytes) return true
            index++
        }
        return false
    }

    private fun isSurrogatePairAt(
        text: String,
        index: Int,
    ): Boolean = Character.isHighSurrogate(text[index]) && index + 1 < text.length && Character.isLowSurrogate(text[index + 1])
}

/** 按实际读取字节数强制上限，不信任声明长度，并限制单次底层读取量。 */
private class BoundedBackupInputStream(
    source: InputStream,
    private val maxBytes: Long,
) : FilterInputStream(source) {
    private var total = 0L

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) {
            total += 1L
            if (total > maxBytes) throw BackupTooLargeException()
        }
        return value
    }

    override fun read(
        b: ByteArray,
        off: Int,
        len: Int,
    ): Int {
        if (len == 0) return 0
        val remaining = maxBytes - total
        val cap = if (remaining >= Int.MAX_VALUE - 1L) len else minOf(len.toLong(), remaining + 1L).toInt()
        val read = super.read(b, off, cap)
        if (read > 0) {
            total += read
            if (total > maxBytes) throw BackupTooLargeException()
        } else if (read == 0) {
            // 底层流返回 0 时主动读 1 字节，避免解码器空转且仍受字节上限约束。
            val single = super.read()
            if (single < 0) return -1
            b[off] = single.toByte()
            total += 1L
            if (total > maxBytes) throw BackupTooLargeException()
            return 1
        }
        return read
    }
}

private const val MAX_JSON_DEPTH = 512

private val volumeDirectionKeys = setOf("reverseVolumeKeyPage", "novelReverseVolumeKeyPage")

private val backupDataKeys =
    setOf(
        "appPrefs",
        "readerPrefs",
        "chapters",
        "comicPages",
        "novelPositions",
        "downloadedBooks",
        "importedFonts",
        "novelBackground",
        "omittedFonts",
        "omittedBackground",
    )

/**
 * 流式扫描顶层字段，只确认格式/版本标记与至少一项已知数据，避免为校验再构建一棵 JSON 树。
 */
private class BackupEnvelopeScanner(
    private val raw: String,
) {
    private var index = 0

    fun validate(): BackupPresence {
        skipWhitespace()
        if (!consume('{')) invalid()
        skipWhitespace()
        if (consume('}')) invalid()
        var seenFormat = false
        var seenVersion = false
        var hasAppPrefs = false
        var hasReaderPrefs = false
        var hasRestorableData = false
        val seenDataKeys = HashSet<String>()
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            if (!consume(':')) invalid()
            skipWhitespace()
            when (key) {
                "format" -> {
                    if (seenFormat) invalid()
                    seenFormat = true
                    if (readString() != BackupSnapshot.FORMAT) invalid()
                }
                "version" -> {
                    if (seenVersion) invalid()
                    seenVersion = true
                    val version = readInteger()
                    if (version !in 1L..BackupSnapshot.CURRENT_VERSION.toLong()) invalid()
                }
                else -> {
                    if (key in backupDataKeys) {
                        if (!seenDataKeys.add(key)) invalid()
                        val value = skipValueSummary(0, readerPrefs = key == "readerPrefs")
                        when (key) {
                            "appPrefs" -> {
                                if (value.kind == ScannedValueKind.OBJECT && value.nonEmpty) {
                                    hasAppPrefs = true
                                    hasRestorableData = true
                                }
                            }
                            "readerPrefs" -> {
                                if (value.kind == ScannedValueKind.OBJECT && value.nonEmpty) {
                                    hasReaderPrefs = true
                                    hasRestorableData = true
                                }
                            }
                            "chapters", "comicPages", "novelPositions", "downloadedBooks", "importedFonts" -> {
                                if (value.kind == ScannedValueKind.ARRAY && value.nonEmpty) {
                                    hasRestorableData = true
                                }
                            }
                            "novelBackground" -> {
                                if (value.kind != ScannedValueKind.NULL) {
                                    hasRestorableData = true
                                }
                            }
                            else -> Unit
                        }
                    } else {
                        skipValue(0)
                    }
                }
            }
            skipWhitespace()
            when {
                consume(',') -> {
                    skipWhitespace()
                    if (peek() == '}') invalid()
                }
                consume('}') -> break
                else -> invalid()
            }
        }
        skipWhitespace()
        if (index != raw.length) invalid()
        if (!seenFormat || !seenVersion || !hasRestorableData) invalid()
        return BackupPresence(hasAppPrefs = hasAppPrefs, hasReaderPrefs = hasReaderPrefs)
    }

    private fun skipValue(depth: Int) {
        skipValueSummary(depth)
    }

    private fun skipValueSummary(
        depth: Int,
        readerPrefs: Boolean = false,
    ): ScannedValue {
        if (depth > MAX_JSON_DEPTH) invalid()
        skipWhitespace()
        if (index >= raw.length) invalid()
        return when (raw[index]) {
            '{' -> ScannedValue(ScannedValueKind.OBJECT, skipObject(depth, readerPrefs))
            '[' -> ScannedValue(ScannedValueKind.ARRAY, skipArray(depth))
            '"' -> {
                skipString()
                ScannedValue(ScannedValueKind.OTHER)
            }
            't' -> {
                consumeLiteral("true")
                ScannedValue(ScannedValueKind.OTHER)
            }
            'f' -> {
                consumeLiteral("false")
                ScannedValue(ScannedValueKind.OTHER)
            }
            'n' -> {
                consumeLiteral("null")
                ScannedValue(ScannedValueKind.NULL)
            }
            '-', in '0'..'9' -> {
                skipNumber()
                ScannedValue(ScannedValueKind.OTHER)
            }
            else -> invalid()
        }
    }

    private fun skipObject(
        depth: Int,
        readerPrefs: Boolean,
    ): Boolean {
        index++
        skipWhitespace()
        if (consume('}')) return false
        val seenVolumeDirections = if (readerPrefs) HashSet<String>() else null
        while (true) {
            skipWhitespace()
            val key =
                if (readerPrefs) {
                    readVolumeDirectionKey()
                } else {
                    skipString()
                    null
                }
            skipWhitespace()
            if (!consume(':')) invalid()
            if (key != null) {
                if (seenVolumeDirections?.add(key) != true) invalid()
                skipWhitespace()
                if (peek() != 't' && peek() != 'f') invalid()
            }
            skipValue(depth + 1)
            skipWhitespace()
            when {
                consume(',') -> {
                    skipWhitespace()
                    if (peek() == '}') invalid()
                }
                consume('}') -> return true
                else -> invalid()
            }
        }
    }

    // 仅解析可能是音量方向字段的键，转义字符最多占六个字符。
    private fun readVolumeDirectionKey(): String? {
        val start = index
        skipString()
        val end = index
        val maxLength = "novelReverseVolumeKeyPage".length * 6 + 2
        if (end - start > maxLength) return null
        for (key in volumeDirectionKeys) {
            if (end - start == key.length + 2 && raw.regionMatches(start + 1, key, 0, key.length)) return key
        }
        if ((start + 1 until end - 1).none { raw[it] == '\\' }) return null
        index = start
        return readString().takeIf { it in volumeDirectionKeys }
    }

    private fun skipArray(depth: Int): Boolean {
        index++
        skipWhitespace()
        if (consume(']')) return false
        while (true) {
            skipValue(depth + 1)
            skipWhitespace()
            when {
                consume(',') -> {
                    skipWhitespace()
                    if (peek() == ']') invalid()
                }
                consume(']') -> return true
                else -> invalid()
            }
        }
    }

    private fun skipNumber() {
        if (peek() == '-') index++
        if (index >= raw.length) invalid()
        val first = raw[index]
        if (first == '0') {
            index++
            if (index < raw.length && raw[index] in '0'..'9') invalid()
        } else if (first in '1'..'9') {
            index++
            while (index < raw.length && raw[index] in '0'..'9') index++
        } else {
            invalid()
        }
        if (index < raw.length && raw[index] == '.') {
            index++
            if (index >= raw.length || raw[index] !in '0'..'9') invalid()
            while (index < raw.length && raw[index] in '0'..'9') index++
        }
        if (index < raw.length && (raw[index] == 'e' || raw[index] == 'E')) {
            index++
            if (index < raw.length && (raw[index] == '+' || raw[index] == '-')) index++
            if (index >= raw.length || raw[index] !in '0'..'9') invalid()
            while (index < raw.length && raw[index] in '0'..'9') index++
        }
    }

    private fun readInteger(): Long {
        val start = index
        if (peek() == '-') index++
        if (index >= raw.length) invalid()
        val first = raw[index]
        if (first == '0') {
            index++
            if (index < raw.length && raw[index] in '0'..'9') invalid()
        } else if (first in '1'..'9') {
            index++
            while (index < raw.length && raw[index] in '0'..'9') index++
        } else {
            invalid()
        }
        if (index < raw.length && (raw[index] == '.' || raw[index] == 'e' || raw[index] == 'E')) invalid()
        if (index - start > 18) invalid()
        return raw.substring(start, index).toLongOrNull() ?: invalid()
    }

    private fun readString(): String {
        if (!consume('"')) invalid()
        val builder = StringBuilder()
        while (index < raw.length) {
            val char = raw[index]
            when (char) {
                '"' -> {
                    index++
                    return builder.toString()
                }
                '\\' -> {
                    index++
                    if (index >= raw.length) invalid()
                    when (val escaped = raw[index]) {
                        '"', '\\', '/' -> {
                            builder.append(escaped)
                            index++
                        }
                        'b' -> {
                            builder.append('\b')
                            index++
                        }
                        'f' -> {
                            builder.append('\u000C')
                            index++
                        }
                        'n' -> {
                            builder.append('\n')
                            index++
                        }
                        'r' -> {
                            builder.append('\r')
                            index++
                        }
                        't' -> {
                            builder.append('\t')
                            index++
                        }
                        'u' -> {
                            if (index + 4 >= raw.length) invalid()
                            var code = 0
                            for (offset in 1..4) {
                                val digit = hexValue(raw[index + offset])
                                if (digit < 0) invalid()
                                code = (code shl 4) or digit
                            }
                            builder.append(code.toChar())
                            index += 5
                        }
                        else -> invalid()
                    }
                }
                else -> {
                    if (char.code < 0x20) invalid()
                    builder.append(char)
                    index++
                }
            }
        }
        invalid()
    }

    private fun skipString() {
        if (!consume('"')) invalid()
        while (index < raw.length) {
            val char = raw[index]
            when {
                char == '"' -> {
                    index++
                    return
                }
                char == '\\' -> {
                    index++
                    if (index >= raw.length) invalid()
                    when (raw[index]) {
                        '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> index++
                        'u' -> {
                            if (index + 4 >= raw.length) invalid()
                            for (offset in 1..4) {
                                if (hexValue(raw[index + offset]) < 0) invalid()
                            }
                            index += 5
                        }
                        else -> invalid()
                    }
                }
                char.code < 0x20 -> invalid()
                else -> index++
            }
        }
        invalid()
    }

    private fun consumeLiteral(literal: String) {
        if (!raw.startsWith(literal, index)) invalid()
        index += literal.length
    }

    private fun skipWhitespace() {
        while (index < raw.length) {
            when (raw[index]) {
                ' ', '\t', '\n', '\r' -> index++
                else -> return
            }
        }
    }

    private fun consume(expected: Char): Boolean {
        if (index < raw.length && raw[index] == expected) {
            index++
            return true
        }
        return false
    }

    private fun peek(): Char = if (index < raw.length) raw[index] else '\u0000'

    private fun hexValue(char: Char): Int =
        when (char) {
            in '0'..'9' -> char - '0'
            in 'a'..'f' -> char - 'a' + 10
            in 'A'..'F' -> char - 'A' + 10
            else -> -1
        }

    private fun invalid(): Nothing = throw IllegalArgumentException(AppMessage.BACKUP_INVALID())
}

private data class BackupPresence(
    val hasAppPrefs: Boolean,
    val hasReaderPrefs: Boolean,
)

private enum class ScannedValueKind { OBJECT, ARRAY, NULL, OTHER }

private data class ScannedValue(
    val kind: ScannedValueKind,
    val nonEmpty: Boolean = false,
)
