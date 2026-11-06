package com.crow.mangax.model.resp

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class MangaXResultsResp(

    @SerialName("avatar")
    val mAvatar: String? = null,

    @SerialName("datetime_created")
    val mDatetimeCreated: String = "",

    @SerialName("invite_code")
    val mInviteCode: JsonElement? = null,

    @SerialName("nickname")
    val mNickname: String = "",

    @SerialName("token")
    val mToken: JsonElement? = null,

    @SerialName("user_id")
    val mUserId: String = "",

    @SerialName("uuid")
    val mUuid: String = "",
)