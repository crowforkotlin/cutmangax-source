package com.crow.module_anime.model.req


import com.squareup.moshi.Json
import java.util.UUID

data class RegReq(

    @Json(name = "username")
    val mUsername: String,

    @Json(name = "password")
    val mPassword: String,

    @Json(name = "question")
    val mQuestion: String = "${System.currentTimeMillis()}",

    @Json(name = "answer")
    val mAnswer: String = "${System.currentTimeMillis() shr 1}",

    @Json(name = "source")
    val mSource: String = "Offical",

    @Json(name = "platform")
    val mPlatform: String = "1",

    @Json(name = "version")
    val mVersion: String = "2024.01.01"
)