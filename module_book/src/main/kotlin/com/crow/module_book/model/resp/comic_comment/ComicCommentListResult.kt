package com.crow.module_book.model.resp.comic_comment

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicCommentListResult(

    @SerialName("comment")
    val mComment: String = "",

    @SerialName("create_at")
    val mCreateAt: String = "",

    @SerialName("id")
    val mId: Int = 0,

    @SerialName("user_avatar")
    val mUserAvatar: String = "",

    @SerialName("user_id")
    val mUserId: String = "",

    @SerialName("user_name")
    val mUserName: String? = null
)