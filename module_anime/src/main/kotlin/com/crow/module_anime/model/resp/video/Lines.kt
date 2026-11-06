package com.crow.module_anime.model.resp.video

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Lines(
    @SerialName("line1")
    val mLine1: Line1 = Line1(),

    @SerialName("line2")
    val mLine2: Line1 = Line1(),

    @SerialName("line3")
    val mLine3: Line1 = Line1(),
)