package com.crow.mangax.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



/**
 * Home page resp
 *
 * @property mCode 响应码
 * @property mMessage 消息
 * @property mResults 结果集
 * @constructor Create empty Home page resp
 */

@Serializable
data class MangaXNullableResultResp<T>(

    @SerialName("code")
    val mCode: Int = 0,

    @SerialName("message")
    val mMessage: String = "",

    @SerialName("results")
    val mResults: T? = null,
)