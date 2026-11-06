package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


/**
 * `group.json` 的结构。
 *
 * 交流群链接会变（群满、换群），写在配置里就不必发版。
 * @property url 群链接；旧实现固定回退到硬编码的 QQ 群地址，现在只在缺配置时使用。
 */
@Serializable
data class GroupLink(
    @SerialName("url") val url: String = "",
    @SerialName("name") val name: String? = null
)
