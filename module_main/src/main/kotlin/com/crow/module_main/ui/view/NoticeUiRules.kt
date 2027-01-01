package com.crow.module_main.ui.view

import com.crow.module_main.model.config.Notice

internal const val NOTICE_COUNTDOWN_TICK_MS = 1_000L

internal sealed interface NoticeUiState {
    data class Loading(
        val closeAllowed: Boolean,
    ) : NoticeUiState

    data class Failure(
        val closeAllowed: Boolean,
    ) : NoticeUiState

    data class Content(
        val notice: Notice,
        val skipForce: Boolean,
        val cached: Boolean = false,
    ) : NoticeUiState
}

internal sealed interface NoticeCountdown {
    object Idle : NoticeCountdown

    data class Counting(
        val remainingSeconds: Int,
    ) : NoticeCountdown
}

internal sealed interface NoticeActionLabel {
    data class Countdown(
        val seconds: Int,
    ) : NoticeActionLabel

    data class Ready(
        val remoteText: String?,
    ) : NoticeActionLabel
}

// 加载成功后直接进入内容态，倒计时由组合生命周期内的协程驱动。
internal fun NoticeUiState.afterContentLoaded(
    notice: Notice,
    skipForce: Boolean,
    cached: Boolean = false,
): NoticeUiState = NoticeUiState.Content(notice = notice, skipForce = skipForce, cached = cached)

// 只在加载阶段提示失败，已有内容不被迟到的失败回调覆盖。
internal fun NoticeUiState.afterLoadFailed(): NoticeUiState =
    when (this) {
        is NoticeUiState.Loading -> NoticeUiState.Failure(closeAllowed = closeAllowed)
        is NoticeUiState.Failure -> this
        is NoticeUiState.Content -> this
    }

// 失败态才能发起一次重试，进入加载态后直到下一次响应前不可重复触发。
internal fun NoticeUiState.afterRetryRequested(): NoticeUiState? =
    when (this) {
        is NoticeUiState.Failure -> NoticeUiState.Loading(closeAllowed = closeAllowed)
        else -> null
    }

internal fun initialNoticeCountdown(
    forceSeconds: Int,
    skipForce: Boolean,
): NoticeCountdown {
    val seconds = forceSeconds.coerceAtLeast(0)
    return if (!skipForce && seconds > 0) {
        NoticeCountdown.Counting(remainingSeconds = seconds)
    } else {
        NoticeCountdown.Idle
    }
}

internal fun advanceNoticeCountdown(countdown: NoticeCountdown): NoticeCountdown =
    when (countdown) {
        is NoticeCountdown.Counting -> {
            if (countdown.remainingSeconds > 1) {
                NoticeCountdown.Counting(remainingSeconds = countdown.remainingSeconds - 1)
            } else {
                NoticeCountdown.Idle
            }
        }
        NoticeCountdown.Idle -> NoticeCountdown.Idle
    }

internal fun noticeActionLabel(
    countdown: NoticeCountdown,
    remoteText: String?,
): NoticeActionLabel =
    when (countdown) {
        is NoticeCountdown.Counting -> NoticeActionLabel.Countdown(seconds = countdown.remainingSeconds)
        NoticeCountdown.Idle -> NoticeActionLabel.Ready(remoteText = remoteText)
    }

// 空白按钮文案回退确认，非空白远端文案原样保留（包含首尾空白与换行）。
internal fun NoticeActionLabel.Ready.resolveRemoteText(): String? = remoteText?.takeIf { it.isNotBlank() }

// 本地已读版本可能高于远端，写回时只能单调递增。
internal fun monotonicNoticeVersion(
    localVersion: Long,
    remoteVersion: Long,
): Long = maxOf(localVersion, remoteVersion)

internal fun shouldShowNotice(
    localVersion: Long,
    remoteVersion: Long,
): Boolean = remoteVersion > localVersion

// 手动重看仅对本机已读的正版本跳过强制倒计时；未读、非正版本仍需等待。
fun shouldSkipNoticeForce(
    localVersion: Long,
    remoteVersion: Long,
): Boolean = remoteVersion > 0L && localVersion >= remoteVersion
