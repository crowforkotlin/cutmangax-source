package com.crow.module_main.backup

import com.crow.base.application.AppMessage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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
    val novelTapPage: Boolean = true,
    val novelReverseTap: Boolean = false,
    val novelTapZones: String? = null,
    val novelVolumeKeyPage: Boolean = true,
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
 * 读取时校验格式标识与版本号，拒绝把无关 JSON 或高于当前版本 Schema 的文件直接写进数据库。
 */
object BackupCodec {
    private val json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun encode(snapshot: BackupSnapshot): String = json.encodeToString(BackupSnapshot.serializer(), snapshot)

    fun decode(raw: String): Result<BackupSnapshot> =
        runCatching {
            val parsed =
                try {
                    json.decodeFromString(BackupSnapshot.serializer(), raw)
                } catch (e: kotlinx.serialization.SerializationException) {
                    // 解析异常可能附带原始备份片段，不能直接显示在界面上。
                    throw IllegalArgumentException(AppMessage.BACKUP_INVALID(), e)
                }
            require(parsed.format == BackupSnapshot.FORMAT) {
                AppMessage.BACKUP_FORMAT(parsed.format)
            }
            require(parsed.version in 1..BackupSnapshot.CURRENT_VERSION) {
                AppMessage.BACKUP_VERSION(parsed.version)
            }
            parsed
        }
}
