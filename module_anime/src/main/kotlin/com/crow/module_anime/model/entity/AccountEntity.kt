package com.crow.module_anime.model.entity

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
data class AccountEntity(

    @SerialName("username")
    val mUsername: String = "",

    @SerialName("password")
    val mPassword: String = "",

    @SerialName("token")
    val mToken: String? = null,
)
