package com.crow.module_book.ui.viewmodel

import com.crow.base.application.AppMessage

/** 详情失败只向界面传递可展示的提示，避免暴露原始响应或异常中的地址。 */
internal enum class DetailFailure(
    private val message: AppMessage,
) {
    OFFICIAL_APP(AppMessage.OFFICIAL),
    LIMITED(AppMessage.LIMITED),
    INCOMPLETE(AppMessage.INCOMPLETE),
    REJECTED(AppMessage.REJECTED),
    UNAVAILABLE(AppMessage.UNAVAILABLE),
    ;

    val hint: String get() = message()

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
