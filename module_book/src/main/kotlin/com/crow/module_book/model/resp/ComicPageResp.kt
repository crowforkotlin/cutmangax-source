package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.comic_page.Chapter
import com.crow.module_book.model.resp.comic_page.Comic
import com.squareup.moshi.Json


data class  ComicPageResp(
    @Json(name =  "chapter")
    val mChapter: Chapter = Chapter(),

    @Json(name =  "comic")
    val mComic: Comic = Comic(),

    @Json(name =  "is_lock")
    val mIsLock: Boolean = false,

    @Json(name =  "is_login")
    val mIsLogin: Boolean = false,

    @Json(name =  "is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @Json(name =  "is_vip")
    val mIsVip: Boolean = false,

    @Json(name =  "show_app")
    val mShowApp: Boolean? = false
)

internal fun ComicPageResp?.requireContentsSize() = this?.mChapter?.mSize ?: 0