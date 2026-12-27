package com.crow.base.tools.extensions

/**
 * Toast 展示去重纯策略。
 * 只保存最近一次放行内容的有限长度指纹和放行时间，状态为 O(1)；
 * 同一内容在固定窗口内只放行一次，重复调用不会刷新窗口起点，避免无限续期。
 */
class ToastDedupPolicy(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxKeyLength: Int = MAX_KEY_LENGTH,
) {
    init {
        require(windowMs > 0) { "windowMs must be positive" }
        require(maxKeyLength > 0) { "maxKeyLength must be positive" }
    }

    private var lastKey: String? = null
    private var lastAcceptedAtMs: Long? = null

    fun shouldShow(
        message: CharSequence,
        nowMs: Long,
    ): Boolean {
        if (message.isBlank()) return false
        val key = boundedKey(message)
        val previousAt = lastAcceptedAtMs
        if (key == lastKey && previousAt != null && nowMs >= previousAt && nowMs - previousAt < windowMs) {
            return false
        }
        lastKey = key
        lastAcceptedAtMs = nowMs
        return true
    }

    fun reset() {
        lastKey = null
        lastAcceptedAtMs = null
    }

    private fun boundedKey(message: CharSequence): String {
        val text = message.toString()
        if (text.length <= maxKeyLength) return text
        val prefix = text.substring(0, maxKeyLength)
        return "$prefix#${text.length}#${text.hashCode()}"
    }

    companion object {
        const val DEFAULT_WINDOW_MS: Long = 1_500L
        const val MAX_KEY_LENGTH: Int = 256
    }
}
