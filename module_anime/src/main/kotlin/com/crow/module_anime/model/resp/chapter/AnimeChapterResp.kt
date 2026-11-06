package com.crow.module_anime.model.resp.chapter

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class AnimeChapterResp(

    @SerialName("limit")
    val mLimit: Int = 0,

    @SerialName("list")
    val mList: List<AnimeChapterResult> = emptyList(),

    @SerialName("offset")
    val mOffset: Int = 0,

    @SerialName("total")
    val mTotal: Int = 0,
)