package com.crow.mangax.font

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.util.Locale

/**
 * `fonts.json` + `fonts.lock.json` 的模型、校验与多语言解析。
 *
 * 两份文件职责分开：
 * - `fonts.json` 只写人维护的配置：字体 id、Release 文件名/tag、镜像模板、多语言文案。
 * - `fonts.lock.json` 由发布工具生成，按 `<id>/<fileName>` 保存 size 与 SHA-256。
 *
 * 校验策略是「整份要么全收、要么全拒」：只跳过坏条目的话，用户会看到列表
 * 更新了一部分，而这种半更新状态比继续用上一份缓存难排查得多。
 *
 * 镜像模板（`https://.../{tag}/{file}`）在解析时展开成候选 URL 列表；
 * 换 Gitee / GitLab / GitHub 只改模板，lock 键与 URL 无关，不重算哈希。
 */
internal object MangaXFontManifest {
    /** 人维护的配置文件名；同时参与签名，改名等于换签名。 */
    const val FILE_NAME = "fonts.json"

    /** 发布工具生成的哈希清单文件名；同样参与签名。 */
    const val LOCK_FILE_NAME = "fonts.lock.json"

    const val SCHEMA_VERSION = 2
    const val LOCK_SCHEMA_VERSION = 2

    /** 两份文件各自的体积上限；签名 native 侧也是 256 KiB。 */
    const val MAX_BYTES = 256 * 1024
    const val MAX_LOCK_BYTES = 256 * 1024

    private const val MAX_FONTS = 64
    private const val MAX_FILES = 8
    private const val MAX_MIRRORS = 8
    private const val MAX_LOCALES = 16
    private const val MAX_NAME = 120
    private const val MAX_DESC = 500
    private const val MAX_FILE_BYTES = 64L * 1024 * 1024

    private val mJson = Json { ignoreUnknownKeys = true }

    private val ID = Regex("[a-z][a-z0-9-]{0,63}")
    private val LOCALE = Regex("[A-Za-z]{2,8}(?:-[A-Za-z0-9]{2,8}){0,3}")
    private val SHA256 = Regex("[0-9a-f]{64}")
    private val FILE_NAME_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,95}")
    private val TAG = Regex("[A-Za-z0-9._-]{1,64}")
    private val LOCK_KEY = Regex("[a-z][a-z0-9-]{0,63}/[A-Za-z0-9][A-Za-z0-9._-]{0,95}")

    @Serializable
    private data class ManifestDto(
        val schemaVersion: Int = 0,
        val mirrors: List<String> = emptyList(),
        val fonts: List<FontDto> = emptyList(),
    )

    @Serializable
    private data class FontDto(
        val id: String = "",
        val files: List<FileDto> = emptyList(),
        val i18n: Map<String, TextDto> = emptyMap(),
    )

    @Serializable
    private data class FileDto(
        val fileName: String = "",
        val tag: String = "",
    )

    @Serializable
    private data class TextDto(
        val name: String = "",
        val author: String = "",
        val desc: String = "",
    )

    @Serializable
    private data class LockDto(
        val schemaVersion: Int = 0,
        val files: Map<String, LockFileDto> = emptyMap(),
    )

    @Serializable
    private data class LockFileDto(
        val size: Long = 0L,
        val sha256: String = "",
        val weight: Int = 0,
    )

    data class LockedFile(
        val size: Long,
        val sha256: String,
        val weight: Int,
    )

    /**
     * 解析配置与哈希清单，并按当前语言取文案。
     *
     * 任一文件缺失、签名之外的结构错误、lock 缺条目都返回 null；调用方保留缓存/兜底。
     */
    fun parse(
        manifestRaw: String,
        lockRaw: String,
        languageTags: List<String> = languageTags(),
    ): List<MangaXFont>? {
        if (manifestRaw.isBlank() || manifestRaw.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        if (lockRaw.isBlank() || lockRaw.toByteArray(Charsets.UTF_8).size > MAX_LOCK_BYTES) return null

        val manifest =
            runCatching {
                mJson.decodeFromString(ManifestDto.serializer(), manifestRaw)
            }.getOrNull() ?: return null
        if (manifest.schemaVersion != SCHEMA_VERSION) return null
        if (manifest.mirrors.isEmpty() || manifest.mirrors.size > MAX_MIRRORS) return null
        if (manifest.mirrors.any { !isMirrorTemplate(it) }) return null
        if (manifest.fonts.isEmpty() || manifest.fonts.size > MAX_FONTS) return null

        val lock = parseLock(lockRaw) ?: return null
        val ids = HashSet<String>()
        val fonts = ArrayList<MangaXFont>(manifest.fonts.size)
        for (entry in manifest.fonts) {
            if (!ID.matches(entry.id) || entry.id == MangaXFontCatalog.SYSTEM_ID) return null
            if (!ids.add(entry.id)) return null
            if (entry.files.isEmpty() || entry.files.size > MAX_FILES) return null
            if (entry.i18n.isEmpty() || entry.i18n.size > MAX_LOCALES) return null
            if (entry.i18n.keys.any { !LOCALE.matches(it) }) return null

            val text = resolve(entry.i18n, languageTags) ?: return null
            if (text.name.isBlank() || text.name.length > MAX_NAME) return null
            if (text.author.length > MAX_NAME || text.desc.length > MAX_DESC) return null

            val files =
                entry.files.map { file ->
                    if (!FILE_NAME_PATTERN.matches(file.fileName) || file.fileName.contains("..")) return null
                    if (!TAG.matches(file.tag)) return null
                    val locked = lock[entry.id + "/" + file.fileName] ?: return null
                    val urls = manifest.mirrors.map { expand(it, file.tag, file.fileName) }
                    if (urls.any { !isHttpsUrl(it) }) return null
                    MangaXFontFile(
                        fileName = file.fileName,
                        urls = urls,
                        weight = locked.weight,
                        size = locked.size,
                        sha256 = locked.sha256,
                    )
                }
            fonts +=
                MangaXFont(
                    id = entry.id,
                    name = text.name,
                    author = text.author,
                    desc = text.desc,
                    files = files,
                )
        }
        return fonts
    }

    /**
     * 当前应使用的语言列表。
     *
     * 中文按设备地区/文字分清简繁，否则繁体设备会先命中 `zh-Hans`；非中文设备用自己的
     * 语言，没有对应文案时再回退简体中文。界面语言本身不受影响，这里只决定字体介绍。
     */
    fun languageTags(): List<String> {
        val locale = Locale.getDefault()
        val language = locale.language.lowercase(Locale.ROOT)
        val script = locale.script
        val tags = mutableListOf<String>()
        if (language == "zh") {
            val hant =
                script.equals("Hant", ignoreCase = true) ||
                    locale.country in setOf("TW", "HK", "MO")
            tags += if (hant) "zh-Hant" else "zh-Hans"
            tags += if (hant) "zh-Hans" else "zh-Hant"
        } else {
            if (language.isNotEmpty()) {
                if (script.isNotEmpty()) tags += language + "-" + script.replaceFirstChar { it.uppercase() }
                tags += language
            }
            tags += "zh-Hans"
            tags += "zh-Hant"
        }
        tags += "en"
        return tags.distinct()
    }

    private fun parseLock(raw: String): Map<String, LockedFile>? {
        val dto =
            runCatching {
                mJson.decodeFromString(LockDto.serializer(), raw)
            }.getOrNull() ?: return null
        if (dto.schemaVersion != LOCK_SCHEMA_VERSION) return null
        if (dto.files.isEmpty() || dto.files.size > MAX_FONTS * MAX_FILES) return null
        val result = HashMap<String, LockedFile>(dto.files.size)
        for ((key, value) in dto.files) {
            if (!LOCK_KEY.matches(key)) return null
            if (value.size <= 0L || value.size > MAX_FILE_BYTES) return null
            if (!SHA256.matches(value.sha256)) return null
            if (value.weight !in 100..900) return null
            result[key] = LockedFile(value.size, value.sha256, value.weight)
        }
        return result
    }

    private fun resolve(
        texts: Map<String, TextDto>,
        tags: List<String>,
    ): TextDto? {
        if (texts.isEmpty()) return null
        for (tag in tags) {
            texts.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.let { return it.value }
        }
        for (tag in tags) {
            val language = tag.substringBefore('-')
            texts.entries
                .firstOrNull {
                    it.key.substringBefore('-').equals(language, ignoreCase = true)
                }?.let { return it.value }
        }
        return texts.entries.first().value
    }

    /** 模板必须同时含两个占位符，且展开后的样例是合法 HTTPS 地址。 */
    private fun isMirrorTemplate(template: String): Boolean {
        if (!template.contains("{tag}") || !template.contains("{file}")) return false
        return isHttpsUrl(expand(template, "v1.0.0", "File.ttf"))
    }

    private fun expand(
        template: String,
        tag: String,
        fileName: String,
    ): String = template.replace("{tag}", tag).replace("{file}", fileName)

    /** 下载地址只接受 HTTPS；签名已经覆盖配置，这里再挡明文传输。 */
    private fun isHttpsUrl(value: String): Boolean =
        runCatching {
            val uri = URI(value)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
        }.getOrDefault(false)
}
