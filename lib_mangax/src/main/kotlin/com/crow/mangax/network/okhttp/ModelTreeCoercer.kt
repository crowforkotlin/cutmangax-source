package com.crow.mangax.network.okhttp

import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.toJsonElement
import com.crow.base.tools.extensions.withoutNulls
import kotlinx.serialization.json.JsonElement

/**
 * 按具体模型类型补全一棵 JSON 树。
 *
 * 供"响应已被解析成树、随后再按具体类型解析"的路径使用（章节页下载、离线回放）。
 * 这类路径绕开了 Retrofit 转换器，缺字段不会触发重试，所以需要显式补全。
 *
 * 这里的补全只做"删 null"，不做"补缺失键"：调用方都紧跟着 `toTypeEntity`，
 * 而模型属性的默认值已经能覆盖缺失键；补一个空值反而会把"缺字段"变成"空列表"，
 * 让真正的结构性问题更难发现。
 */
object ModelTreeCoercer {
    /** 删掉树里的 null 成员后返回。 */
    fun complete(tree: Any?): JsonElement = tree.toJsonElement().withoutNulls()

    /** 删 null 后编码为文本，失败返回 null。 */
    fun encodeWithoutNulls(tree: Any?): String? =
        runCatching {
            baseJson.encodeToString(JsonElement.serializer(), tree.toJsonElement().withoutNulls())
        }.getOrNull()
}
