package com.crow.module_anime.model.resp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class UserFailureResp(

    @SerialName("detail")
    val mDetail: String = "",
)