package com.crow.module_mine.model.resp

import com.squareup.moshi.Json


data class MineResultsResp(

    @Json(name =  "avatar")
    val mAvatar: String = "",

    @Json(name =  "datetime_created")
    val mDatetimeCreated: String? = null,

    @Json(name =  "invite_code")
    val mInviteCode: Any? = null,

    @Json(name =  "nickname")
    val mNickname: String = "",

    @Json(name =  "token")
    val mToken: Any? = null,

    @Json(name =  "user_id")
    val mUserId: String? = null,

    @Json(name =  "uuid")
    val mUuid: String? = null
)