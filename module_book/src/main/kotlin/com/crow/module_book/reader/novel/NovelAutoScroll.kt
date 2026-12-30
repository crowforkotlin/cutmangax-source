package com.crow.module_book.reader.novel

/** 自动滚动允许计入的单帧上限，避免卡顿或异常帧时间戳造成跳段。 */
internal const val NOVEL_AUTO_SCROLL_MAX_FRAME_DELTA_NANOS: Long = 50_000_000L

/** 自动滚动仍按低频上报阅读互动，避免逐帧刷新阅读时长与休息提醒。 */
internal const val NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS: Long = 15_000_000_000L

/** 三档速度按 dp/s 定义，像素步长再乘当前屏幕密度，保持不同设备观感一致。 */
internal enum class NovelAutoScrollSpeed(
    val dpPerSecond: Float,
) {
    SLOW(18f),
    NORMAL(28f),
    FAST(42f),
}

/** 屏幕密度合理上限，覆盖现有高密度屏并留余量；超出视为异常输入，避免位移被异常放大。 */
private const val NOVEL_AUTO_SCROLL_MAX_DENSITY: Float = 8f

/**
 * 把相邻两帧时间戳换算为受限帧差。
 *
 * 首帧、时间倒退或重复帧返回 0；异常大帧差压到上限，保持逐帧步长平滑。
 */
internal fun novelAutoScrollFrameDeltaNanos(
    previousFrameNanos: Long,
    frameNanos: Long,
): Long {
    if (previousFrameNanos <= 0L || frameNanos <= previousFrameNanos) return 0L
    return (frameNanos - previousFrameNanos).coerceAtMost(NOVEL_AUTO_SCROLL_MAX_FRAME_DELTA_NANOS)
}

/** 按实际帧差计算本帧位移；输入非法或超出既有档位与密度范围时返回 0，避免向列表提交无效滚动。 */
internal fun novelAutoScrollStepPx(
    frameDeltaNanos: Long,
    dpPerSecond: Float,
    density: Float,
): Float {
    if (frameDeltaNanos <= 0L || !dpPerSecond.isFinite() || !density.isFinite()) return 0f
    // 速度必须落在既有三档枚举范围内，拒绝异常倍率绕过档位约束。
    if (dpPerSecond < NovelAutoScrollSpeed.SLOW.dpPerSecond ||
        dpPerSecond > NovelAutoScrollSpeed.FAST.dpPerSecond
    ) {
        return 0f
    }
    if (density <= 0f || density > NOVEL_AUTO_SCROLL_MAX_DENSITY) return 0f
    val safeDelta = frameDeltaNanos.coerceAtMost(NOVEL_AUTO_SCROLL_MAX_FRAME_DELTA_NANOS)
    val stepPx =
        (dpPerSecond.toDouble() * density.toDouble() * safeDelta.toDouble() / 1_000_000_000.0).toFloat()
    return if (stepPx.isFinite() && stepPx > 0f) stepPx else 0f
}

/** 仅当本帧位移被列表消耗且前向仍可滚动时继续；到章末后由调用方停止。 */
internal fun shouldStopNovelAutoScrollAtEnd(
    consumedPx: Float,
    canScrollForward: Boolean,
): Boolean = consumedPx <= 0f && !canScrollForward

/**
 * 自动滚动的互动上报节流器。
 *
 * 首次有效移动先上报一次，之后只在累计达到间隔时放行，底层回调不参与每帧计算。
 */
internal class NovelAutoScrollInteractionGate(
    private val intervalNanos: Long = NOVEL_AUTO_SCROLL_INTERACTION_INTERVAL_NANOS,
) {
    private var lastReportNanos: Long? = null

    fun onEffectiveMovement(frameNanos: Long): Boolean {
        if (intervalNanos <= 0L) return false
        val last = lastReportNanos
        if (last != null && frameNanos - last < intervalNanos) return false
        lastReportNanos = frameNanos
        return true
    }
}

/** 只把真实消耗的滚动位移交给节流器，零位移或异常位移不延长阅读会话。 */
internal fun shouldNotifyNovelAutoScrollInteraction(
    consumedPx: Float,
    frameNanos: Long,
    gate: NovelAutoScrollInteractionGate,
): Boolean {
    if (!(consumedPx > 0f)) return false
    return gate.onEffectiveMovement(frameNanos)
}

/** 显式启动与停止闸门；默认未运行，暂停后必须再次显式启动才能获得新运行标识。 */
internal class NovelAutoScrollRunGate {
    private var generation = 0L
    private var currentRun: Long? = null

    fun start(): Long {
        val run = ++generation
        currentRun = run
        return run
    }

    fun stop() {
        currentRun = null
    }

    fun activeRun(): Long? = currentRun

    fun isRunning(): Boolean = currentRun != null

    fun isActive(run: Long): Boolean = currentRun == run
}

/** 正文落指时吞掉该次手势的点击语义，但不清除拖动事件；下一次非自动滚动落指自动复位。 */
internal class NovelAutoScrollTouchGate {
    private var suppressTap = false

    fun onBodyTouch(autoScrollWasRunning: Boolean) {
        suppressTap = autoScrollWasRunning
    }

    fun consumeSuppressedTap(): Boolean {
        if (!suppressTap) return false
        suppressTap = false
        return true
    }
}
