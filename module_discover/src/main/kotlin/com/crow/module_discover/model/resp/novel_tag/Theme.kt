package com.crow.module_discover.model.resp.novel_tag

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class Theme(
    @SerialName("color_h5")
    val colorH5: JsonElement? = null,
    @SerialName("count")
    val count: Int = 0,
    @SerialName("initials")
    val initials: Int = 0,
    @SerialName("logo")
    val logo: JsonElement? = null,
    @SerialName("name")
    val name: String = "",
    @SerialName("path_word")
    val pathWord: String? = null,
)
