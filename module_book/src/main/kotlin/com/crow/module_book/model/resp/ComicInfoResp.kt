package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.comic_info.ComicInfoResult
import com.crow.module_book.model.resp.comic_info.Group
import com.squareup.moshi.Json


/**
 * Results
 *
 * @property mComicInfoResult 漫画集
 * @property mGroups
 * @property mIsLock
 * @property mIsLogin
 * @property mIsMobileBind
 * @property mIsVip
 * @property mPopular
 * @constructor Create empty Results
 */

data class ComicInfoResp(
    @Json(name =  "comic")
    val mComic: ComicInfoResult? = null,

    @Json(name =  "groups")
    val mGroups: Map<String, Group> = emptyMap(),

    @Json(name =  "is_lock")
    val mIsLock: Boolean = false,

    @Json(name =  "is_login")
    val mIsLogin: Boolean = false,

    @Json(name =  "is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @Json(name =  "is_vip")
    val mIsVip: Boolean = false,

    @Json(name =  "popular")
    val mPopular: Int? = 0
)