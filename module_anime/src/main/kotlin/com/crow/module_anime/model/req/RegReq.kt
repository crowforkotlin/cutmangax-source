package com.crow.module_anime.model.req


import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * 注册请求体。
 *
 * 每个字段都必须带 [EncodeDefault]：全局 `baseJson` 没有开 `encodeDefaults`，
 * 序列化时值等于默认值的字段会被直接省略。而这里的 `source / platform / version`
 * 取值恰好都等于默认值，于是请求里根本没有这三个字段——服务端照样返回
 * `code=200` 和一个 `user_id`，但**不会真的写入可登录的账号**，紧接着的登录
 * 因此恒返回 `210 該賬戶不存在`。
 *
 * 实测对照（同一后端）：
 *   只发 username/password/question/answer → 注册 200，登录 210
 *   带上 source/platform/version          → 注册 200，登录 200
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegReq(

    @SerialName("username")
    @EncodeDefault
    val mUsername: String = "",

    @SerialName("password")
    @EncodeDefault
    val mPassword: String = "",

    @SerialName("question")
    @EncodeDefault
    val mQuestion: String = "${System.currentTimeMillis()}",

    @SerialName("answer")
    @EncodeDefault
    val mAnswer: String = "${System.currentTimeMillis() shr 1}",

    @SerialName("source")
    @EncodeDefault
    val mSource: String = "Offical",

    @SerialName("platform")
    @EncodeDefault
    val mPlatform: String = "1",

    @SerialName("version")
    @EncodeDefault
    val mVersion: String = "2024.01.01"
)
