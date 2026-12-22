package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `header-copy.json` / `header-hot.json` 的结构。
 *
 * 这两个文件用于在不下发新版本的前提下调整请求头：
 * 服务端按 UA/版本/region 组合判定，规则随时会变，改仓库比发版快。
 *
 * @property remove 要移除的头名，小写。
 * @property append 要覆盖或新增的头；键名保持下发时的大小写，因为服务端可能区分。
 * @property region 单独抽出来的 region 值；命中时写进路线偏好，不直接进头表。
 */
@Serializable
data class HeaderPatch(
    @SerialName("remove") val remove: List<String> = emptyList(),
    @SerialName("append") val append: Map<String, String> = emptyMap(),
    @SerialName("region") val region: String? = null,
)
