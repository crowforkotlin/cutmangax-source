package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.comic_page.Chapter
import com.crow.module_book.model.resp.comic_page.Comic


@Serializable
data class  ComicPageResp(
    @SerialName("chapter")
    val mChapter: Chapter = Chapter(),

    @SerialName("comic")
    val mComic: Comic = Comic(),

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean = false,

    @SerialName("show_app")
    val mShowApp: Boolean? = false
)

internal fun ComicPageResp?.requireContentsSize() = this?.mChapter?.mSize ?: 0