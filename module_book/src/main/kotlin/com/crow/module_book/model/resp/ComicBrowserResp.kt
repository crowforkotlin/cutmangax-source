package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.comic_browser.Browse

@Serializable
data class ComicBrowserResp(

    @SerialName("browse")
    val mBrowse: Browse? = null,

    @SerialName("collect")
    val mCollectId: Int = 0,

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean = false,
)