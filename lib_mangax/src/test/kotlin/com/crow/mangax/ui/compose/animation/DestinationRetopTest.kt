package com.crow.mangax.ui.compose.animation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationRetopTest {
    private fun tap(
        state: DestinationTapState = DestinationTapState(),
        route: String,
        isSelected: Boolean,
        nowMillis: Long,
    ): DestinationTapOutcome =
        resolveDestinationTap(
            state = state,
            route = route,
            isSelected = isSelected,
            nowMillis = nowMillis,
            doubleTapTimeoutMillis = 300L,
        )

    @Test
    fun firstTapRecordsAndSecondTapOnSelectedDestinationRetops() {
        val first = tap(route = "home", isSelected = true, nowMillis = 1000L)
        assertFalse(first.shouldRetop)
        assertTrue(first.state.pending)
        assertEquals("home", first.state.route)

        val second = tap(state = first.state, route = "home", isSelected = true, nowMillis = 1200L)
        assertTrue(second.shouldRetop)
        assertFalse(second.state.pending)
        assertNull(second.state.route)
    }

    @Test
    fun switchingThenQuickSecondTapOnSelectedDestinationRetops() {
        val switchTap = tap(route = "discover", isSelected = false, nowMillis = 1000L)
        assertFalse(switchTap.shouldRetop)
        assertTrue(switchTap.state.pending)

        val secondTap = tap(state = switchTap.state, route = "discover", isSelected = true, nowMillis = 1150L)
        assertTrue(secondTap.shouldRetop)
    }

    @Test
    fun secondTapBeforeSelectedDoesNotRetop() {
        val first = tap(route = "bookshelf", isSelected = false, nowMillis = 1000L)
        val second = tap(state = first.state, route = "bookshelf", isSelected = false, nowMillis = 1100L)
        assertFalse(second.shouldRetop)
        assertTrue(second.state.pending)
    }

    @Test
    fun tripleTapRetopsOnlyOnce() {
        val first = tap(route = "home", isSelected = true, nowMillis = 1000L)
        val second = tap(state = first.state, route = "home", isSelected = true, nowMillis = 1100L)
        val third = tap(state = second.state, route = "home", isSelected = true, nowMillis = 1200L)
        assertFalse(first.shouldRetop)
        assertTrue(second.shouldRetop)
        assertFalse(third.shouldRetop)
        assertTrue(third.state.pending)
    }

    @Test
    fun differentDestinationAndTimeoutBreakPreviousTap() {
        val first = tap(route = "home", isSelected = true, nowMillis = 1000L)
        val other = tap(state = first.state, route = "discover", isSelected = false, nowMillis = 1050L)
        assertFalse(other.shouldRetop)

        val timeout = tap(state = other.state, route = "discover", isSelected = true, nowMillis = 1400L)
        assertFalse(timeout.shouldRetop)

        val boundary = tap(state = timeout.state, route = "discover", isSelected = true, nowMillis = 1700L)
        assertTrue(boundary.shouldRetop)
    }

    @Test
    fun resetStateStartsFreshSequence() {
        val first = tap(route = "home", isSelected = true, nowMillis = 1000L)
        val afterReset = tap(route = "home", isSelected = true, nowMillis = 1100L)
        assertFalse(afterReset.shouldRetop)
        assertTrue(first.state.pending)
    }
}
