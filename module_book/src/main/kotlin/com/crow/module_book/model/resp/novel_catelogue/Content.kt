package com.crow.module_book.model.resp.novel_catelogue

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Content(
    @SerialName("content")
    val content: String = "",
    @SerialName("content_type")
    val contentType: Int = 0,
    @SerialName("end_lines")
    val endLines: Int = 0,
    @SerialName("name")
    val name: String = "",
    @SerialName("start_lines")
    val startLines: Int? = 0,
)
