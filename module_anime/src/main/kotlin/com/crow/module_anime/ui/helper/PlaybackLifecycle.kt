package com.crow.module_anime.ui.helper

/** 前后台切换只恢复原有播放意图，缓冲期间也以 playWhenReady 为准。 */
internal class PlaybackLifecycle {
    var isForeground = false
        private set
    var destroyed = false
        private set
    var bound = false
        private set
    val acceptsResult: Boolean get() = !destroyed && !bound
    var shouldPlay = true
        private set

    fun bind(): Boolean {
        if (!acceptsResult) return false
        bound = true
        return true
    }

    fun restore(playWhenReady: Boolean) {
        shouldPlay = playWhenReady
    }

    fun foreground() {
        if (!destroyed) isForeground = true
    }

    fun background(
        playWhenReady: Boolean?,
        ended: Boolean,
    ) {
        if (destroyed) return
        shouldPlay = playIntent(playWhenReady, ended)
        isForeground = false
    }

    fun playIntent(
        playWhenReady: Boolean?,
        ended: Boolean,
    ): Boolean = if (isForeground && playWhenReady != null) playWhenReady && !ended else shouldPlay

    fun destroy() {
        destroyed = true
        isForeground = false
        shouldPlay = false
    }
}

/** 缺少可用网络地址时不能创建媒体源。 */
internal fun isPlaybackUrl(value: String): Boolean =
    try {
        val uri = java.net.URI.create(value)
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    } catch (_: IllegalArgumentException) {
        false
    }

/** 重建前的请求可能在新页面开始观察后才完成。 */
internal fun matchesPlaybackRequest(
    current: Any?,
    result: Any?,
): Boolean = current != null && current === result
