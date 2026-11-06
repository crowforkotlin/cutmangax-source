package com.crow.module_main.model.config

import com.squareup.moshi.Json

/**
 * `notice.json` 的结构。
 *
 * @property version 公告版本；本地记录已读版本，小于等于本地就不再弹。
 * @property forceSeconds 关闭按钮倒计时秒数，0 表示可立即关闭。
 * @property buttonText 倒计时结束后按钮上的文案。
 */
data class Notice(
    @Json(name = "version") val version: Long = 0,
    @Json(name = "author") val author: String? = null,
    @Json(name = "time") val time: String? = null,
    @Json(name = "content") val content: String? = null,
    @Json(name = "avatar") val avatar: String? = null,
    @Json(name = "force_seconds") val forceSeconds: Int = 0,
    @Json(name = "button_text") val buttonText: String? = null
)
