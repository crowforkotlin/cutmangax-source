package com.crow.module_anime.model.resp.login


import com.squareup.moshi.Json

data class UserLoginResp(

    @Json(name = "ads_vip_end")
    val mAdsVipEnd: Any? = null,

    @Json(name = "avatar")
    val mAvatar: String? = null,

    @Json(name = "b_sstv")
    val mBSstv: Boolean? = null,

    @Json(name = "b_verify_email")
    val mBVerifyEmail: Boolean? = null,

    @Json(name = "cartoon_vip")
    val mCartoonVip: Int? = null,

    @Json(name = "cartoon_vip_end")
    val mCartoonVipEnd: Any? = null,

    @Json(name = "cartoon_vip_start")
    val mCartoonVipStart: Any? = null,

    @Json(name = "close_report")
    val mCloseReport: Boolean? = null,

    @Json(name = "comic_vip")
    val mComicVip: Int? = null,

    @Json(name = "comic_vip_end")
    val mComicVipEnd: Any? = null,

    @Json(name = "comic_vip_start")
    val mComicVipStart: Any? = null,

    @Json(name = "datetime_created")
    val mDatetimeCreated: String? = null,

    @Json(name = "downloads")
    val mDownloads: Int? = null,

    @Json(name = "email")
    val mEmail: String? = null,

    @Json(name = "invite_code")
    val mInviteCode: String? = null,

    @Json(name = "invited")
    val mInvited: Any? = null,

    @Json(name = "is_authenticated")
    val mIsAuthenticated: Boolean? = null,

    @Json(name = "mobile")
    val mMobile: Any? = null,

    @Json(name = "mobile_region")
    val mMobileRegion: Any? = null,

    @Json(name = "nickname")
    val mNickname: String? = null,

    @Json(name = "point")
    val mPoint: Int? = null,

    @Json(name = "reward_downloads")
    val mRewardDownloads: Int? = null,

    @Json(name = "scy_answer")
    val mScyAnswer: Boolean? = null,

    @Json(name = "token")
    val mToken: String? = null,

    @Json(name = "user_id")
    val mUserId: String? = null,

    @Json(name = "username")
    val mUsername: String? = null,

    @Json(name = "vip_downloads")
    val mVipDownloads: Int? = null
)