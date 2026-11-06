package com.crow.module_anime.model.resp.video

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class AnimeVideoResp(

    @SerialName("cartoon")
    val mCartoon: Cartoon = Cartoon(),

    @SerialName("chapter")
    val mChapter: Chapter = Chapter(),

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean = false,
)