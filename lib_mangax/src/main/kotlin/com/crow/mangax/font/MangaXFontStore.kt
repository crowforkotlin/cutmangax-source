package com.crow.mangax.font

import android.content.Context
import java.io.File

/**
 * 已下载与已导入字体的磁盘布局与增删查。
 *
 * 放在应用私有目录 filesDir/fonts/<id>/ 而不是缓存目录：字体是用户主动下载的资产，
 * 被系统在低存储时清掉、下次启动字体凭空失效，比占几十 MB 更糟。卸载应用会连目录
 * 一并清掉，不留下垃圾。
 */
object MangaXFontStore {
    private const val ROOT = "fonts"

    /** 字体所在目录，不保证存在。 */
    fun dirOf(
        context: Context,
        fontId: String,
    ): File = File(File(context.filesDir, ROOT), fontId)

    /** 单个字重文件的落盘位置。 */
    fun fileOf(
        context: Context,
        fontId: String,
        fileName: String,
    ): File = File(dirOf(context, fontId), fileName)

    /**
     * 字体文件是否齐了。
     *
     * 只比文件长度，不算 SHA-256：设置页每次进都要刷一遍列表，对十几个 MB 的文件
     * 反复做哈希会让页面卡住。完整性校验只留在下载结束那一次做。
     *
     * 清单声明了 size 时必须长度一致：远程清单把某一款字体换成新文件后，旧文件不会
     * 因为"存在且非空"继续冒充已就绪，用户会看到下载入口并拿到新版本。
     */
    fun isReady(
        context: Context,
        font: MangaXFont,
    ): Boolean {
        if (font.isSystem) return true
        return font.files.all { entry ->
            val file = fileOf(context, font.id, entry.fileName)
            file.length() > 0L && (entry.size <= 0L || file.length() == entry.size)
        }
    }

    /** 当前已就绪的字体 id 集合，供状态层使用；跟随系统恒在其中。 */
    fun readyIds(
        context: Context,
        catalog: List<MangaXFont>,
    ): Set<String> = catalog.filter { isReady(context, it) }.map { it.id }.toSet()

    /** 该字体实际占用的字节数。按磁盘上的文件长度算，不信任清单里的 size。 */
    fun usedBytes(
        context: Context,
        fontId: String,
    ): Long {
        val dir = dirOf(context, fontId)
        if (!dir.isDirectory) return 0L
        return dir.listFiles()?.fold(0L) { sum, file -> sum + file.length() } ?: 0L
    }

    /** 删除一款字体的全部文件。返回是否真的删掉了东西。 */
    fun remove(
        context: Context,
        fontId: String,
    ): Boolean {
        val dir = dirOf(context, fontId)
        if (!dir.exists()) return false
        return dir.deleteRecursively()
    }
}
