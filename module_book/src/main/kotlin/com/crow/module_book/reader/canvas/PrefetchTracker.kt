package com.crow.module_book.reader.canvas

internal const val LOW_RAM_PREFETCH_CAP = 2

// 400ms 内连续两次同向单步才视为稳定快翻，避免单次翻页或暂停恢复时误放大窗口。
private const val FAST_FLIP_INTERVAL_NANOS = 400_000_000L
private const val FAST_FLIP_STREAK = 2
internal const val ADJACENT_PRELOAD_SCREEN_LIMIT = 3
private const val ADJACENT_BOUNDARY_MAX_STEPS = 16
private const val PREFETCH_SKIP_MAX_STEPS = 16

private val EMPTY_PREFETCH_PLAN = ComicPrefetchPlan(isForward = true, ahead = 0, behind = 0)

/**
 * 一次中心页变化对应的预取窗口；ahead 沿阅读方向，behind 为反向补位。
 * 窗口总页数受网络上限约束，避免双页条目把最终远程 URL 数放大。
 */
internal data class ComicPrefetchPlan(
    val isForward: Boolean,
    val ahead: Int,
    val behind: Int,
) {
    val total: Int
        get() = ahead + behind

    val isEmpty: Boolean
        get() = ahead <= 0 && behind <= 0
}

/**
 * 条漫与分页共用的轻量预取策略。
 * 只在中心页变化时读取单调时钟：连续同向正常翻页优先当前方向，稳定快翻把反向补位让给前方，
 * 突跳或反向立即缩窗；重复采样同一中心页不会推进时间基准，恢复后也不会误判为快翻。
 */
internal class ComicAdaptivePrefetchPolicy(
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private var lastCenterIndex = Int.MIN_VALUE
    private var lastSampleNanos = 0L
    private var lastDirectionForward = true
    private var rapidStreak = 0

    fun reset() {
        resetForListRestart()
        lastDirectionForward = true
    }

    /** 列表追加或前插后只重置中心页与快翻采样，保留最近阅读方向供跨列表预热。 */
    fun resetForListRestart() {
        lastCenterIndex = Int.MIN_VALUE
        lastSampleNanos = 0L
        rapidStreak = 0
    }

    val recentDirectionForward: Boolean
        get() = lastDirectionForward

    fun onCenterChanged(
        totalItems: Int,
        currentIndex: Int,
        limit: Int,
        isForward: Boolean,
        lowMemory: Boolean,
    ): ComicPrefetchPlan {
        if (limit <= 0 || totalItems <= 0 || currentIndex !in 0 until totalItems) {
            reset()
            return EMPTY_PREFETCH_PLAN
        }
        if (currentIndex == lastCenterIndex) return EMPTY_PREFETCH_PLAN

        val now = nanoTime()
        val firstSample = lastCenterIndex == Int.MIN_VALUE
        val delta = if (firstSample) 0 else currentIndex - lastCenterIndex
        val elapsed = if (firstSample) Long.MAX_VALUE else now - lastSampleNanos
        val directionForward = if (firstSample) isForward else delta > 0
        val jumped = !firstSample && (delta > 1 || delta < -1)
        val reversed = !firstSample && directionForward != lastDirectionForward
        val continuous = !firstSample && !jumped && !reversed && (delta == 1 || delta == -1)
        val rapid = continuous && elapsed in 0..FAST_FLIP_INTERVAL_NANOS
        rapidStreak = if (rapid) rapidStreak + 1 else 0

        lastCenterIndex = currentIndex
        lastSampleNanos = now
        lastDirectionForward = directionForward

        val budget = if (lowMemory) minOf(limit, LOW_RAM_PREFETCH_CAP) else limit
        val shrink = jumped || reversed
        val fast = !shrink && !lowMemory && rapidStreak >= FAST_FLIP_STREAK
        // 常态保留一页反向补位；快翻时把该名额让给前方，总预算始终不超过网络上限。
        return when {
            shrink -> ComicPrefetchPlan(isForward = directionForward, ahead = 1, behind = 0)
            fast -> ComicPrefetchPlan(isForward = directionForward, ahead = budget, behind = 0)
            else ->
                ComicPrefetchPlan(
                    isForward = directionForward,
                    ahead = if (budget > 1) budget - 1 else 1,
                    behind = if (budget > 1) 1 else 0,
                )
        }
    }
}

/** 仅生成有界候选下标，不遍历整个列表；顺序与原有方向优先策略一致。 */
internal fun resolveComicPrefetchCandidates(
    totalItems: Int,
    currentIndex: Int,
    plan: ComicPrefetchPlan,
): List<Int> {
    if (totalItems <= 0 || currentIndex !in 0 until totalItems || plan.isEmpty) return emptyList()
    val capacity = minOf(totalItems, plan.ahead.coerceAtLeast(0) + plan.behind.coerceAtLeast(0))
    val out = ArrayList<Int>(capacity)
    if (plan.isForward) {
        val end = (currentIndex + plan.ahead).coerceAtMost(totalItems - 1)
        for (idx in (currentIndex + 1)..end) out.add(idx)
        val start = (currentIndex - plan.behind).coerceAtLeast(0)
        for (idx in (currentIndex - 1) downTo start) out.add(idx)
    } else {
        val start = (currentIndex - plan.ahead).coerceAtLeast(0)
        for (idx in (currentIndex - 1) downTo start) out.add(idx)
        val end = (currentIndex + plan.behind).coerceAtMost(totalItems - 1)
        for (idx in (currentIndex + 1)..end) out.add(idx)
    }
    return out
}

internal fun isReadingComicItem(item: ComicCanvasItem): Boolean = item is ComicCanvasItem.SinglePage || item is ComicCanvasItem.DoubleSpread

/**
 * 沿阅读方向检查离已加载列表外端剩余的真实阅读屏数是否不超过阈值。
 * 横幅与过渡条目不计数，扫描步数受限，避免长列表或高频滚动帧产生额外开销。
 */
internal fun isNearComicListEdge(
    items: List<ComicCanvasItem>,
    anchorIndex: Int,
    isForward: Boolean,
    threshold: Int = ADJACENT_PRELOAD_SCREEN_LIMIT,
    maxSteps: Int = ADJACENT_BOUNDARY_MAX_STEPS,
): Boolean {
    if (items.isEmpty() || threshold < 0 || maxSteps <= 0 || anchorIndex !in items.indices) return false
    val step = if (isForward) 1 else -1
    var index = anchorIndex
    var screens = 0
    var steps = 0
    while (index in items.indices && steps < maxSteps) {
        if (isReadingComicItem(items[index])) {
            screens++
            if (screens > threshold) return false
        }
        val atOuterEdge = if (isForward) index == items.lastIndex else index == 0
        if (atOuterEdge) return true
        index += step
        steps++
    }
    return false
}

/**
 * 两种画布共用的相邻章节边界判断状态。
 * 列表变化后的首次采样只建立基线；前插校正或位置恢复期间仅更新基线，避免把校正滚动误判为真实换页。
 * 首次进入的短章节在恢复完成后允许一次向前预取，后续列表变化会取消该资格，避免追加、前插或失败重建触发连锁。
 */
internal class AdjacentBoundaryTracker {
    private var initialized = false
    private var awaitingBaseline = true
    private var baselineOnly = false
    private var lastAnchorKey: String? = null
    private var lastIndex = -1
    private var initialForwardPending = true

    val needsBaseline: Boolean
        get() = awaitingBaseline

    val isBaselineOnly: Boolean
        get() = baselineOnly

    val hasPendingInitialForward: Boolean
        get() = initialForwardPending

    /** 列表或预取配置重启时调用；返回是否为首次进入。 */
    fun onListRestart(): Boolean {
        val firstEntry = !initialized
        awaitingBaseline = true
        baselineOnly = !firstEntry
        if (!firstEntry) initialForwardPending = false
        return firstEntry
    }

    /** 位置恢复尚未落定时只更新基线，避免恢复滚动被当成真实翻页。 */
    fun holdBaseline() {
        baselineOnly = true
    }

    /** 位置恢复或前插校正结束后恢复真实换页判断。 */
    fun releaseBaseline() {
        baselineOnly = false
    }

    /**
     * 记录一次锚点采样并返回需要通知的边界方向，null 表示仅建基线或无需触发。
     * 基线或校正阶段只更新记录；锚点键未变化时直接返回，调用方无需逐帧判断。
     */
    fun onAnchorSample(
        anchorKey: String?,
        index: Int,
        movedForward: Boolean,
        nearEdge: (isForward: Boolean) -> Boolean,
    ): Boolean? {
        if (awaitingBaseline) {
            awaitingBaseline = false
            lastAnchorKey = anchorKey
            lastIndex = index
            initialized = true
            return null
        }
        if (baselineOnly) {
            lastAnchorKey = anchorKey
            lastIndex = index
            return null
        }
        val previousIndex = lastIndex
        val keyChanged = anchorKey != lastAnchorKey
        lastAnchorKey = anchorKey
        lastIndex = index
        if (keyChanged) initialForwardPending = false
        if (anchorKey == null || !keyChanged) return null
        val forward =
            when {
                previousIndex == -1 -> movedForward
                index != previousIndex -> index > previousIndex
                else -> movedForward
            }
        return if (nearEdge(forward)) forward else null
    }

    /** 首次进入的短章节在恢复完成后最多向前预取一次；列表变化后资格已取消，不会再次触发。 */
    fun consumeInitialForward(nearForwardEdge: Boolean): Boolean {
        if (!initialForwardPending) return false
        initialForwardPending = false
        return nearForwardEdge
    }
}

private fun hasComicPrefetchUrls(item: ComicCanvasItem): Boolean =
    when (item) {
        is ComicCanvasItem.SinglePage -> true
        is ComicCanvasItem.DoubleSpread -> item.pages.isNotEmpty()
        else -> false
    }

private fun comicPrefetchRawUrls(item: ComicCanvasItem): List<String> =
    when (item) {
        is ComicCanvasItem.SinglePage -> listOf(item.content.mImageUrl)
        is ComicCanvasItem.DoubleSpread -> item.pages.map { it.mImageUrl }
        else -> emptyList()
    }

/**
 * 复用现有预取窗口按方向收集图片地址：跳过横幅、过渡等非图片条目时限制步数，
 * 边缘优先把相邻章节的入口图纳入同一预算；候选顺序与旧实现一致，去重和限额复用 [collectComicPrefetchUrls]。
 */
internal fun collectComicPrefetchWindowUrls(
    items: List<ComicCanvasItem>,
    currentIndex: Int,
    plan: ComicPrefetchPlan,
    limit: Int,
    normalize: (String) -> String,
): Set<String> {
    if (limit <= 0 || plan.isEmpty || items.isEmpty() || currentIndex !in items.indices) return emptySet()
    val candidates = ArrayList<Int>(minOf(PREFETCH_SKIP_MAX_STEPS * 2, items.size))

    fun collectDirection(
        step: Int,
        maxScreens: Int,
    ) {
        if (maxScreens <= 0) return
        var index = currentIndex + step
        var steps = 0
        var screens = 0
        while (index in items.indices && steps < PREFETCH_SKIP_MAX_STEPS && screens < maxScreens) {
            val item = items[index]
            if (hasComicPrefetchUrls(item)) {
                screens++
                candidates.add(index)
            }
            index += step
            steps++
        }
    }
    if (plan.isForward) {
        collectDirection(1, plan.ahead)
        collectDirection(-1, plan.behind)
    } else {
        collectDirection(-1, plan.ahead)
        collectDirection(1, plan.behind)
    }
    return collectComicPrefetchUrls(
        candidates = candidates,
        limit = limit,
        rawUrlsAt = { idx -> comicPrefetchRawUrls(items[idx]) },
        normalize = normalize,
    )
}

/**
 * 按候选顺序收集最终去重远程 URL：跳过本地文件、空白和过渡条目，达到上限立即停止。
 * 归一化在收集时执行，避免先扫描整表再裁剪造成额外分配和网络请求。
 */
internal fun collectComicPrefetchUrls(
    candidates: List<Int>,
    limit: Int,
    rawUrlsAt: (Int) -> List<String>,
    normalize: (String) -> String,
): Set<String> {
    if (limit <= 0 || candidates.isEmpty()) return emptySet()
    val unique = LinkedHashSet<String>(minOf(limit, 8))
    for (idx in candidates) {
        if (unique.size >= limit) break
        for (rawUrl in rawUrlsAt(idx)) {
            if (rawUrl.isBlank() || isLocalComicImagePath(rawUrl)) continue
            val resolved = normalize(rawUrl)
            if (resolved.isBlank()) continue
            unique.add(resolved)
            if (unique.size >= limit) break
        }
    }
    return if (unique.isEmpty()) emptySet() else unique
}

/** 每个请求独立占位，URL 相同的旧回调不能移除新请求。取消可能同步回调，始终在锁外执行。 */
internal class PrefetchTracker<T : Any>(
    private val historyLimit: Int,
    private val cancel: (T) -> Unit,
) {
    private class Entry<T>(
        val ticket: Any,
        var handle: T? = null,
    )

    private val active = mutableMapOf<String, Entry<T>>()
    private val completed = LinkedHashSet<String>()

    fun reserveWindow(urls: Set<String>): Map<String, Any> {
        val obsolete = mutableListOf<T>()
        val pending = linkedMapOf<String, Any>()
        synchronized(this) {
            val iterator = active.iterator()
            while (iterator.hasNext()) {
                val (url, entry) = iterator.next()
                if (url !in urls) {
                    iterator.remove()
                    entry.handle?.let(obsolete::add)
                }
            }
            for (url in urls) {
                if (url in active || url in completed) continue
                val ticket = Any()
                active[url] = Entry(ticket)
                pending[url] = ticket
            }
        }
        obsolete.forEach(cancel)
        return pending
    }

    fun register(
        url: String,
        ticket: Any,
        handle: T,
    ) {
        synchronized(this) {
            val current = active[url]
            if (current != null && current.ticket === ticket) {
                current.handle = handle
                return
            }
        }
        cancel(handle)
    }

    @Synchronized
    fun onFinished(
        url: String,
        ticket: Any,
        succeeded: Boolean,
    ) {
        if (active[url]?.ticket !== ticket) return
        active.remove(url)
        if (succeeded) {
            completed.add(url)
            if (completed.size > historyLimit) completed.remove(completed.first())
        }
    }

    fun clearAll() {
        val obsolete =
            synchronized(this) {
                val handles = active.values.mapNotNull { it.handle }
                active.clear()
                completed.clear()
                handles
            }
        obsolete.forEach(cancel)
    }
}
