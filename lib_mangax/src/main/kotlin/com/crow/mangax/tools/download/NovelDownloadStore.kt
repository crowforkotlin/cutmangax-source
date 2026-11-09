package com.crow.mangax.tools.download

import android.content.Context
import java.io.File
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 轻小说整卷正文的离线缓存。
 *
 * 一个卷对应服务端的一个正文文件（`volume.txt_addr`），客户端再把整个文件按
 * 每章的 `start_lines` / `end_lines` 切片渲染，所以缓存粒度就是"卷"而不是"章"。
 *
 * 目录为 `<externalCacheDir>/novel_download/<pathword>/<volumeId>/`，内含：
 * - `volume.txt`：原始正文，保持服务端换行，切片逻辑与在线路径完全一致；
 * - `volume.json`：卷信息（卷名、章节名与行区间），离线时不依赖网络重建章节列表。
 *
 * 用 `externalCacheDir` 与漫画下载保持一致：落在应用沙箱内，无需存储权限。
 */
object NovelDownloadStore {

    private const val ROOT = "novel_download"
    private const val TEXT = "volume.txt"
    private const val META = "volume.json"

    private fun root(context: Context): File =
        File(context.externalCacheDir?.absoluteFile ?: File(context.filesDir, "cache"), ROOT)

    /** 一个卷的缓存目录。 */
    fun volumeDir(context: Context, pathword: String, volumeId: String): File =
        File(File(root(context), sanitise(pathword)), sanitise(volumeId))

    fun textFile(context: Context, pathword: String, volumeId: String): File =
        File(volumeDir(context, pathword, volumeId), TEXT)

    fun metaFile(context: Context, pathword: String, volumeId: String): File =
        File(volumeDir(context, pathword, volumeId), META)

    /** 该卷是否已有可离线阅读的正文。 */
    fun isDownloaded(context: Context, pathword: String, volumeId: String): Boolean {
        val text = textFile(context, pathword, volumeId)
        val meta = metaFile(context, pathword, volumeId)
        return text.isFile && text.length() > 0 && meta.isFile && meta.length() > 0
    }

    /** 读取已缓存的正文；未缓存时返回 null。 */
    fun readText(context: Context, pathword: String, volumeId: String): String? {
        val file = textFile(context, pathword, volumeId)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { file.readText() }.getOrNull()
    }

    /** 读取已缓存的卷信息（章节名与行区间），供下载页展示与离线重建章节列表。 */
    fun readMeta(context: Context, pathword: String, volumeId: String): String? {
        val file = metaFile(context, pathword, volumeId)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { file.readText() }.getOrNull()
    }

    /** 写入正文与元信息，任一失败都不留下半份缓存。 */
    fun save(context: Context, pathword: String, volumeId: String, text: String, meta: String): Boolean =
        runCatching {
            val dir = volumeDir(context, pathword, volumeId)
            if (!dir.isDirectory && !dir.mkdirs()) return false
            // 先写临时文件再改名，避免中途被杀留下半个文件被当成完整缓存。
            val textTmp = File(dir, "$TEXT.tmp")
            val metaTmp = File(dir, "$META.tmp")
            textTmp.writeText(text)
            metaTmp.writeText(meta)
            if (!textTmp.renameTo(File(dir, TEXT))) return false
            if (!metaTmp.renameTo(File(dir, META))) return false
            true
        }.getOrDefault(false)

    /** 删除一个卷的缓存，并清理书名目录变空的情况。 */
    fun delete(context: Context, pathword: String, volumeId: String) {
        volumeDir(context, pathword, volumeId).deleteRecursively()
        val bookDir = File(root(context), sanitise(pathword))
        bookDir.listFiles()?.takeIf { it.isEmpty() }?.let { bookDir.delete() }
    }

    /** 该书已缓存的卷数量，用于详情页显示下载状态。 */
    fun downloadedVolumes(context: Context, pathword: String): Int =
        File(root(context), sanitise(pathword)).listFiles()?.count { dir ->
            dir.isDirectory &&
                File(dir, TEXT).let { it.isFile && it.length() > 0 } &&
                File(dir, META).let { it.isFile && it.length() > 0 }
        } ?: 0

    /**
     * 列出已缓存的小说，供下载管理页展示。
     *
     * 一个卷一条：卷是缓存的最小单位，卷内章节共用同一份正文。
     * 卷名与章节数从 `volume.json` 读，读不出来时退化成 id，不让整行消失。
     */
    fun listVolumes(context: Context): List<DownloadedVolume> {
        val bookDirs = root(context).listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return bookDirs.flatMap { bookDir ->
            val pathword = bookDir.name
            bookDir.listFiles()?.filter { it.isDirectory }?.mapNotNull { volumeDir ->
                val volumeId = volumeDir.name
                if (!isDownloaded(context, pathword, volumeId)) return@mapNotNull null
                val meta = readMeta(context, pathword, volumeId)
                DownloadedVolume(
                    mPathword = pathword,
                    mVolumeId = volumeId,
                    mVolumeName = meta?.volumeName().orEmpty().ifBlank { volumeId },
                    mChapterCount = meta?.chapterCount() ?: 0,
                    mBytes = textFile(context, pathword, volumeId).length()
                )
            }.orEmpty()
        }
    }

    /** 下载页需要的最小信息集。 */
    data class DownloadedVolume(
        val mPathword: String,
        val mVolumeId: String,
        val mVolumeName: String,
        val mChapterCount: Int,
        val mBytes: Long
    )

    private val mJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun String.volumeName(): String? = runCatching {
        mJson.parseToJsonElement(this).jsonObject["name"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun String.chapterCount(): Int? = runCatching {
        mJson.parseToJsonElement(this).jsonObject["contents"]?.jsonArray?.size
    }.getOrNull()

    private fun sanitise(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "unknown" }
}
