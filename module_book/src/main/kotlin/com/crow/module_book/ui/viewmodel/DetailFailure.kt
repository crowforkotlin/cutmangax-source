package com.crow.module_book.ui.viewmodel

import com.crow.base.application.AppMessage
import com.crow.mangax.model.resp.ResultErrorKind
import com.crow.mangax.model.resp.classifyResultError

/** 详情失败只向界面传递可展示的提示，避免暴露原始响应或异常中的地址。 */
internal enum class DetailFailure(
    private val message: AppMessage,
) {
    OFFICIAL_APP(AppMessage.OFFICIAL),
    LIMITED(AppMessage.LIMITED),
    WORK_GONE(AppMessage.WORK_GONE),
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
            return when (classifyResultError(code, message)) {
                ResultErrorKind.OFFICIAL -> OFFICIAL_APP
                ResultErrorKind.LIMITED -> LIMITED
                ResultErrorKind.WORK_GONE -> WORK_GONE
                ResultErrorKind.REJECTED -> if (code == 200) INCOMPLETE else REJECTED
            }
        }

        fun display(message: String?): String = values().firstOrNull { it.hint == message }?.hint ?: UNAVAILABLE.hint
    }
}
