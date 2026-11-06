package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class SeriesResult(
    @SerialName("color")
    val color: String? = null,

    @SerialName("name")
    val name: String = "",

    @SerialName("path_word")
    val pathWord: String? = null
)
