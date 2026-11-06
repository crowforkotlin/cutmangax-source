package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.comic_info.ComicInfoResult
import com.crow.module_book.model.resp.comic_info.Group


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

@Serializable
data class ComicInfoResp(
    @SerialName("comic")
    val mComic: ComicInfoResult? = null,

    @SerialName("groups")
    val mGroups: Map<String, Group> = emptyMap(),

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean = false,

    @SerialName("popular")
    val mPopular: Int? = 0
)