package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingClockTest {
    private val timeout = ReadingClock.IDLE_TIMEOUT_MS

    @Test
    fun thresholdInsideAndOutsideAreExact() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 0)
        assertEquals(timeout - 1, clock.flush(timeout - 1)?.duration)
        assertEquals(1L, clock.flush(timeout + 5)?.duration)
        assertNull(clock.flush(timeout + 10))

        val extended = ReadingClock()
        extended.onResume(0)
        extended.show("a", 0)
        extended.interaction(timeout - 1)
        // 阈值内操作顺延截止点，后续仍连续计时。
        assertEquals(timeout + 10, extended.flush(timeout + 10)?.duration)
    }

    @Test
    fun longIdleResumesWithoutBackfill() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 0)
        assertEquals(timeout, clock.flush(timeout)?.duration)
        assertNull(clock.flush(timeout + 1000))
        clock.interaction(timeout * 3)
        assertEquals(5000L, clock.flush(timeout * 3 + 5000)?.duration)

        val unflushed = ReadingClock()
        unflushed.onResume(0)
        unflushed.show("a", 0)
        unflushed.interaction(timeout * 2)
        // 未经过定时落盘时，长空闲前后也只合并有效区间。
        assertEquals(timeout + 5000, unflushed.flush(timeout * 2 + 5000)?.duration)
    }

    @Test
    fun countingStartsOnlyAfterForegroundBodyShown() {
        val clock = ReadingClock()
        clock.onResume(1000)
        clock.interaction(2000)
        clock.show("a", 3000)
        assertEquals(1000L, clock.flush(4000)?.duration)
    }

    @Test
    fun coveredStopsCountingAndResumesFresh() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 1000)
        clock.interaction(5000)
        assertEquals(10000L, clock.setCovered(true, 11000)?.duration)
        assertNull(clock.flush(20000))
        assertNull(clock.show("b", 30000))
        clock.interaction(40000)
        assertNull(clock.flush(50000))
        assertNull(clock.setCovered(false, 60000))
        clock.interaction(100000)
        val tally = clock.flush(110000)
        assertEquals("b", tally?.section)
        assertEquals(50000L, tally?.duration)
    }

    @Test
    fun backgroundPausesAndResumesFresh() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 2000)
        clock.interaction(3000)
        assertEquals(20000L, clock.onPause(22000)?.duration)
        assertNull(clock.flush(60000))
        clock.interaction(70000)
        assertNull(clock.flush(80000))
        clock.onResume(100000)
        assertEquals(5000L, clock.flush(105000)?.duration)
    }

    @Test
    fun chapterSwitchSettlesPreviousAndContinuesDeadline() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 1000)
        clock.interaction(20000)
        val previous = clock.show("b", 50000)
        assertEquals("a", previous?.section)
        assertEquals(49000L, previous?.duration)
        assertNull(clock.show("b", 60000))
        val next = clock.flush(70000)
        assertEquals("b", next?.section)
        assertEquals(20000L, next?.duration)
    }

    @Test
    fun chapterSwitchAfterTimeoutDoesNotBackfill() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 0)
        val previous = clock.show("b", timeout + 5000)
        assertEquals(timeout, previous?.duration)
        assertNull(clock.flush(timeout + 6000))
        clock.interaction(timeout + 7000)
        val next = clock.flush(timeout + 12000)
        assertEquals("b", next?.section)
        assertEquals(5000L, next?.duration)
    }

    @Test
    fun sameSectionShowAndRepeatedStateDoNotResetDeadline() {
        val clock = ReadingClock()
        clock.onResume(0)
        clock.show("a", 0)
        clock.interaction(100000)
        assertNull(clock.show("a", 200000))
        assertNull(clock.setCovered(false, 350000))
        clock.onResume(350000)
        assertEquals(400000L, clock.flush(450000)?.duration)
    }
}
