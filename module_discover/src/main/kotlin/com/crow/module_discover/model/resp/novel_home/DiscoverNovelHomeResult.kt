package com.crow.module_discover.model.resp.novel_home

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class DiscoverNovelHomeResult (

    @SerialName("author")
    val mAuthor: List<Author> = emptyList(),

    @SerialName("cover")
    val mImageUrl: String = "",

    @SerialName("datetime_updated")
    val mDatetimeUpdated: String = "",

    @SerialName("name")
    val mName: String = "",

    @SerialName("path_word")
    val mPathWord: String = "",

    @SerialName("popular")
    val mPopular: Int = 0,

    @SerialName("status")
    val mStatus: Int = 0,
)