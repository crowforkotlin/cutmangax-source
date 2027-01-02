package com.crow.module_book.reader.novel

/** 本卷相邻章是否存在，与相邻章的分页是否已经完成分别判断。 */
internal data class NovelPagingNeighbors(
    val hasPrevChapter: Boolean,
    val hasNextChapter: Boolean,
)

internal fun novelPagingNeighbors(
    chapterIndex: Int,
    chapterCount: Int,
): NovelPagingNeighbors {
    val valid = chapterIndex in 0 until chapterCount
    return NovelPagingNeighbors(
        hasPrevChapter = valid && chapterIndex > 0,
        hasNextChapter = valid && chapterIndex < chapterCount - 1,
    )
}

/** 一页的稳定标识：窗口滚动后原始下标会变，但章节与章内页号不变。 */
data class NovelPageKey(
    val chapterIndex: Int,
    val pageIndex: Int,
)

/** 把章节号与章内页号打包为 Android 可保存的稳定 Long：高 32 位章节、低 32 位页号。 */
fun packNovelPageKey(
    chapterIndex: Int,
    pageIndex: Int,
): Long = (chapterIndex.toLong() shl 32) or (pageIndex.toLong() and 0xffffffffL)

/** 逐页窗口中的一页：带章节与章内页号，供连续翻页与跨章回调使用。 */
data class NovelWindowEntry(
    val chapterIndex: Int,
    val pageIndex: Int,
    val pageCount: Int,
    val page: NovelPage,
    /** 相邻章页为 true，当前窗口中心章正文页为 false。 */
    val isBoundary: Boolean,
) {
    val key: NovelPageKey
        get() = NovelPageKey(chapterIndex, pageIndex)

    /** Android 可保存的稳定 Long 标识，供 Pager key 使用。 */
    val stableKey: Long
        get() = packNovelPageKey(chapterIndex, pageIndex)
}

/**
 * 三章滚动窗口：[上一章全部页] + [当前章全部页] + [下一章全部页]。
 *
 * 不再按固定页数截断相邻章：已经分页好的相邻章列表按引用直接纳入，所有映射都是 O(1)
 * 区间下标计算，不复制页面。窗口始终只保留三章，连续翻页跨入相邻章时由界面层在停稳前
 * 以可见章为中心滚动窗口，避免窗口随阅读进度无限增长。
 *
 * 跨过章界停稳后，Activity 会提交新的当前章；窗口与 Pager 按打包后的稳定 Long key
 * 保持用户正在看的那一页内容不变。
 */
data class NovelPagingWindow(
    val chapterIndex: Int,
    val currentPages: List<NovelPage>,
    val prevPages: List<NovelPage>,
    val nextPages: List<NovelPage>,
) {
    /** 上一章实际纳入窗口的页数：已分页的上一章全部页。 */
    val prevRunwayCount: Int =
        if (currentPages.isEmpty()) 0 else prevPages.size

    /** 下一章实际纳入窗口的页数：已分页的下一章全部页。 */
    val nextRunwayCount: Int =
        if (currentPages.isEmpty()) 0 else nextPages.size

    val hasPrevSlot: Boolean = prevRunwayCount > 0
    val hasNextSlot: Boolean = nextRunwayCount > 0
    val currentStartIndex: Int = prevRunwayCount
    val currentEndIndex: Int =
        if (currentPages.isEmpty()) -1 else currentStartIndex + currentPages.lastIndex
    val nextSlotIndex: Int =
        if (hasNextSlot) currentStartIndex + currentPages.size else -1
    val pageCount: Int = prevRunwayCount + currentPages.size + nextRunwayCount

    // 映射按区间下标 O(1) 计算；仅测试或兼容调用读取 entries 时按需构建。
    val entries: List<NovelWindowEntry> by lazy(LazyThreadSafetyMode.NONE) {
        if (currentPages.isEmpty()) {
            emptyList()
        } else {
            List(pageCount) { rawIndex -> requireNotNull(entryAt(rawIndex)) }
        }
    }

    /** 当前章某一页在 Pager 里的原始下标。 */
    fun rawIndexForCurrentPage(pageIndex: Int): Int {
        if (currentPages.isEmpty()) return -1
        return currentStartIndex + pageIndex.coerceIn(0, currentPages.lastIndex)
    }

    /** 任意章节/页号在窗口里的原始下标；不在窗口内返回 null。 */
    fun rawIndexFor(
        targetChapter: Int,
        targetPage: Int,
    ): Int? {
        if (currentPages.isEmpty()) return null
        return when (targetChapter) {
            this.chapterIndex -> {
                if (targetPage !in currentPages.indices) return null
                rawIndexForCurrentPage(targetPage)
            }
            this.chapterIndex - 1 -> {
                if (targetPage !in 0 until prevRunwayCount) return null
                targetPage
            }
            this.chapterIndex + 1 -> {
                if (targetPage !in 0 until nextRunwayCount) return null
                nextSlotIndex + targetPage
            }
            else -> null
        }
    }

    fun rawIndexFor(key: NovelPageKey): Int? = rawIndexFor(key.chapterIndex, key.pageIndex)

    /** 按下标 O(1) 取窗口条目，不扫描列表。 */
    fun entryAt(rawIndex: Int): NovelWindowEntry? {
        if (currentPages.isEmpty() || rawIndex !in 0 until pageCount) return null
        return when {
            rawIndex < currentStartIndex -> {
                NovelWindowEntry(
                    chapterIndex = chapterIndex - 1,
                    pageIndex = rawIndex,
                    pageCount = prevPages.size,
                    page = prevPages[rawIndex],
                    isBoundary = true,
                )
            }
            rawIndex <= currentEndIndex -> {
                val pageIndex = rawIndex - currentStartIndex
                NovelWindowEntry(
                    chapterIndex = chapterIndex,
                    pageIndex = pageIndex,
                    pageCount = currentPages.size,
                    page = currentPages[pageIndex],
                    isBoundary = false,
                )
            }
            else -> {
                val pageIndex = rawIndex - nextSlotIndex
                NovelWindowEntry(
                    chapterIndex = chapterIndex + 1,
                    pageIndex = pageIndex,
                    pageCount = nextPages.size,
                    page = nextPages[pageIndex],
                    isBoundary = true,
                )
            }
        }
    }

    /** 按下标 O(1) 取章节与页号，避免为取 key 构造完整条目。 */
    private fun packedKeyAt(rawIndex: Int): Long? {
        if (currentPages.isEmpty() || rawIndex !in 0 until pageCount) return null
        val chapter: Int
        val pageIndex: Int
        when {
            rawIndex < currentStartIndex -> {
                chapter = chapterIndex - 1
                pageIndex = rawIndex
            }
            rawIndex <= currentEndIndex -> {
                chapter = chapterIndex
                pageIndex = rawIndex - currentStartIndex
            }
            else -> {
                chapter = chapterIndex + 1
                pageIndex = rawIndex - nextSlotIndex
            }
        }
        return packNovelPageKey(chapter, pageIndex)
    }

    fun keyAt(rawIndex: Int): NovelPageKey? {
        val packed = packedKeyAt(rawIndex) ?: return null
        return NovelPageKey(
            chapterIndex = (packed ushr 32).toInt(),
            pageIndex = packed.toInt(),
        )
    }

    /** 当前下标对应的 Android 可保存 Long 稳定标识；越界返回 null。 */
    fun stableKeyAt(rawIndex: Int): Long? = packedKeyAt(rawIndex)

    fun isBoundaryIndex(rawIndex: Int): Boolean =
        rawIndex in 0 until prevRunwayCount ||
            (hasNextSlot && rawIndex >= nextSlotIndex && rawIndex < pageCount)

    /** 从指定页沿方向走一页；目标仍在窗口内时返回其稳定标识，否则返回 null。 */
    fun steppedKey(
        from: NovelPageKey,
        direction: Int,
    ): NovelPageKey? {
        if (direction != 1 && direction != -1) return null
        val raw = rawIndexFor(from) ?: return null
        val targetRaw = raw + direction
        if (targetRaw !in 0 until pageCount) return null
        return keyAt(targetRaw)
    }

    /** 指定页是否已经在窗口对应方向的边缘。 */
    fun isOuterEdge(
        from: NovelPageKey,
        direction: Int,
    ): Boolean {
        val raw = rawIndexFor(from) ?: return false
        return if (direction < 0) raw == 0 else raw == pageCount - 1
    }
}

/** 构建三章滚动窗口；当前章为空时返回空窗口，界面层继续显示测量探针。 */
fun buildNovelPagingWindow(
    chapterIndex: Int,
    currentPages: List<NovelPage>,
    prevPages: List<NovelPage>,
    nextPages: List<NovelPage>,
): NovelPagingWindow =
    NovelPagingWindow(
        chapterIndex = chapterIndex,
        currentPages = currentPages,
        prevPages = prevPages,
        nextPages = nextPages,
    )

/**
 * 以可见章节为中心滚动三章窗口：直接复用已经分页好的列表引用，不复制页面，也不在
 * 主线程执行分页。目标章尚未完成预分页（空列表）时保持原窗口，等待后台结果。
 */
fun NovelPagingWindow.rolledTo(
    targetChapter: Int,
    pagesFor: (Int) -> List<NovelPage>,
): NovelPagingWindow {
    if (targetChapter == chapterIndex) return this
    val center = pagesFor(targetChapter)
    if (center.isEmpty()) return this
    return NovelPagingWindow(
        chapterIndex = targetChapter,
        currentPages = center,
        prevPages = pagesFor(targetChapter - 1),
        nextPages = pagesFor(targetChapter + 1),
    )
}

/** 快速翻页的累计结果：目标页、超出窗口的待翻页净步数、以及真正到头时交给 Activity 的方向。 */
data class NovelTurnDecision(
    val target: NovelPageKey?,
    val overflow: Int = 0,
    val chapterDelta: Int = 0,
)

/**
 * 纯 Kotlin 的翻页目标规划器。
 *
 * 连续点击或音量键在动画进行中继续到来时，目标页以稳定标识累计；反向请求会从累计目标
 * 上回退，而不是从尚未落位的 Pager 当前页重新计算。窗口已包含相邻章全部页，只有目标
 * 到达窗口边缘且相邻章尚未预分页完成时才把净方向暂存在 overflow，等窗口补齐或滚动后
 * 由 [resume] 继续消费。
 */
object NovelPagingTurnPlanner {
    fun request(
        window: NovelPagingWindow,
        settled: NovelPageKey,
        currentTarget: NovelPageKey?,
        currentOverflow: Int,
        direction: Int,
        hasPrevChapter: Boolean,
        hasNextChapter: Boolean,
        hasAdjacentVolume: Boolean = false,
    ): NovelTurnDecision {
        if (direction != 1 && direction != -1) {
            return NovelTurnDecision(currentTarget, currentOverflow)
        }
        val base = currentTarget ?: settled
        if (currentOverflow != 0) {
            return NovelTurnDecision(base, currentOverflow + direction)
        }
        val next = window.steppedKey(base, direction)
        if (next != null) {
            return NovelTurnDecision(next, 0)
        }
        val adjacentExists = if (direction > 0) hasNextChapter else hasPrevChapter
        val movingToEdge = hasAdjacentVolume && currentTarget != null && currentTarget != settled
        if ((adjacentExists || movingToEdge) && window.isOuterEdge(base, direction)) {
            // 相邻章尚未排好，或连续翻页还没到达卷界。等窗口补齐或边缘页落定后继续。
            return NovelTurnDecision(base, direction)
        }
        return NovelTurnDecision(currentTarget, currentOverflow, chapterDelta = direction)
    }

    /** 窗口滚动或预分页补齐后，继续消化 overflow 里暂存的翻页方向。 */
    fun resume(
        window: NovelPagingWindow,
        settled: NovelPageKey,
        currentOverflow: Int,
        hasPrevChapter: Boolean,
        hasNextChapter: Boolean,
    ): NovelTurnDecision {
        if (currentOverflow == 0) return NovelTurnDecision(null, 0)
        val direction = if (currentOverflow > 0) 1 else -1
        val next = window.steppedKey(settled, direction)
        if (next != null) {
            return NovelTurnDecision(next, currentOverflow - direction)
        }
        val adjacentExists = if (direction > 0) hasNextChapter else hasPrevChapter
        if (adjacentExists && window.isOuterEdge(settled, direction)) {
            return NovelTurnDecision(null, currentOverflow)
        }
        return NovelTurnDecision(null, 0, chapterDelta = direction)
    }
}
