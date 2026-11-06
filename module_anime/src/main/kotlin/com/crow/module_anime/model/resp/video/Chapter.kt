package com.crow.module_anime.model.resp.video

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Chapter(
    @SerialName("count")
    val mCount: Int = 0,

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("lines")
    val mLines: Lines = Lines(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("uuid")
    val mUUID: String = "",

    @SerialName("v_cover")
    val mVCover: String = "",

    @SerialName("vid")
    val mVid: JsonElement? = null,

    @SerialName("video")
    val mVideo: String = "",

    @SerialName("video_list")
    val mVideoList: JsonElement? = null,
)