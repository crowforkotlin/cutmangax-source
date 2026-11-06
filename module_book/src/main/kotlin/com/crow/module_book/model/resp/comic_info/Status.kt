package com.crow.module_book.model.resp.comic_info

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable



@Serializable
data class Status(

    @SerialName("display")
    val mDisplay: String = "",

    @SerialName("value")
    val mValue: Int? = 0
) {
    companion object {
        const val LOADING = 0
        const val FINISH = 1
    }
}