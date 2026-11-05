package com.crow.module_book.model.resp.comic_info


import com.squareup.moshi.Json

data class ComicInfoResult(

    @Json(name =  "alias")
    val mAlias: String = "",

    @Json(name =  "author")
    val mAuthor: List<Author> = emptyList(),

    @Json(name =  "b_404")
    val mB404: Boolean = false,

    @Json(name =  "b_hidden")
    val mBHidden: Boolean = false,

    @Json(name =  "brief")
    val mBrief: String = "",

    @Json(name =  "close_comment")
    val mBloseComment: Boolean = false,

    @Json(name =  "close_roast")
    val mCloseRoast: Boolean = false,

    @Json(name =  "clubs")
    val mClubs: List<Any> = emptyList(),

    @Json(name =  "cover")
    val mCover: String = "",

    @Json(name =  "datetime_updated")
    val mDatetimeUpdated: String = "",

    @Json(name =  "females")
    val mFemales: List<Any?> = emptyList(),

    @Json(name =  "free_type")
    val mFreeType: FreeType = FreeType(),

    @Json(name =  "img_type")
    val mImgType: Int = 0,

    @Json(name =  "last_chapter")
    val mLastChapter: LastChapter = LastChapter(),

    @Json(name =  "males")
    val mMales: List<Any> = emptyList(),

    @Json(name =  "name")
    val mName: String = "",

    @Json(name =  "parodies")
    val mParodies: List<Any> = emptyList(),

    @Json(name =  "path_word")
    val mPathWord: String = "",

    @Json(name =  "popular")
    val mPopular: Int = 0,

    @Json(name =  "reclass")
    val mReclass: Reclass = Reclass(),

    @Json(name =  "region")
    val mRegion: Region = Region(),

    @Json(name =  "restrict")
    val mRestrict: Restrict = Restrict(),

    @Json(name =  "seo_baidu")
    val mSeoBaidu: String = "",

    @Json(name =  "status")
    val mStatus: Status = Status(),

    @Json(name =  "theme")
    val mTheme: List<Theme> = emptyList(),

    @Json(name =  "uuid")
    val mUuid: String? = null,
)