package com.crow.module_home.model.resp.search

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SearchUpdateResp(
    @SerialName("comic") val comic: SearchUpdateTime? = null,
    @SerialName("book") val book: SearchUpdateTime? = null,
)

@Serializable
data class SearchUpdateTime(
    @SerialName("datetime_updated") val updated: String? = null,
)
