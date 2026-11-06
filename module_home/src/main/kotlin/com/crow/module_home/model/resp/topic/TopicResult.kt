package com.crow.module_home.model.resp.topic

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class TopicResult(
    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("c_type")
    val mCType: Int = 0,

    @SerialName("cover")
    val mCover: String = "",

    @SerialName("females")
    val mFemales: List<JsonElement> = emptyList(),

    @SerialName("img_type")
    val mImgType: Int = 0,

    @SerialName("males")
    val males: List<JsonElement> = emptyList(),

    @SerialName("name")
    val mName: String = "",

    @SerialName("parodies")
    val mParodies: List<JsonElement> = emptyList(),

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("theme")
    val mTheme: List<Theme> = emptyList(),

    @SerialName("type")
    val mType: Int? = 0
)