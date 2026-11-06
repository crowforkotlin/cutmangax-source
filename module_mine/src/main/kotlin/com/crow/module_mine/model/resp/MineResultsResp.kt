package com.crow.module_mine.model.resp

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class MineResultsResp(

    @SerialName("avatar")
    val mAvatar: String = "",

    @SerialName("datetime_created")
    val mDatetimeCreated: String? = null,

    @SerialName("invite_code")
    val mInviteCode: JsonElement? = null,

    @SerialName("nickname")
    val mNickname: String = "",

    @SerialName("token")
    val mToken: JsonElement? = null,

    @SerialName("user_id")
    val mUserId: String? = null,

    @SerialName("uuid")
    val mUuid: String? = null
)