package com.crow.module_mine.model.resp.user_info

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Info
 *
 * @property mIconUrl 完整的头像地址
 * @property mIconUrlRP 头像路径
 * @property mGender 性别集
 * @property mInviteCode 邀请码
 * @property mMobile 手机用户
 * @property mMobileRegion 区域
 * @property mNickname 昵称
 * @property mUsername 用户名
 * @constructor Create empty Info
 */

@Serializable
data class Info(

    @SerialName("avatar")
    val mIconUrl: String = "",

    @SerialName("avatar_rp")
    val mIconUrlRP: String = "",

    @SerialName("gender")
    val mGender: GenderX? = null,

    @SerialName("invite_code")
    val mInviteCode: JsonElement? = null,

    @SerialName("mobile")
    val mMobile: JsonElement? = null,

    @SerialName("mobile_region")
    val mMobileRegion: JsonElement? = null,

    @SerialName("nickname")
    val mNickname: String = "",

    @SerialName("username")
    val mUsername: String? = null
)