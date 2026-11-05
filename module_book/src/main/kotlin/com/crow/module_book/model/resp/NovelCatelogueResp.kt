package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.novel_catelogue.Book
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.squareup.moshi.Json


data class NovelCatelogueResp(
    @Json(name =  "book")
    val book: Book? = null,
    @Json(name =  "is_lock")
    val isLock: Boolean = false,
    @Json(name =  "is_login")
    val isLogin: Boolean = false,
    @Json(name =  "is_mobile_bind")
    val isMobileBind: Boolean = false,
    @Json(name =  "is_vip")
    val isVip: Boolean = false,
    @Json(name =  "volume")
    val volume: Volume? = null
)