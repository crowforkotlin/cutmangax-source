package com.crow.module_anime.model.resp.reg

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class UserRegResp(

    @SerialName("avatar")
    val mAvatar: String? = null,

    @SerialName("cartoon_vip")
    val mCartoonVip: Int = 0,

    @SerialName("comic_vip")
    val mComicVip: Int = 0,

    @SerialName("datetime_created")
    val mDatetimeCreated: String? = null,

    @SerialName("invite_code")
    val mInviteCode: String? = null,

    @SerialName("nickname")
    val mNickname: String? = null,

    @SerialName("token")
    val mToken: String? = null,

    @SerialName("user_id")
    val mUserId: String? = null,

    @SerialName("uuid")
    val mUUID: String? = null
)