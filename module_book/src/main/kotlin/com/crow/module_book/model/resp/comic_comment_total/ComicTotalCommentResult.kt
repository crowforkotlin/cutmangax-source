package com.crow.module_book.model.resp.comic_comment_total

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class ComicTotalCommentResult(

    @SerialName("comment")
    val mComment: String = "",

    @SerialName("count")
    val mCount: Int = 0,

    @SerialName("create_at")
    val mCreateAt: String = "",

    @SerialName("id")
    val mId: Int = 0,

    @SerialName("parent_id")
    val mParentId: JsonElement? = null,

    @SerialName("parent_user_id")
    val mParentUserId: JsonElement? = null,

    @SerialName("parent_user_name")
    val mParentUserName: JsonElement? = null,

    @SerialName("user_avatar")
    val mUserAvatar: String = "",

    @SerialName("user_id")
    val mUserId: String = "",

    @SerialName("user_name")
    val mUserName: String? = null
)