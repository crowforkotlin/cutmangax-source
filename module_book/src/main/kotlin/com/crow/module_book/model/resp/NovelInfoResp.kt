package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.novel_info.NovelInfoResult
import com.squareup.moshi.Json


data class NovelInfoResp(
    @Json(name =  "book")
    val mNovel: NovelInfoResult? = null,

    @Json(name =  "is_lock")
    val isLock: Boolean = false,

    @Json(name =  "is_login")
    val isLogin: Boolean = false,

    @Json(name =  "is_mobile_bind")
    val isMobileBind: Boolean = false,

    @Json(name =  "is_vip")
    val isVip: Boolean = false,

    @Json(name =  "popular")
    val popular: Int? = 0
)