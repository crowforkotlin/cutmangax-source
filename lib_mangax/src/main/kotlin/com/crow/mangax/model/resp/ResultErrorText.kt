package com.crow.mangax.model.resp

import com.crow.base.application.AppMessage
import com.crow.base.application.app

/**
 * User-facing text for a non-200 envelope.
 *
 * The live API uses `code:210` for two unrelated conditions, distinguished only by
 * the message:
 *
 *   "請到官網更新最新APP(…) 您或您身邊的人曾經下載過破解版本的拷貝漫畫…"
 *       → probabilistic throttling. It clears on its own; a retry is reasonable.
 *
 *   "該作品已下架或已合并入其他同系列作品。【您可以用作品名稱搜索…】"
 *       → the work is gone. The same request will never succeed, so retrying just
 *         adds load and keeps the UI in a spinner.
 *
 * The framework previously showed one hardcoded string for every non-200 code
 * ("您的IP被拷贝拉入了黑名单…"), which is wrong for the second case and hides the
 * server's own explanation. Prefer the server's message when it carries one.
 */
fun MangaXResultResp<*>.errorText(): String {
    val server = mMessage.trim()
    if (server.isNotEmpty()) {
        return if (isGoneWorkMessage(server)) AppMessage.WORK_GONE() else server
    }
    return app.getString(com.crow.mangax.R.string.mangax_unknow_error)
}

/** True when the throttle window applies, i.e. a retry is expected to succeed. */
fun MangaXResultResp<*>.isThrottled(): Boolean = mCode == THROTTLE_CODE

/** True when the server says the work itself is unavailable. */
fun MangaXResultResp<*>.isWorkGone(): Boolean = isGoneWorkMessage(mMessage)

private fun isGoneWorkMessage(message: String): Boolean = GONE_MARKERS.any { it in message }

private const val THROTTLE_CODE = 210

private val GONE_MARKERS = listOf("下架", "已合并", "已合併", "搜索")
