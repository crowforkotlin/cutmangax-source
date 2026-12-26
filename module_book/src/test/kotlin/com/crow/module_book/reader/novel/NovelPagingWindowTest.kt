package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelPagingWindowTest {
    private fun pages(count: Int): List<NovelPage> =
        List(count) { index ->
            NovelPage(
                columns = emptyList(),
                start = NovelPageStart(paragraphIndex = 0, charOffset = index),
            )
        }

    private fun providerOf(vararg chapters: Pair<Int, List<NovelPage>>): (Int) -> List<NovelPage> {
        val map = chapters.toMap()
        return { chapter -> map[chapter] ?: emptyList() }
    }

    /** 模拟可见页跨入相邻章后、停稳前滚动三章窗口。 */
    private fun rollToVisible(
        window: NovelPagingWindow,
        visible: NovelPageKey,
        pagesFor: (Int) -> List<NovelPage>,
    ): NovelPagingWindow =
        if (visible.chapterIndex == window.chapterIndex) {
            window
        } else {
            window.rolledTo(visible.chapterIndex, pagesFor)
        }

    @Test
    fun windowIncludesAllPaginatedNeighborPagesWithoutRunwayCap() {
        val ch1 = pages(10)
        val ch2 = pages(12)
        val ch3 = pages(11)
        val ch4 = pages(8)

        val window = buildNovelPagingWindow(3, ch3, ch2, ch4)

        // 相邻章全部页直接纳入：第 2 章 12 页 + 第 3 章 11 页 + 第 4 章 8 页
        assertEquals(12, window.prevRunwayCount)
        assertEquals(8, window.nextRunwayCount)
        assertEquals(31, window.pageCount)
        assertEquals(12, window.currentStartIndex)
        assertEquals(22, window.currentEndIndex)
        assertEquals(23, window.nextSlotIndex)
        assertTrue(window.hasPrevSlot)
        assertTrue(window.hasNextSlot)

        assertEquals(12, window.rawIndexForCurrentPage(0))
        assertEquals(22, window.rawIndexForCurrentPage(10))
        assertEquals(12, window.rawIndexFor(3, 0))
        assertEquals(0, window.rawIndexFor(2, 0))
        assertEquals(11, window.rawIndexFor(2, 11))
        assertEquals(23, window.rawIndexFor(4, 0))
        assertEquals(30, window.rawIndexFor(4, 7))
        assertNull(window.rawIndexFor(2, 12))
        assertNull(window.rawIndexFor(4, 8))
        assertNull(window.rawIndexFor(5, 0))

        val prevFirst = window.entryAt(0)!!
        assertEquals(2, prevFirst.chapterIndex)
        assertEquals(0, prevFirst.pageIndex)
        assertEquals(12, prevFirst.pageCount)
        assertTrue(prevFirst.isBoundary)
        val prevLast = window.entryAt(11)!!
        assertEquals(2, prevLast.chapterIndex)
        assertEquals(11, prevLast.pageIndex)
        assertTrue(prevLast.isBoundary)
        val currentFirst = window.entryAt(12)!!
        assertEquals(3, currentFirst.chapterIndex)
        assertEquals(0, currentFirst.pageIndex)
        assertFalse(currentFirst.isBoundary)
        val nextLast = window.entryAt(30)!!
        assertEquals(4, nextLast.chapterIndex)
        assertEquals(7, nextLast.pageIndex)
        assertEquals(8, nextLast.pageCount)
        assertTrue(nextLast.isBoundary)

        assertTrue(window.isBoundaryIndex(0))
        assertTrue(window.isBoundaryIndex(11))
        assertFalse(window.isBoundaryIndex(12))
        assertFalse(window.isBoundaryIndex(22))
        assertTrue(window.isBoundaryIndex(23))
        assertTrue(window.isBoundaryIndex(30))
        assertFalse(window.isBoundaryIndex(-1))
        assertFalse(window.isBoundaryIndex(31))

        assertEquals(
            window.pageCount,
            window.entries
                .map { it.key }
                .toSet()
                .size,
        )
        window.entries.forEachIndexed { raw, entry ->
            assertEquals(raw, window.rawIndexFor(entry.key))
            assertEquals(entry, window.entryAt(raw))
            assertEquals(entry.key, window.keyAt(raw))
        }
    }

    @Test
    fun stablePackedLongKeysAndDirectIndicesSurviveRolling() {
        val ch1 = pages(10)
        val ch2 = pages(12)
        val ch3 = pages(11)
        val ch4 = pages(8)
        val provider = providerOf(1 to ch1, 2 to ch2, 3 to ch3, 4 to ch4)
        val w3 = buildNovelPagingWindow(3, ch3, ch2, ch4)

        val keys =
            (0 until w3.pageCount).map { raw ->
                val key = w3.stableKeyAt(raw)
                assertTrue(key != null)
                val nonNullKey = key!!
                val entry = w3.entryAt(raw)!!
                assertEquals(entry.stableKey, nonNullKey)
                assertEquals(packNovelPageKey(entry.chapterIndex, entry.pageIndex), nonNullKey)
                nonNullKey
            }
        assertEquals(w3.pageCount, keys.toSet().size)
        assertEquals(packNovelPageKey(2, 0), w3.stableKeyAt(0))
        assertEquals(packNovelPageKey(4, 7), w3.stableKeyAt(30))
        assertNull(w3.stableKeyAt(-1))
        assertNull(w3.stableKeyAt(w3.pageCount))
        assertTrue(packNovelPageKey(1, 2) != packNovelPageKey(2, 1))

        // 向前滚动到第 4 章：只复用列表引用，稳定 key 与页面对象不变但原始下标改变
        val w4 = w3.rolledTo(4, provider)
        assertEquals(4, w4.chapterIndex)
        assertSame(ch4, w4.currentPages)
        assertSame(ch3, w4.prevPages)
        assertTrue(w4.nextPages.isEmpty())
        val oldRaw4 = w3.rawIndexFor(4, 2)!!
        val newRaw4 = w4.rawIndexFor(4, 2)!!
        assertEquals(25, oldRaw4)
        assertEquals(13, newRaw4)
        assertEquals(w3.stableKeyAt(oldRaw4), w4.stableKeyAt(newRaw4))
        assertSame(w3.entryAt(oldRaw4)!!.page, w4.entryAt(newRaw4)!!.page)

        // 向后滚动到第 2 章：同一稳定 key 在新窗口仍是直接下标映射
        val w2 = w3.rolledTo(2, provider)
        assertEquals(2, w2.chapterIndex)
        assertSame(ch2, w2.currentPages)
        assertSame(ch1, w2.prevPages)
        assertSame(ch3, w2.nextPages)
        val oldRaw2 = w3.rawIndexFor(2, 11)!!
        val newRaw2 = w2.rawIndexFor(2, 11)!!
        assertEquals(11, oldRaw2)
        assertEquals(21, newRaw2)
        assertEquals(w3.stableKeyAt(oldRaw2), w2.stableKeyAt(newRaw2))
        assertSame(w3.entryAt(oldRaw2)!!.page, w2.entryAt(newRaw2)!!.page)

        // 尚未分页的章节不能滚动窗口，保持原引用
        assertSame(w3, w3.rolledTo(5, provider))
    }

    @Test
    fun continuousForwardAndBackBeyondThreePagesWithoutSettle() {
        val ch1 = pages(10)
        val ch2 = pages(12)
        val ch3 = pages(11)
        val ch4 = pages(8)
        val ch5 = pages(5)
        val provider = providerOf(1 to ch1, 2 to ch2, 3 to ch3, 4 to ch4, 5 to ch5)
        val w3 = buildNovelPagingWindow(3, ch3, ch2, ch4)
        val settled = NovelPageKey(3, 8)

        var target: NovelPageKey? = null
        var overflow = 0
        val expectedForward =
            listOf(
                NovelPageKey(3, 9),
                NovelPageKey(3, 10),
                NovelPageKey(4, 0),
                NovelPageKey(4, 1),
                NovelPageKey(4, 2),
                NovelPageKey(4, 3),
                NovelPageKey(4, 4),
                NovelPageKey(4, 5),
                NovelPageKey(4, 6),
                NovelPageKey(4, 7),
            )
        for (expected in expectedForward) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = w3,
                    settled = settled,
                    currentTarget = target,
                    currentOverflow = overflow,
                    direction = 1,
                    hasPrevChapter = true,
                    hasNextChapter = true,
                )
            target = decision.target
            overflow = decision.overflow
            assertEquals(expected, target)
            assertEquals(0, overflow)
        }
        // 第 4 章末页之后仍有第 5 章但窗口尚未滚动：暂存净步数等待滚动
        val edge =
            NovelPagingTurnPlanner.request(w3, settled, target, overflow, 1, true, true)
        assertEquals(NovelPageKey(4, 7), edge.target)
        assertEquals(1, edge.overflow)
        assertEquals(0, edge.chapterDelta)

        val w4 = rollToVisible(w3, NovelPageKey(4, 7), provider)
        assertEquals(4, w4.chapterIndex)
        val resumed =
            NovelPagingTurnPlanner.resume(w4, NovelPageKey(4, 7), edge.overflow, true, true)
        assertEquals(NovelPageKey(5, 0), resumed.target)
        assertEquals(0, resumed.overflow)

        // 从第 3 章连续后退跨过固定 3 页限制，直到第 2 章末页之外
        var backTarget: NovelPageKey? = null
        var backOverflow = 0
        val backSettled = NovelPageKey(3, 2)
        val expectedBack =
            listOf(
                NovelPageKey(3, 1),
                NovelPageKey(3, 0),
                NovelPageKey(2, 11),
                NovelPageKey(2, 10),
                NovelPageKey(2, 9),
                NovelPageKey(2, 8),
            )
        for (expected in expectedBack) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = w3,
                    settled = backSettled,
                    currentTarget = backTarget,
                    currentOverflow = backOverflow,
                    direction = -1,
                    hasPrevChapter = true,
                    hasNextChapter = true,
                )
            backTarget = decision.target
            backOverflow = decision.overflow
            assertEquals(expected, backTarget)
            assertEquals(0, backOverflow)
        }

        val w2 = rollToVisible(w3, NovelPageKey(2, 11), provider)
        assertEquals(2, w2.chapterIndex)
        var rolledTarget: NovelPageKey? = null
        var rolledOverflow = 0
        val rolledSettled = NovelPageKey(2, 11)
        for (page in 10 downTo 0) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = w2,
                    settled = rolledSettled,
                    currentTarget = rolledTarget,
                    currentOverflow = rolledOverflow,
                    direction = -1,
                    hasPrevChapter = true,
                    hasNextChapter = true,
                )
            rolledTarget = decision.target
            rolledOverflow = decision.overflow
            assertEquals(NovelPageKey(2, page), rolledTarget)
            assertEquals(0, rolledOverflow)
        }
        // 窗口已包含第 1 章全部页：从第 2 章首页继续后退直接进入第 1 章末页
        val intoPrev =
            NovelPagingTurnPlanner.request(w2, rolledSettled, rolledTarget, rolledOverflow, -1, true, true)
        assertEquals(NovelPageKey(1, 9), intoPrev.target)
        assertEquals(0, intoPrev.overflow)
        val w1 = rollToVisible(w2, NovelPageKey(1, 9), provider)
        assertEquals(1, w1.chapterIndex)
        var prevTarget: NovelPageKey? = null
        var prevOverflow = 0
        val prevSettled = NovelPageKey(1, 9)
        for (page in 8 downTo 0) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = w1,
                    settled = prevSettled,
                    currentTarget = prevTarget,
                    currentOverflow = prevOverflow,
                    direction = -1,
                    hasPrevChapter = false,
                    hasNextChapter = true,
                )
            prevTarget = decision.target
            prevOverflow = decision.overflow
            assertEquals(NovelPageKey(1, page), prevTarget)
            assertEquals(0, prevOverflow)
        }
        // 第 1 章首页已是全书开头：交由 Activity 换章而不是暂存 overflow
        val prevEdge =
            NovelPagingTurnPlanner.request(
                window = w1,
                settled = prevSettled,
                currentTarget = prevTarget,
                currentOverflow = prevOverflow,
                direction = -1,
                hasPrevChapter = false,
                hasNextChapter = true,
            )
        assertEquals(NovelPageKey(1, 0), prevEdge.target)
        assertEquals(0, prevEdge.overflow)
        assertEquals(-1, prevEdge.chapterDelta)
    }

    @Test
    fun manyShortChaptersAdvanceBoundedRollingWindowBeforeIdle() {
        val chapters =
            mapOf(
                0 to pages(2),
                1 to pages(1),
                2 to pages(1),
                3 to pages(3),
                4 to pages(1),
                5 to pages(2),
                6 to pages(1),
                7 to pages(1),
            )
        val provider: (Int) -> List<NovelPage> = { chapter -> chapters[chapter] ?: emptyList() }
        val totalPages = chapters.values.sumOf { it.size }
        var window = buildNovelPagingWindow(0, chapters.getValue(0), emptyList(), chapters.getValue(1))
        var visible = NovelPageKey(0, 0)
        var forwardSteps = 0

        while (true) {
            val next = window.steppedKey(visible, 1) ?: break
            val oldRaw = window.rawIndexFor(next)!!
            val oldPage = window.entryAt(oldRaw)!!.page
            val oldKey = window.stableKeyAt(oldRaw)
            visible = next
            val rolled = rollToVisible(window, visible, provider)
            if (rolled !== window) {
                assertEquals(visible.chapterIndex, rolled.chapterIndex)
                val prevCount = provider(rolled.chapterIndex - 1).size
                val currentCount = provider(rolled.chapterIndex).size
                val nextCount = provider(rolled.chapterIndex + 1).size
                assertEquals(prevCount + currentCount + nextCount, rolled.pageCount)
                assertTrue(rolled.pageCount <= totalPages)
                val newRaw = rolled.rawIndexFor(visible)!!
                assertEquals(oldKey, rolled.stableKeyAt(newRaw))
                assertSame(oldPage, rolled.entryAt(newRaw)!!.page)
                window = rolled
            }
            forwardSteps++
        }
        assertEquals(totalPages - 1, forwardSteps)
        assertEquals(NovelPageKey(7, 0), visible)
        assertNull(window.steppedKey(visible, 1))

        val endDecision =
            NovelPagingTurnPlanner.request(
                window = window,
                settled = visible,
                currentTarget = null,
                currentOverflow = 0,
                direction = 1,
                hasPrevChapter = true,
                hasNextChapter = false,
            )
        assertNull(endDecision.target)
        assertEquals(0, endDecision.overflow)
        assertEquals(1, endDecision.chapterDelta)

        var backSteps = 0
        while (true) {
            val prev = window.steppedKey(visible, -1) ?: break
            val oldRaw = window.rawIndexFor(prev)!!
            val oldPage = window.entryAt(oldRaw)!!.page
            val oldKey = window.stableKeyAt(oldRaw)
            visible = prev
            val rolled = rollToVisible(window, visible, provider)
            if (rolled !== window) {
                assertEquals(visible.chapterIndex, rolled.chapterIndex)
                val newRaw = rolled.rawIndexFor(visible)!!
                assertEquals(oldKey, rolled.stableKeyAt(newRaw))
                assertSame(oldPage, rolled.entryAt(newRaw)!!.page)
                window = rolled
            }
            backSteps++
        }
        assertEquals(totalPages - 1, backSteps)
        assertEquals(NovelPageKey(0, 0), visible)
        assertNull(window.steppedKey(visible, -1))

        val startDecision =
            NovelPagingTurnPlanner.request(
                window = window,
                settled = visible,
                currentTarget = null,
                currentOverflow = 0,
                direction = -1,
                hasPrevChapter = false,
                hasNextChapter = true,
            )
        assertNull(startDecision.target)
        assertEquals(0, startDecision.overflow)
        assertEquals(-1, startDecision.chapterDelta)
    }

    @Test
    fun rapidTapsAcrossManyShortChaptersRollWindowAndResumeAtBookEdges() {
        val chapters =
            mapOf(
                0 to pages(1),
                1 to pages(1),
                2 to pages(1),
                3 to pages(1),
                4 to pages(1),
                5 to pages(1),
            )
        val provider: (Int) -> List<NovelPage> = { chapter -> chapters[chapter] ?: emptyList() }
        var window = buildNovelPagingWindow(0, chapters.getValue(0), emptyList(), chapters.getValue(1))
        var visible = NovelPageKey(0, 0)
        var target: NovelPageKey? = null
        var overflow = 0

        for (expectedChapter in 1..5) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = window,
                    settled = visible,
                    currentTarget = target,
                    currentOverflow = overflow,
                    direction = 1,
                    hasPrevChapter = provider(window.chapterIndex - 1).isNotEmpty(),
                    hasNextChapter = provider(window.chapterIndex + 1).isNotEmpty(),
                )
            target = decision.target
            overflow = decision.overflow
            assertEquals(NovelPageKey(expectedChapter, 0), target)
            assertEquals(0, overflow)
            // 动画到达目标页后、停稳前按可见章滚动窗口
            visible = target!!
            window = rollToVisible(window, visible, provider)
        }
        val atEnd =
            NovelPagingTurnPlanner.request(
                window = window,
                settled = visible,
                currentTarget = target,
                currentOverflow = overflow,
                direction = 1,
                hasPrevChapter = provider(window.chapterIndex - 1).isNotEmpty(),
                hasNextChapter = provider(window.chapterIndex + 1).isNotEmpty(),
            )
        assertEquals(NovelPageKey(5, 0), atEnd.target)
        assertEquals(0, atEnd.overflow)
        assertEquals(1, atEnd.chapterDelta)

        var reverseWindow = window
        var reverseVisible = NovelPageKey(5, 0)
        var reverseTarget: NovelPageKey? = null
        var reverseOverflow = 0
        for (expectedChapter in 4 downTo 0) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = reverseWindow,
                    settled = reverseVisible,
                    currentTarget = reverseTarget,
                    currentOverflow = reverseOverflow,
                    direction = -1,
                    hasPrevChapter = provider(reverseWindow.chapterIndex - 1).isNotEmpty(),
                    hasNextChapter = provider(reverseWindow.chapterIndex + 1).isNotEmpty(),
                )
            reverseTarget = decision.target
            reverseOverflow = decision.overflow
            assertEquals(NovelPageKey(expectedChapter, 0), reverseTarget)
            assertEquals(0, reverseOverflow)
            reverseVisible = reverseTarget!!
            reverseWindow = rollToVisible(reverseWindow, reverseVisible, provider)
        }
        val atStart =
            NovelPagingTurnPlanner.request(
                window = reverseWindow,
                settled = reverseVisible,
                currentTarget = reverseTarget,
                currentOverflow = reverseOverflow,
                direction = -1,
                hasPrevChapter = provider(reverseWindow.chapterIndex - 1).isNotEmpty(),
                hasNextChapter = provider(reverseWindow.chapterIndex + 1).isNotEmpty(),
            )
        assertEquals(NovelPageKey(0, 0), atStart.target)
        assertEquals(0, atStart.overflow)
        assertEquals(-1, atStart.chapterDelta)
    }

    @Test
    fun missingNeighborPrefetchWaitsThenResumes() {
        val ch2 = pages(12)
        val ch3 = pages(11)
        val ch4 = pages(8)
        val ch5 = pages(5)
        val provider = providerOf(2 to ch2, 3 to ch3, 4 to ch4, 5 to ch5)

        // 下一章正文已存在但尚未预分页完成：窗口没有下一章页
        val withoutNext = buildNovelPagingWindow(3, ch3, ch2, emptyList())
        val waitingNext =
            NovelPagingTurnPlanner.request(
                window = withoutNext,
                settled = NovelPageKey(3, 10),
                currentTarget = null,
                currentOverflow = 0,
                direction = 1,
                hasPrevChapter = true,
                hasNextChapter = true,
            )
        assertEquals(NovelPageKey(3, 10), waitingNext.target)
        assertEquals(1, waitingNext.overflow)
        assertEquals(0, waitingNext.chapterDelta)
        assertSame(withoutNext, rollToVisible(withoutNext, NovelPageKey(3, 10), provider))

        val withNext = buildNovelPagingWindow(3, ch3, ch2, ch4)
        val resumedNext =
            NovelPagingTurnPlanner.resume(withNext, NovelPageKey(3, 10), waitingNext.overflow, true, true)
        assertEquals(NovelPageKey(4, 0), resumedNext.target)
        assertEquals(0, resumedNext.overflow)

        // 上一章尚未预分页完成时同理
        val withoutPrev = buildNovelPagingWindow(3, ch3, emptyList(), ch4)
        val waitingPrev =
            NovelPagingTurnPlanner.request(
                window = withoutPrev,
                settled = NovelPageKey(3, 0),
                currentTarget = null,
                currentOverflow = 0,
                direction = -1,
                hasPrevChapter = true,
                hasNextChapter = true,
            )
        assertEquals(NovelPageKey(3, 0), waitingPrev.target)
        assertEquals(-1, waitingPrev.overflow)
        val resumedPrev =
            NovelPagingTurnPlanner.resume(withNext, NovelPageKey(3, 0), waitingPrev.overflow, true, true)
        assertEquals(NovelPageKey(2, 11), resumedPrev.target)
        assertEquals(0, resumedPrev.overflow)

        // 越过下一章全部页后等待滚动，再继续到后续章节
        val edge = NovelPageKey(4, 7)
        val edgeDecision =
            NovelPagingTurnPlanner.request(withNext, NovelPageKey(3, 10), edge, 0, 1, true, true)
        assertEquals(edge, edgeDecision.target)
        assertEquals(1, edgeDecision.overflow)
        val w4 = withNext.rolledTo(4, provider)
        assertEquals(4, w4.chapterIndex)
        val continued = NovelPagingTurnPlanner.resume(w4, edge, edgeDecision.overflow, true, true)
        assertEquals(NovelPageKey(5, 0), continued.target)
        assertEquals(0, continued.overflow)
    }

    @Test
    fun rapidReversalCancelsOverflowAndReversesAcrossRolledWindow() {
        val ch2 = pages(12)
        val ch3 = pages(11)
        val ch4 = pages(8)
        val w3 = buildNovelPagingWindow(3, ch3, ch2, ch4)
        val settled = NovelPageKey(3, 0)

        // 后退一步再立刻前进：目标回到当前页，不产生中间换章
        val back = NovelPagingTurnPlanner.request(w3, settled, null, 0, -1, true, true)
        assertEquals(NovelPageKey(2, 11), back.target)
        val forward =
            NovelPagingTurnPlanner.request(w3, settled, back.target, back.overflow, 1, true, true)
        assertEquals(settled, forward.target)
        assertEquals(0, forward.overflow)

        // 下一章边缘暂存 +1 后反向一次先抵消暂存，再反向一次才真正回退
        val edge = NovelPageKey(4, 7)
        val overflow =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 10), edge, 0, 1, true, true)
        assertEquals(edge, overflow.target)
        assertEquals(1, overflow.overflow)
        val cancel =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 10), overflow.target, overflow.overflow, -1, true, true)
        assertEquals(edge, cancel.target)
        assertEquals(0, cancel.overflow)
        val stepBack =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 10), cancel.target, cancel.overflow, -1, true, true)
        assertEquals(NovelPageKey(4, 6), stepBack.target)
        assertEquals(0, stepBack.overflow)

        // 上一章边缘暂存 -1 后反向一次抵消，再前进回到下一章页
        val backEdge = NovelPageKey(2, 0)
        val negativeOverflow =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 0), backEdge, 0, -1, true, true)
        assertEquals(backEdge, negativeOverflow.target)
        assertEquals(-1, negativeOverflow.overflow)
        val negativeCancel =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 0), negativeOverflow.target, negativeOverflow.overflow, 1, true, true)
        assertEquals(backEdge, negativeCancel.target)
        assertEquals(0, negativeCancel.overflow)
        val negativeStep =
            NovelPagingTurnPlanner.request(w3, NovelPageKey(3, 0), negativeCancel.target, negativeCancel.overflow, 1, true, true)
        assertEquals(NovelPageKey(2, 1), negativeStep.target)
        assertEquals(0, negativeStep.overflow)

        // 窗口滚动到第 4 章后连续反向，仍可越过 3 页以上回到第 3 章深处
        val w4 = buildNovelPagingWindow(4, ch4, ch3, pages(5))
        var target: NovelPageKey? = null
        var overflowCount = 0
        val base = NovelPageKey(4, 2)
        val expectedBack =
            listOf(
                NovelPageKey(4, 1),
                NovelPageKey(4, 0),
                NovelPageKey(3, 10),
                NovelPageKey(3, 9),
                NovelPageKey(3, 8),
            )
        for (expected in expectedBack) {
            val decision =
                NovelPagingTurnPlanner.request(
                    window = w4,
                    settled = base,
                    currentTarget = target,
                    currentOverflow = overflowCount,
                    direction = -1,
                    hasPrevChapter = true,
                    hasNextChapter = true,
                )
            target = decision.target
            overflowCount = decision.overflow
            assertEquals(expected, target)
            assertEquals(0, overflowCount)
        }
    }

    @Test
    fun exactBookEdgesDelegateChapterChangeOnlyWhenNoAdjacentChapterExists() {
        val firstWindow = buildNovelPagingWindow(0, pages(3), emptyList(), emptyList())
        val prevAtStart =
            NovelPagingTurnPlanner.request(
                window = firstWindow,
                settled = NovelPageKey(0, 0),
                currentTarget = null,
                currentOverflow = 0,
                direction = -1,
                hasPrevChapter = false,
                hasNextChapter = false,
            )
        assertNull(prevAtStart.target)
        assertEquals(0, prevAtStart.overflow)
        assertEquals(-1, prevAtStart.chapterDelta)

        val lastWindow = buildNovelPagingWindow(2, pages(4), pages(3), emptyList())
        val nextAtEnd =
            NovelPagingTurnPlanner.request(
                window = lastWindow,
                settled = NovelPageKey(2, 3),
                currentTarget = null,
                currentOverflow = 0,
                direction = 1,
                hasPrevChapter = true,
                hasNextChapter = false,
            )
        assertNull(nextAtEnd.target)
        assertEquals(0, nextAtEnd.overflow)
        assertEquals(1, nextAtEnd.chapterDelta)

        val single = buildNovelPagingWindow(0, pages(1), emptyList(), emptyList())
        val singleBack =
            NovelPagingTurnPlanner.request(single, NovelPageKey(0, 0), null, 0, -1, false, false)
        assertEquals(-1, singleBack.chapterDelta)
        assertEquals(0, singleBack.overflow)
        val singleForward =
            NovelPagingTurnPlanner.request(single, NovelPageKey(0, 0), null, 0, 1, false, false)
        assertEquals(1, singleForward.chapterDelta)
        assertEquals(0, singleForward.overflow)

        // 下一章实际存在但未预分页时继续等待，不提前走 Activity 同步重排
        val waiting =
            NovelPagingTurnPlanner.request(
                window = firstWindow,
                settled = NovelPageKey(0, 2),
                currentTarget = null,
                currentOverflow = 0,
                direction = 1,
                hasPrevChapter = false,
                hasNextChapter = true,
            )
        assertEquals(NovelPageKey(0, 2), waiting.target)
        assertEquals(1, waiting.overflow)
        assertEquals(0, waiting.chapterDelta)
    }

    @Test
    fun windowWithoutNeighborsHasNoBoundarySlots() {
        val window = buildNovelPagingWindow(0, pages(5), emptyList(), emptyList())
        assertEquals(5, window.pageCount)
        assertEquals(0, window.prevRunwayCount)
        assertEquals(0, window.nextRunwayCount)
        assertEquals(0, window.currentStartIndex)
        assertEquals(4, window.currentEndIndex)
        assertEquals(-1, window.nextSlotIndex)
        assertFalse(window.hasPrevSlot)
        assertFalse(window.hasNextSlot)
        assertEquals(0, window.rawIndexForCurrentPage(0))
        assertEquals(4, window.rawIndexForCurrentPage(4))
        assertNull(window.entryAt(-1))
        assertNull(window.entryAt(5))
        assertNull(window.steppedKey(NovelPageKey(0, 4), 1))
        assertNull(window.steppedKey(NovelPageKey(0, 0), -1))
        assertFalse(window.isBoundaryIndex(0))
        assertFalse(window.isBoundaryIndex(4))
    }

    @Test
    fun onlyNextNeighborAddsAllTrailingSlots() {
        val window = buildNovelPagingWindow(0, pages(3), emptyList(), pages(2))
        assertEquals(5, window.pageCount)
        assertEquals(0, window.prevRunwayCount)
        assertEquals(2, window.nextRunwayCount)
        assertEquals(0, window.currentStartIndex)
        assertEquals(2, window.currentEndIndex)
        assertEquals(3, window.nextSlotIndex)
        assertEquals(2, window.rawIndexForCurrentPage(2))
        assertEquals(3, window.rawIndexFor(1, 0))
        assertEquals(4, window.rawIndexFor(1, 1))
        val nextFirst = window.entryAt(3)!!
        assertEquals(1, nextFirst.chapterIndex)
        assertEquals(0, nextFirst.pageIndex)
        assertEquals(2, nextFirst.pageCount)
        assertTrue(window.isBoundaryIndex(3))
        val nextSecond = window.entryAt(4)!!
        assertEquals(1, nextSecond.chapterIndex)
        assertEquals(1, nextSecond.pageIndex)
        assertEquals(2, nextSecond.pageCount)
        assertTrue(window.isBoundaryIndex(4))
        assertNull(window.entryAt(5))
    }

    @Test
    fun onlyPreviousNeighborAddsAllLeadingSlotsAndShiftsCurrentPages() {
        val window = buildNovelPagingWindow(1, pages(3), pages(2), emptyList())
        assertEquals(5, window.pageCount)
        assertEquals(2, window.prevRunwayCount)
        assertEquals(2, window.currentStartIndex)
        assertEquals(4, window.currentEndIndex)
        assertEquals(-1, window.nextSlotIndex)
        assertEquals(2, window.rawIndexForCurrentPage(0))
        assertEquals(4, window.rawIndexForCurrentPage(2))
        assertEquals(0, window.rawIndexFor(0, 0))
        assertEquals(1, window.rawIndexFor(0, 1))
        val prevFirst = window.entryAt(0)!!
        assertEquals(0, prevFirst.chapterIndex)
        assertEquals(0, prevFirst.pageIndex)
        assertEquals(2, prevFirst.pageCount)
        assertTrue(window.isBoundaryIndex(0))
        val prevLast = window.entryAt(1)!!
        assertEquals(0, prevLast.chapterIndex)
        assertEquals(1, prevLast.pageIndex)
        assertTrue(window.isBoundaryIndex(1))
        assertFalse(window.isBoundaryIndex(2))
    }

    @Test
    fun singlePageNeighborsStillMapAllRunwayPages() {
        val window = buildNovelPagingWindow(3, pages(1), pages(1), pages(1))
        assertEquals(3, window.pageCount)
        assertEquals(1, window.rawIndexForCurrentPage(0))
        assertEquals(2, window.entryAt(0)!!.chapterIndex)
        assertEquals(0, window.entryAt(0)!!.pageIndex)
        assertEquals(4, window.entryAt(2)!!.chapterIndex)
        assertEquals(0, window.entryAt(2)!!.pageIndex)
        assertTrue(window.isBoundaryIndex(0))
        assertFalse(window.isBoundaryIndex(1))
        assertTrue(window.isBoundaryIndex(2))
    }

    @Test
    fun emptyCurrentChapterProducesEmptyWindow() {
        val window = buildNovelPagingWindow(3, emptyList(), pages(12), pages(8))
        assertEquals(0, window.pageCount)
        assertEquals(0, window.prevRunwayCount)
        assertEquals(0, window.nextRunwayCount)
        assertEquals(-1, window.currentEndIndex)
        assertEquals(-1, window.nextSlotIndex)
        assertTrue(window.entries.isEmpty())
        assertEquals(-1, window.rawIndexForCurrentPage(0))
        assertNull(window.rawIndexFor(3, 0))
        assertNull(window.entryAt(0))
        assertNull(window.keyAt(0))
        assertFalse(window.isBoundaryIndex(0))
        assertNull(window.steppedKey(NovelPageKey(3, 0), 1))
    }

    @Test
    fun settleGateEmitsOncePerKeyAndAgainAfterReset() {
        val gate = NovelSettleGate()
        assertTrue(gate.shouldEmit("ch2-p12"))
        assertFalse(gate.shouldEmit("ch2-p12"))
        assertTrue(gate.shouldEmit("ch3-p1"))
        assertFalse(gate.shouldEmit("ch3-p1"))
        gate.reset()
        assertTrue(gate.shouldEmit("ch3-p1"))
    }
}
