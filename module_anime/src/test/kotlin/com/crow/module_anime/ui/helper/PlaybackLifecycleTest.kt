package com.crow.module_anime.ui.helper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLifecycleTest {
    @Test
    fun initialAndLateMediaWaitForForeground() {
        val state = PlaybackLifecycle()
        assertFalse(state.isForeground)
        state.background(playWhenReady = null, ended = false)
        assertFalse(state.isForeground)
        state.foreground()
        assertTrue(state.isForeground)
        assertTrue(state.shouldPlay)
    }

    @Test
    fun bufferingIntentResumesButManualPauseAndEndDoNot() {
        val state = PlaybackLifecycle()
        state.foreground()
        state.background(playWhenReady = true, ended = false)
        state.foreground()
        assertTrue(state.shouldPlay)
        state.background(playWhenReady = false, ended = false)
        state.foreground()
        assertFalse(state.shouldPlay)
        state.background(playWhenReady = true, ended = true)
        state.foreground()
        assertFalse(state.shouldPlay)
    }

    @Test
    fun recreationPreservesIntentAndDestroyCannotResume() {
        val state = PlaybackLifecycle()
        state.restore(false)
        state.foreground()
        assertFalse(state.playIntent(playWhenReady = false, ended = false))
        state.background(playWhenReady = false, ended = false)
        assertFalse(state.playIntent(playWhenReady = false, ended = false))
        state.destroy()
        state.foreground()
        assertFalse(state.isForeground)
        assertFalse(state.shouldPlay)
        assertTrue(state.destroyed)
    }

    @Test
    fun savingAfterBackgroundKeepsPriorIntent() {
        val state = PlaybackLifecycle()
        state.foreground()
        state.background(playWhenReady = true, ended = false)
        assertTrue(state.playIntent(playWhenReady = false, ended = false))
        state.restore(true)
        state.foreground()
        assertTrue(state.shouldPlay)
    }

    @Test
    fun bindsOnceAndRejectsLateResultsAfterDestroy() {
        val state = PlaybackLifecycle()
        assertTrue(state.acceptsResult)
        assertTrue(state.bind())
        assertFalse(state.acceptsResult)
        assertFalse(state.bind())
        state.destroy()
        assertFalse(state.bind())
        val destroyed = PlaybackLifecycle()
        destroyed.destroy()
        assertFalse(destroyed.acceptsResult)
    }

    @Test
    fun rejectsMissingOrMalformedMediaAddresses() {
        assertTrue(isPlaybackUrl("https://example.org/video.m3u8"))
        assertTrue(isPlaybackUrl("http://example.org/video"))
        assertFalse(isPlaybackUrl(""))
        assertFalse(isPlaybackUrl("not a url"))
        assertFalse(isPlaybackUrl("file:///video"))
    }

    @Test
    fun ignoresResultsFromPreviousActivityRequests() {
        val old = Any()
        val current = Any()
        assertTrue(matchesPlaybackRequest(current, current))
        assertFalse(matchesPlaybackRequest(current, old))
        assertFalse(matchesPlaybackRequest(null, null))
    }
}
