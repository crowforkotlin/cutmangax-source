package com.crow.module_home.model.resp.topic


import com.squareup.moshi.Json

data class TopicResult(
    @Json(name = "author")
    val mAuthor: List<Author> = emptyList(),

    @Json(name = "c_type")
    val mCType: Int = 0,

    @Json(name = "cover")
    val mCover: String = "",

    @Json(name = "females")
    val mFemales: List<Any> = emptyList(),

    @Json(name = "img_type")
    val mImgType: Int = 0,

    @Json(name = "males")
    val males: List<Any> = emptyList(),

    @Json(name = "name")
    val mName: String = "",

    @Json(name = "parodies")
    val mParodies: List<Any> = emptyList(),

    @Json(name = "path_word")
    val mPathWord: String = "",

    @Json(name = "popular")
    val mPopular: Int = 0,

    @Json(name = "theme")
    val mTheme: List<Theme> = emptyList(),

    @Json(name = "type")
    val mType: Int? = 0
)