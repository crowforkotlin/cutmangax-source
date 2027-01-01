package com.crow.module_main.ui.view

import com.crow.module_main.model.config.Notice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeUiRulesTest {
    @Test
    fun initialCountdownHonorsForceSecondsAndSkipForce() {
        assertEquals(NoticeCountdown.Counting(remainingSeconds = 3), initialNoticeCountdown(3, false))
        assertEquals(NoticeCountdown.Idle, initialNoticeCountdown(0, false))
        assertEquals(NoticeCountdown.Idle, initialNoticeCountdown(-1, false))
        assertEquals(NoticeCountdown.Idle, initialNoticeCountdown(3, true))
    }

    @Test
    fun advanceCountdownUnlocksAfterLastSecond() {
        var countdown: NoticeCountdown = initialNoticeCountdown(3, false)
        val labels = mutableListOf<String>()
        repeat(4) {
            countdown = advanceNoticeCountdown(countdown)
            labels +=
                when (val label = noticeActionLabel(countdown, "知道了")) {
                    is NoticeActionLabel.Countdown -> label.seconds.toString()
                    is NoticeActionLabel.Ready -> label.resolveRemoteText().orEmpty()
                }
        }
        assertEquals(listOf("2", "1", "知道了", "知道了"), labels)
        assertEquals(NoticeCountdown.Idle, advanceNoticeCountdown(NoticeCountdown.Idle))
    }

    @Test
    fun countdownLabelShowsSecondsThenRemoteText() {
        assertEquals(
            NoticeActionLabel.Countdown(seconds = 2),
            noticeActionLabel(NoticeCountdown.Counting(remainingSeconds = 2), "确定"),
        )
        assertEquals(
            NoticeActionLabel.Ready(remoteText = "确定"),
            noticeActionLabel(NoticeCountdown.Idle, "确定"),
        )
    }

    @Test
    fun readyLabelFallsBackForBlankTextAndKeepsNonBlankText() {
        assertNull(NoticeActionLabel.Ready(remoteText = null).resolveRemoteText())
        assertNull(NoticeActionLabel.Ready(remoteText = "").resolveRemoteText())
        assertNull(NoticeActionLabel.Ready(remoteText = "  ").resolveRemoteText())
        assertNull(NoticeActionLabel.Ready(remoteText = "\n\t ").resolveRemoteText())
        assertEquals(
            "确定\n按钮",
            NoticeActionLabel.Ready(remoteText = "确定\n按钮").resolveRemoteText(),
        )
        assertEquals(
            "  确定  \n",
            NoticeActionLabel.Ready(remoteText = "  确定  \n").resolveRemoteText(),
        )
    }

    @Test
    fun failureAndRetryKeepCloseRuleAndOnlyRetryOnceUntilResponse() {
        val loading = NoticeUiState.Loading(closeAllowed = true)
        val failed = loading.afterLoadFailed()
        assertEquals(NoticeUiState.Failure(closeAllowed = true), failed)
        assertEquals(failed, failed.afterLoadFailed())

        val retrying = failed.afterRetryRequested()
        assertEquals(NoticeUiState.Loading(closeAllowed = true), retrying)
        assertNull(retrying?.afterRetryRequested())

        val failedAgain = retrying?.afterLoadFailed()
        assertEquals(NoticeUiState.Failure(closeAllowed = true), failedAgain)
        assertNull(NoticeUiState.Content(sampleNotice(), skipForce = false).afterRetryRequested())
        assertEquals(
            NoticeUiState.Content(sampleNotice(), skipForce = false),
            NoticeUiState.Content(sampleNotice(), skipForce = false).afterLoadFailed(),
        )
    }

    @Test
    fun contentStateKeepsSkipForceAndFullNotice() {
        val notice = sampleNotice()
        val state = NoticeUiState.Loading(closeAllowed = true).afterContentLoaded(notice, skipForce = true)
        assertEquals(NoticeUiState.Content(notice = notice, skipForce = true, cached = false), state)
    }

    @Test
    fun contentStateCarriesCachedFlagAndKeepsItAfterLateFailure() {
        val notice = sampleNotice()
        val state =
            NoticeUiState.Loading(closeAllowed = false).afterContentLoaded(
                notice = notice,
                skipForce = false,
                cached = true,
            )
        assertEquals(
            NoticeUiState.Content(notice = notice, skipForce = false, cached = true),
            state,
        )
        assertEquals(state, state.afterLoadFailed())
        assertNull(state.afterRetryRequested())
    }

    @Test
    fun retryCanLoadCachedContentAfterFailure() {
        val failed = NoticeUiState.Loading(closeAllowed = false).afterLoadFailed()
        assertEquals(NoticeUiState.Failure(closeAllowed = false), failed)
        val content =
            failed.afterRetryRequested()?.afterContentLoaded(
                notice = sampleNotice(),
                skipForce = false,
                cached = true,
            )
        assertEquals(
            NoticeUiState.Content(notice = sampleNotice(), skipForce = false, cached = true),
            content,
        )
    }

    @Test
    fun versionCheckAndWriteAreMonotonic() {
        assertTrue(shouldShowNotice(localVersion = 1, remoteVersion = 2))
        assertFalse(shouldShowNotice(localVersion = 2, remoteVersion = 2))
        assertFalse(shouldShowNotice(localVersion = 3, remoteVersion = 2))
        assertEquals(5L, monotonicNoticeVersion(localVersion = 5, remoteVersion = 2))
        assertEquals(5L, monotonicNoticeVersion(localVersion = 2, remoteVersion = 5))
        assertEquals(4L, monotonicNoticeVersion(localVersion = 4, remoteVersion = 4))
    }

    @Test
    fun manualReplaySkipsForceOnlyForReadPositiveVersion() {
        assertTrue(shouldSkipNoticeForce(localVersion = 2, remoteVersion = 2))
        assertTrue(shouldSkipNoticeForce(localVersion = 3, remoteVersion = 2))
        assertTrue(shouldSkipNoticeForce(localVersion = Long.MAX_VALUE, remoteVersion = 1))
        assertFalse(shouldSkipNoticeForce(localVersion = 1, remoteVersion = 2))
        assertFalse(shouldSkipNoticeForce(localVersion = 0, remoteVersion = 1))
        assertFalse(shouldSkipNoticeForce(localVersion = 0, remoteVersion = 2))
        assertFalse(shouldSkipNoticeForce(localVersion = -1, remoteVersion = 2))
        assertFalse(shouldSkipNoticeForce(localVersion = 0, remoteVersion = 0))
        assertFalse(shouldSkipNoticeForce(localVersion = 1, remoteVersion = 0))
        assertFalse(shouldSkipNoticeForce(localVersion = 1, remoteVersion = -1))
        assertFalse(shouldSkipNoticeForce(localVersion = -1, remoteVersion = -1))
        assertFalse(
            shouldSkipNoticeForce(localVersion = Long.MIN_VALUE, remoteVersion = Long.MIN_VALUE),
        )
    }

    private fun sampleNotice() =
        Notice(
            version = 2L,
            author = "编辑：测试",
            time = "2026-01-01",
            content = "第一行\n第二行",
            avatar = "https://example.test/avatar.png",
            forceSeconds = 3,
            buttonText = "确定",
        )
}
