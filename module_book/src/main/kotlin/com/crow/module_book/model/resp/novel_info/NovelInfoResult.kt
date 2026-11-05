package com.crow.module_book.model.resp.novel_info

import com.squareup.moshi.Json


data class NovelInfoResult(
    @Json(name =  "author")
    val mAuthor: List<Author> = emptyList(),

    @Json(name =  "brief")
    val mBrief: String = "",

    @Json(name =  "close_comment")
    val mCloseComment: Boolean = false,

    @Json(name =  "close_roast")
    val mCloseRoast: Boolean = false,

    @Json(name =  "cover")
    val mCover: String = "",

    @Json(name =  "datetime_updated")
    val mDatetimeUpdated: String = "",

    @Json(name =  "last_chapter")
    val mLastChapter: LastChapter = LastChapter(),

    @Json(name =  "name")
    val mName: String = "",

    @Json(name =  "parodies")
    val mParodies: List<Any> = emptyList(),

    @Json(name =  "path_word")
    val mPathWord: String = "",

    @Json(name =  "popular")
    val mPopular: Int = 0,

    @Json(name =  "region")
    val mRegion: Region = Region(),

    @Json(name =  "status")
    val mStatus: Status = Status(),

    @Json(name =  "theme")
    val mTheme: List<Theme> = emptyList(),

    @Json(name =  "uuid")
    val mUuid: String? = null
)