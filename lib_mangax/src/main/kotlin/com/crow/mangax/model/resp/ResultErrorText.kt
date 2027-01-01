package com.crow.mangax.model.resp

import com.crow.base.application.AppMessage
import com.crow.base.application.app

/** 非 200 响应的分类结果，供调用方按类别展示提示。 */
enum class ResultErrorKind {
    OFFICIAL,
    LIMITED,
    WORK_GONE,
    REJECTED,
}

/** 根据业务码与服务端文案归类错误，未知文案统一归为 [ResultErrorKind.REJECTED]。 */
fun classifyResultError(
    code: Int,
    message: String,
): ResultErrorKind {
    val compact = message.filterNot { it.isWhitespace() || it == '\u00A0' }
    val official =
        ("官网" in compact || "官網" in compact || "官方" in compact) &&
            compact.contains("app", ignoreCase = true)
    if (official) {
        return ResultErrorKind.OFFICIAL
    }
    val limited =
        code == TOO_MANY_REQUESTS_CODE ||
            "频繁" in compact ||
            "頻繁" in compact ||
            "限流" in compact
    if (limited) {
        return ResultErrorKind.LIMITED
    }
    if ("下架" in compact || "已合并" in compact || "已合併" in compact) {
        return ResultErrorKind.WORK_GONE
    }
    return ResultErrorKind.REJECTED
}

/** 非 200 响应的用户提示；业务码 210 可能表示限流或作品下架、已合并，需结合服务端文案区分。 */
fun MangaXResultResp<*>.errorText(): String {
    val server = mMessage.trim()
    return when (classifyResultError(mCode, mMessage)) {
        ResultErrorKind.OFFICIAL -> AppMessage.OFFICIAL()
        ResultErrorKind.LIMITED -> AppMessage.LIMITED()
        ResultErrorKind.WORK_GONE -> AppMessage.WORK_GONE()
        ResultErrorKind.REJECTED ->
            if (server.isNotEmpty()) {
                server
            } else {
                app.getString(com.crow.mangax.R.string.mangax_unknow_error)
            }
    }
}

private const val TOO_MANY_REQUESTS_CODE = 429
