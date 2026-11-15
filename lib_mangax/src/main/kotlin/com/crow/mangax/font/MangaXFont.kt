package com.crow.mangax.font

import kotlinx.serialization.Serializable

/**
 * 字体清单里的一款字体。
 *
 * 清单现在硬编码在 [MangaXFontCatalog]。字段全部给默认值，是为了以后换成远程
 * fonts.json 下发时，少一个键不会让反序列化直接崩。
 */
@Serializable
data class MangaXFont(
    /** 稳定标识：磁盘目录名、偏好里存的值、状态 map 的 key 都用它。改它等于让用户重下一次。 */
    val id: String,
    /** 设置页展示名。 */
    val name: String,
    /** 作者或来源，仅展示。 */
    val author: String = "",
    /** 一句话说明，仅展示。 */
    val desc: String = "",
    /**
     * 一款字体的全部字重文件。
     *
     * 空列表表示"跟随系统"：没有文件要下，也不占磁盘。
     */
    val files: List<MangaXFontFile> = emptyList(),
) {

    /** 跟随系统。Provider 见到它就返回 null，让调用方走系统默认字体。 */
    val isSystem: Boolean get() = files.isEmpty()

    /** 清单里声明的总字节数。有文件没填 size 时结果偏小，只用于展示与进度估算。 */
    val declaredBytes: Long get() = files.fold(0L) { sum, file -> sum + file.size }
}

/**
 * 一款字体下的单个字重文件。
 *
 * size 与 sha256 允许留空：留空表示清单还没补全，下载完成后跳过校验，只打一条 warn。
 * 这是给"字体已上传、哈希还没算"的过渡用的——校验缺了，CDN 传回来的半个文件
 * 会被当成完整字体装进应用。补齐方式见 scripts/font-manifest.ps1。
 */
@Serializable
data class MangaXFontFile(
    /** 落盘文件名，同时是下载地址的最后一段。 */
    val fileName: String,
    /**
     * 相对镜像根目录的路径（例如 font/lxgw-wenkai/LXGWWenKai-Regular.ttf），
     * 会拼在 [MangaXFontCatalog.MIRRORS] 每一项后面重试；以 http:// 或 https:// 开头时
     * 当作完整地址直连（gitee release 附件这种没有共同前缀的托管用这个）。
     */
    val path: String,
    /** 对应 Compose 的 FontWeight 数值：400 常规 / 500 中等 / 700 粗。 */
    val weight: Int = 400,
    /** 字节数；0 表示未填。 */
    val size: Long = 0L,
    /** 小写十六进制 SHA-256；空串表示未填。 */
    val sha256: String = "",
)
