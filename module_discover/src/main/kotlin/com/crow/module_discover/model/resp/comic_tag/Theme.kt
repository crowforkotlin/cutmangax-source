package com.crow.module_discover.model.resp.comic_tag

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Theme(

    @SerialName("color_h5")
    val mColorH5: JsonElement? = null,

    @SerialName("count")
    val mCount: Int = 0,

    @SerialName("initials")
    val mInitials: Int = 0,

    @SerialName("logo")
    val mLogo: JsonElement? = null,

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String? = null
)