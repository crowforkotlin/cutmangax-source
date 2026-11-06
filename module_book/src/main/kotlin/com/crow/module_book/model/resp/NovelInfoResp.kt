package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.novel_info.NovelInfoResult


@Serializable
data class NovelInfoResp(
    @SerialName("book")
    val mNovel: NovelInfoResult? = null,

    @SerialName("is_lock")
    val isLock: Boolean = false,

    @SerialName("is_login")
    val isLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val isMobileBind: Boolean = false,

    @SerialName("is_vip")
    val isVip: Boolean = false,

    @SerialName("popular")
    val popular: Int? = 0
)