package com.crow.module_book.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_book.model.resp.novel_browser.Browse


@Serializable
data class NovelBrowserResp(

    @SerialName("browse")
    val mBrowse: Browse? = null,

    @SerialName("collect")
    // 服务端未收藏时返回 null，收藏时给出收藏 id。必须用可空类型承接：
    // 若声明成 Int = 0，`mCollect == null` 恒为 false，"未收藏"会被判成"已收藏"。
    val mCollect: Int? = null,

    @SerialName("is_lock")
    val mIsLock: Boolean = false,

    @SerialName("is_login")
    val mIsLogin: Boolean = false,

    @SerialName("is_mobile_bind")
    val mIsMobileBind: Boolean = false,

    @SerialName("is_vip")
    val mIsVip: Boolean? = false
)
