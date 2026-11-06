package com.crow.module_anime.model.resp.info

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class AnimeInfoResp(

    @SerialName("cartoon")
    val mCartoon: Cartoon = Cartoon(),

    @SerialName("collect")
    val mCollect: JsonElement? = null,

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean = false,

    @SerialName("popular")
    val mPopular: Int = 0,
)