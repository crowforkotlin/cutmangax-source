package com.crow.module_anime.model.req


import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class RegReq(

    @SerialName("username")
    val mUsername: String = "",

    @SerialName("password")
    val mPassword: String = "",

    @SerialName("question")
    val mQuestion: String = "${System.currentTimeMillis()}",

    @SerialName("answer")
    val mAnswer: String = "${System.currentTimeMillis() shr 1}",

    @SerialName("source")
    val mSource: String = "Offical",

    @SerialName("platform")
    val mPlatform: String = "1",

    @SerialName("version")
    val mVersion: String = "2024.01.01"
)