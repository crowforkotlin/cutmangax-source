package com.crow.module_book.model.resp

import com.crow.module_book.model.resp.novel_catelogue.Book
import com.crow.module_book.model.resp.novel_catelogue.Volume
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NovelCatelogueResp(
    @SerialName("book")
    val book: Book? = null,
    @SerialName("is_lock")
    val isLock: Boolean = false,
    @SerialName("is_login")
    val isLogin: Boolean = false,
    @SerialName("is_mobile_bind")
    val isMobileBind: Boolean = false,
    @SerialName("is_vip")
    val isVip: Boolean = false,
    @SerialName("volume")
    val volume: Volume? = null,
)
