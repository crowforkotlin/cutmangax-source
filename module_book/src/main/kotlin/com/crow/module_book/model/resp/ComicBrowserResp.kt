package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.comic_browser.Browse
import com.squareup.moshi.Json

data class ComicBrowserResp(

    @Json(name =  "browse")
    val mBrowse: Browse? = null,

    @Json(name =  "collect")
    val mCollectId: Int = 0,

    @Json(name =  "is_lock")
    val mIsLock: Boolean = false,

    @Json(name =  "is_login")
    val mIsLogin: Boolean = false,

    @Json(name =  "is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @Json(name =  "is_vip")
    val mIsVip: Boolean = false,
)