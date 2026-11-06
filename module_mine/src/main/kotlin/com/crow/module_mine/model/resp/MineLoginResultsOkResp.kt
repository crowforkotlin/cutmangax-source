package com.crow.module_mine.model.resp

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable




@Serializable
data class MineLoginResultsOkResp (

    @SerialName("ads_vip_end")
    val mAdsVipEnd: JsonElement? = null,

    @SerialName("avatar")
    val mIconUrl: String? = null,

    @SerialName("b_sstv")
    val mBSstv: Boolean? = null,

    @SerialName("b_verify_email")
    val mBVerifyEmail: Boolean? = null,

    @SerialName("cartoon_vip")
    val mCartoonVip: Int? = null,

    @SerialName("cartoon_vip_end")
    val mCartoonVipEnd: JsonElement? = null,

    @SerialName("cartoon_vip_start")
    val mCartoonVipStart: JsonElement? = null,

    @SerialName("close_report")
    val mCloseReport: Boolean? = null,

    @SerialName("comic_vip")
    val mComicVip: Int? = null,

    @SerialName("comic_vip_end")
    val mComicVipEnd: JsonElement? = null,

    @SerialName("comic_vip_start")
    val mComicVipStart: JsonElement? = null,

    @SerialName("datetime_created")
    val mDatetimeCreated: String? = null,

    @SerialName("downloads")
    val mDownloads: Int? = null,

    @SerialName("email")
    val mEmail: String? = null,

    @SerialName("invite_code")
    val mInviteCode: JsonElement? = null,

    @SerialName("invited")
    val mInvited: JsonElement? = null,

    @SerialName("is_authenticated")
    val mIsAuthenticated: Boolean? = null,

    @SerialName("mobile")
    val mMobile: JsonElement? = null,

    @SerialName("mobile_region")
    val mMobileRegion: JsonElement? = null,

    @SerialName("nickname")
    val mNickname: String = "",

    @SerialName("point")
    val mPoint: Int? = null,

    @SerialName("reward_downloads")
    val mRewardDownloads: Int? = null,

    @SerialName("scy_answer")
    val mScyAnswer: Boolean? = null,

    @SerialName("token")
    val mToken: String? = null,

    @SerialName("user_id")
    val mUserId: String? = null,

    @SerialName("username")
    val mUsername: String = "",

    @SerialName("vip_downloads")
    val mVipDownloads: Int? = null,

    /* @SerialName("vip_downloads")
     val mDayDownloadsRefresh: String? = null,

     @SerialName("day_downloads")
     val mDayDownloads: Int? = null,*/

    var mPassword: String? = null,
)