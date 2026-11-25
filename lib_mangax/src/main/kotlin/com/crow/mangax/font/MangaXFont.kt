package com.crow.mangax.font

import kotlinx.serialization.Serializable

/**
 * 字体清单里的一款字体。
 *
 * 清单由远程 `fonts.json` 下发（签名验证后使用），字段全部给默认值，
 * 是为了少一个键不会让整份清单反序列化直接崩。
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
 * `urls` 是按 `fonts.json.mirrors` 顺序展开的候选地址：主镜像失败时逐个回退。
 * `size` 与 `sha256` 来自独立的 `fonts.lock.json`，由发布工具生成，不在人手写的配置里。
 */
@Serializable
data class MangaXFontFile(
    /** 落盘文件名，同时是 lock 键与镜像模板里 `{file}` 的取值。 */
    val fileName: String,
    /** 展开后的 HTTPS 候选地址；用户导入项没有下载地址，留空。 */
    val urls: List<String> = emptyList(),
    /** 对应 Compose 的 FontWeight 数值：400 常规 / 500 中等 / 700 粗。 */
    val weight: Int = 400,
    /** 字节数；来自 lock。0 表示未填。 */
    val size: Long = 0L,
    /** 小写十六进制 SHA-256；来自 lock。空串表示未填。 */
    val sha256: String = "",
)
