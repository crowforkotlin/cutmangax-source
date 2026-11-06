package com.crow.module_discover.model.resp.novel_tag

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Ordering(
    @SerialName("name")
    val name: String = "",
    @SerialName("path_word")
    val pathWord: String? = null
)