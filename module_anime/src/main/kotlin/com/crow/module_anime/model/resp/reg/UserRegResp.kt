package com.crow.module_anime.model.resp.reg


import com.squareup.moshi.Json

data class UserRegResp(

    @Json(name = "avatar")
    val mAvatar: String? = null,

    @Json(name = "cartoon_vip")
    val mCartoonVip: Int = 0,

    @Json(name = "comic_vip")
    val mComicVip: Int = 0,

    @Json(name = "datetime_created")
    val mDatetimeCreated: String? = null,

    @Json(name = "invite_code")
    val mInviteCode: String? = null,

    @Json(name = "nickname")
    val mNickname: String? = null,

    @Json(name = "token")
    val mToken: String? = null,

    @Json(name = "user_id")
    val mUserId: String? = null,

    @Json(name = "uuid")
    val mUUID: String? = null
)