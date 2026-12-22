package com.crow.mangax.font

import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 用户自己导入的一款字体。
 *
 * 元数据只有这几项：字体文件本体在 [MangaXFontStore] 的目录里，名字与字节数在这里留一份，
 * 是为了文件被外部因素清掉之后，设置页还能把这一行画出来、让用户把记录删掉，
 * 而不是在磁盘上留一份谁也认不出来的孤儿文件。
 */
@Serializable
data class MangaXFontImport(
    /** 目录名与偏好里的取值，含义同 [MangaXFont.id]。 */
    val id: String,
    /** 展示名，默认取导入文件名的去后缀部分。 */
    val name: String,
    /** 落盘文件名，含义同 [MangaXFontFile.fileName]。 */
    val fileName: String,
    /** 导入时的字节数，仅用于展示。 */
    val size: Long = 0L,
    /** 导入时间，仅用于排序。 */
    val importedAt: Long = 0L,
) {
    /**
     * 转成清单条目，与内置字体走同一套列表渲染与字体加载路径。
     *
     * [MangaXFontFile.urls] 留空：导入的字体没有下载地址，设置页对导入项也不给下载入口。
     */
    fun toFont(): MangaXFont =
        MangaXFont(
            id = id,
            name = name,
            author = IMPORT_AUTHOR,
            desc = fileName,
            files = listOf(MangaXFontFile(fileName = fileName, size = size)),
        )

    companion object {
        /** 列表副标题里的来源，对应内置字体那两栏的「寒蝉字库」「LXGW」。 */
        const val IMPORT_AUTHOR = "自导入"
    }
}

/**
 * 导入字体的清单。
 *
 * 存偏好（MMKV 里一段 JSON）而不是存文件：这份数据每次都是整体读写，没有按键改的需求。
 * 解码失败一律当作"没有导入过"——一条坏记录不该让整个设置页打不开。
 *
 * 缓存的 key 就是原始 JSON 串：偏好被别处改写时缓存自然失效，不需要额外的失效调用。
 */
object MangaXFontImports {
    /**
     * 导入字体的 id 前缀。
     *
     * 带前缀而不是直接拿文件名当 id：内置清单以后新增同名字体时，用户自己那份不会被顶掉；
     * 判断"是不是导入项"也只需要看这一处。
     */
    const val ID_PREFIX = "custom-"

    private val mJson = Json { ignoreUnknownKeys = true }
    private val mSerializer = ListSerializer(MangaXFontImport.serializer())

    @Volatile private var mCacheKey: String = ""

    @Volatile private var mCache: List<MangaXFontImport> = emptyList()

    fun isImported(id: String): Boolean = id.startsWith(ID_PREFIX)

    /** 已导入的字体记录，按导入时间升序。 */
    fun records(): List<MangaXFontImport> {
        val raw = MangaXPreferencesConfig.mFontImports
        if (raw == mCacheKey) return mCache
        val loaded =
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching { mJson.decodeFromString(mSerializer, raw) }.getOrDefault(emptyList())
            }
        val sorted = loaded.sortedBy { it.importedAt }
        mCache = sorted
        mCacheKey = raw
        return sorted
    }

    /** 已导入的字体，供 [MangaXFontCatalog.all] 拼在内置清单后面。 */
    fun fonts(): List<MangaXFont> = records().map { it.toFont() }

    /** 记一条新导入。同 id 覆盖，便于同一个文件重导一次。 */
    fun add(record: MangaXFontImport) {
        save(records().filterNot { it.id == record.id } + record)
    }

    /** 删掉一条导入记录。字体文件由 [MangaXFontStore.remove] 单独删。 */
    fun remove(id: String) {
        val current = records()
        val next = current.filterNot { it.id == id }
        if (next.size != current.size) save(next)
    }

    private fun save(records: List<MangaXFontImport>) {
        val raw = mJson.encodeToString(mSerializer, records)
        mCache = records
        mCacheKey = raw
        MangaXPreferencesConfig.saveFontImports(raw)
    }
}
