package com.crow.module_main.model.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


/**
 * `notice.json` 的结构。
 *
 * @property version 公告版本；本地记录已读版本，小于等于本地就不再弹。
 * @property forceSeconds 关闭按钮倒计时秒数，0 表示可立即关闭。
 * @property buttonText 倒计时结束后按钮上的文案。
 */
@Serializable
data class Notice(
    @SerialName("version") val version: Long = 0,
    @SerialName("author") val author: String? = null,
    @SerialName("time") val time: String? = null,
    @SerialName("content") val content: String? = null,
    @SerialName("avatar") val avatar: String? = null,
    @SerialName("force_seconds") val forceSeconds: Int = 0,
    @SerialName("button_text") val buttonText: String? = null
)
