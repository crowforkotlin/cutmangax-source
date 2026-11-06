package com.crow.module_anime.model.resp.chapter

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class AnimeChapterResult(

    @SerialName("lines")
    val mLines: List<Line> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("uuid")
    val mUUID: String = "",

    @SerialName("v_cover")
    val mVCover: String = "",
)