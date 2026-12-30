package com.crow.module_book.ui.compose

import android.content.Context
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.module_book.R

/** 一次入队操作的结果分类，统一漫画与小说选章页的提示口径。 */
internal enum class DownloadEnqueueOutcome { NONE_SELECTED, NOTHING_ADDED, ADDED, PARTIAL }

internal data class DownloadEnqueueSummary(
    val outcome: DownloadEnqueueOutcome,
    val added: Int = 0,
    val skipped: Int = 0,
)

/**
 * 仅按实际入队结果汇总提示：未选择与无新增分开，部分重复时保留真实成功数。
 * 跳过数由选择数与实际入队数的差值推导，页面预过滤掉的重复项也会计入。
 */
internal fun summarizeDownloadEnqueue(
    selectedCount: Int,
    addedCount: Int,
): DownloadEnqueueSummary {
    val skipped = (selectedCount - addedCount).coerceAtLeast(0)
    return when {
        selectedCount <= 0 -> DownloadEnqueueSummary(DownloadEnqueueOutcome.NONE_SELECTED)
        addedCount <= 0 -> DownloadEnqueueSummary(DownloadEnqueueOutcome.NOTHING_ADDED, skipped = skipped)
        skipped > 0 -> DownloadEnqueueSummary(DownloadEnqueueOutcome.PARTIAL, addedCount, skipped)
        else -> DownloadEnqueueSummary(DownloadEnqueueOutcome.ADDED, addedCount)
    }
}

/** 仅在实际加入队列时显示成功反馈。 */
internal fun showDownloadEnqueueFeedback(
    context: Context,
    summary: DownloadEnqueueSummary,
) {
    when (summary.outcome) {
        DownloadEnqueueOutcome.NONE_SELECTED -> toast(context.getString(R.string.book_download_none_selected))
        DownloadEnqueueOutcome.NOTHING_ADDED ->
            toast(context.getString(R.string.book_download_enqueue_nothing_added, summary.skipped))
        DownloadEnqueueOutcome.ADDED ->
            successFeedback(context.getString(R.string.book_download_enqueue_added, summary.added))
        DownloadEnqueueOutcome.PARTIAL ->
            successFeedback(context.getString(R.string.book_download_enqueue_partial, summary.added, summary.skipped))
    }
}
