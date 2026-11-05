package com.crow.module_discover.model.resp.comic_home

import com.squareup.moshi.Json


data class DiscoverComicHomeResult (

    @Json(name =  "author")
    val mAuthor: List<Author> = emptyList(),

    @Json(name =  "cover")
    val mImageUrl: String = "",

    @Json(name =  "datetime_updated")
    val mDatetimeUpdated: String = "",

    @Json(name =  "females")
    val mFemales: List<Any> = emptyList(),

    @Json(name =  "free_type")
    val mFreeType: FreeType? = null,

    @Json(name =  "males")
    val mMales: List<Any> = emptyList(),

    @Json(name =  "name")
    val mName: String = "",

    @Json(name =  "path_word")
    val mPathWord: String = "",

    @Json(name =  "popular")
    val mPopular: Int = 0,

    @Json(name =  "theme")
    val mTheme: List<Theme> = emptyList()
)