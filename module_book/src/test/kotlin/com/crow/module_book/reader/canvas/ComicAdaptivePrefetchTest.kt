package com.crow.module_book.reader.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicAdaptivePrefetchTest {
    private class FakeClock(
        var nowNanos: Long = 0L,
    ) {
        var reads: Int = 0

        fun read(): Long {
            reads++
            return nowNanos
        }
    }

    @Test
    fun normalContinuousReadingPrefersDirectionAndKeepsBudget() {
        val clock = FakeClock()
        val policy = ComicAdaptivePrefetchPolicy { clock.read() }

        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 10, currentIndex = 2, limit = 3, isForward = true, lowMemory = false),
        )
        assertEquals(1, clock.reads)

        val sameCenter =
            policy.onCenterChanged(totalItems = 10, currentIndex = 2, limit = 3, isForward = true, lowMemory = false)
        assertTrue(sameCenter.isEmpty)
        assertEquals("同一中心页不能重复采样单调时钟", 1, clock.reads)

        clock.nowNanos += 1_000_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 10, currentIndex = 3, limit = 3, isForward = true, lowMemory = false),
        )

        val backwardPolicy = ComicAdaptivePrefetchPolicy { clock.read() }
        assertEquals(
            ComicPrefetchPlan(isForward = false, ahead = 2, behind = 1),
            backwardPolicy.onCenterChanged(
                totalItems = 10,
                currentIndex = 5,
                limit = 3,
                isForward = false,
                lowMemory = false,
            ),
        )
    }

    @Test
    fun stableFastFlipExpandsForwardAndSlowResumeResets() {
        val clock = FakeClock()
        val policy = ComicAdaptivePrefetchPolicy { clock.read() }
        policy.onCenterChanged(totalItems = 12, currentIndex = 0, limit = 3, isForward = true, lowMemory = false)

        clock.nowNanos += 150_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 12, currentIndex = 1, limit = 3, isForward = true, lowMemory = false),
        )
        clock.nowNanos += 150_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 3, behind = 0),
            policy.onCenterChanged(totalItems = 12, currentIndex = 2, limit = 3, isForward = true, lowMemory = false),
        )

        clock.nowNanos += 1_000_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 12, currentIndex = 3, limit = 3, isForward = true, lowMemory = false),
        )
    }

    @Test
    fun jumpAndReverseShrinkWindowThenNormalReadingRecovers() {
        val clock = FakeClock()
        val policy = ComicAdaptivePrefetchPolicy { clock.read() }
        policy.onCenterChanged(totalItems = 12, currentIndex = 2, limit = 3, isForward = true, lowMemory = false)

        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 1, behind = 0),
            policy.onCenterChanged(totalItems = 12, currentIndex = 7, limit = 3, isForward = true, lowMemory = false),
        )
        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 12, currentIndex = 8, limit = 3, isForward = true, lowMemory = false),
        )

        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = false, ahead = 1, behind = 0),
            policy.onCenterChanged(totalItems = 12, currentIndex = 7, limit = 3, isForward = false, lowMemory = false),
        )
        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = false, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 12, currentIndex = 6, limit = 3, isForward = false, lowMemory = false),
        )
    }

    @Test
    fun stationaryPauseIsNotMisjudgedAsFastFlip() {
        val clock = FakeClock()
        val policy = ComicAdaptivePrefetchPolicy { clock.read() }
        policy.onCenterChanged(totalItems = 12, currentIndex = 0, limit = 3, isForward = true, lowMemory = false)
        clock.nowNanos += 100_000_000L
        policy.onCenterChanged(totalItems = 12, currentIndex = 1, limit = 3, isForward = true, lowMemory = false)

        clock.nowNanos += 5_000_000_000L
        val stationary =
            policy.onCenterChanged(totalItems = 12, currentIndex = 1, limit = 3, isForward = true, lowMemory = false)
        assertTrue(stationary.isEmpty)

        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1),
            policy.onCenterChanged(totalItems = 12, currentIndex = 2, limit = 3, isForward = true, lowMemory = false),
        )
    }

    @Test
    fun lowMemoryAndZeroLimitStayConservative() {
        val clock = FakeClock()
        val policy = ComicAdaptivePrefetchPolicy { clock.read() }
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 1, behind = 1),
            policy.onCenterChanged(totalItems = 10, currentIndex = 1, limit = 5, isForward = true, lowMemory = true),
        )
        clock.nowNanos += 100_000_000L
        policy.onCenterChanged(totalItems = 10, currentIndex = 2, limit = 5, isForward = true, lowMemory = true)
        clock.nowNanos += 100_000_000L
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 1, behind = 1),
            policy.onCenterChanged(totalItems = 10, currentIndex = 3, limit = 5, isForward = true, lowMemory = true),
        )

        val readsBeforeZero = clock.reads
        assertTrue(policy.onCenterChanged(10, 4, limit = 0, isForward = true, lowMemory = false).isEmpty)
        assertEquals("关闭预取不需要采样时钟", readsBeforeZero, clock.reads)
        assertEquals(
            ComicPrefetchPlan(isForward = true, ahead = 1, behind = 0),
            policy.onCenterChanged(totalItems = 10, currentIndex = 4, limit = 1, isForward = true, lowMemory = false),
        )
    }

    @Test
    fun candidatesAreBoundedAndUrlsRespectFinalDedupLimit() {
        val forward = ComicPrefetchPlan(isForward = true, ahead = 2, behind = 1)
        val candidates = resolveComicPrefetchCandidates(totalItems = 10, currentIndex = 4, plan = forward)
        assertEquals(listOf(5, 6, 3), candidates)
        assertEquals(
            listOf(3, 2, 5),
            resolveComicPrefetchCandidates(
                totalItems = 10,
                currentIndex = 4,
                plan = ComicPrefetchPlan(isForward = false, ahead = 2, behind = 1),
            ),
        )
        assertTrue(
            resolveComicPrefetchCandidates(
                totalItems = 10,
                currentIndex = 9,
                plan = ComicPrefetchPlan(isForward = true, ahead = 1, behind = 0),
            ).isEmpty(),
        )

        val rawByIndex =
            mapOf(
                5 to listOf("file:///local.jpg", "https://img/1.jpg", "https://img/2.jpg"),
                6 to listOf("https://img/1.jpg", "https://img/3.jpg", "content://local/2"),
                3 to listOf("https://img/4.jpg"),
            )
        val visited = ArrayList<Int>()
        val urls =
            collectComicPrefetchUrls(
                candidates = candidates,
                limit = 2,
                rawUrlsAt = { idx ->
                    visited.add(idx)
                    rawByIndex[idx].orEmpty()
                },
                normalize = { it },
            )
        assertEquals(listOf("https://img/1.jpg", "https://img/2.jpg"), urls.toList())
        assertEquals(listOf(5), visited)
        assertFalse(urls.any { isLocalComicImagePath(it) })
    }
}
