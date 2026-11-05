package com.crow.module_main.model.resp

import com.squareup.moshi.Json

data class MainNoticeResp(
    @Json(name = "author")
    val mAuthor: String? = null,

    @Json(name = "content")
    val mContent: String? = null,

    @Json(name = "time")
    val mTime: String? = null,

    @Json(name = "force_time")
    val mForceTime: Int = 0,

    @Json(name = "version")
    val mVersion: Long = 0,

    @Json(name = "force_content")
    val mForceContent: String? = null,

    @Json(name = "readed_button_text")
    val mReadedButtonText: String? = null,

    @Json(name = "new_time")
    val mNewTime: String? = null,

    @Json(name = "new_author")
    val mNewAuthor: String? = null,

    @Json(name = "author_icon_link")
    val mAuthorLink: String? = null
)