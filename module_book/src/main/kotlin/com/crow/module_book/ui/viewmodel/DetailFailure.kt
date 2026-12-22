package com.crow.module_book.ui.viewmodel

/** 详情失败只向界面传递可展示的提示，避免暴露原始响应或异常中的地址。 */
internal enum class DetailFailure(
    val hint: String,
) {
    OFFICIAL_APP("服务端要求使用官方应用，暂时无法获取详情。"),
    LIMITED("请求过于频繁，请稍后重试。"),
    INCOMPLETE("服务端返回的作品信息不完整，请稍后重试。"),
    REJECTED("服务端未能提供作品详情，请稍后重试。"),
    UNAVAILABLE("详情加载失败，请检查网络后重试。"),
    ;

    companion object {
        fun fromResponse(
            code: Int,
            message: String,
            uuid: String?,
        ): DetailFailure? {
            if (code == 200 && !uuid.isNullOrBlank()) return null
            val text = message.filterNot { it.isWhitespace() }
            return when {
                text.contains("app", ignoreCase = true) &&
                    listOf("官方", "官网", "官網").any { it in text } -> OFFICIAL_APP
                code == 429 || "频繁" in text || "頻繁" in text -> LIMITED
                code == 200 -> INCOMPLETE
                else -> REJECTED
            }
        }

        fun display(message: String?): String = values().firstOrNull { it.hint == message }?.hint ?: UNAVAILABLE.hint
    }
}
