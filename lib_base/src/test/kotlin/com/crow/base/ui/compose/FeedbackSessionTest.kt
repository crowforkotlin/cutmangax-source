package com.crow.base.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackSessionTest {
    @Test
    fun repeatedMessagesUseFixedWindow() {
        val session = FeedbackSession()
        assertNull(session.show(" ", 0))
        assertNotNull(session.show("saved", 100))
        assertNull(session.show("saved", 1_000))
        assertNull(session.show("saved", 1_599))
        assertNotNull(session.show("saved", 1_600))
        assertNotNull(session.show("copied", 1_601))
    }

    @Test
    fun leavingPageClearsSession() {
        val session = FeedbackSession()
        assertNotNull(session.show("saved", 100))
        session.clear()
        assertNull(session.current)
        assertNotNull(session.show("saved", 101))
    }

    @Test
    fun staleExpiryCannotDismissNewMessage() {
        val session = FeedbackSession()
        val first = requireNotNull(session.show("saved", 0))
        val second = requireNotNull(session.show("copied", 1))
        assertFalse(session.expire(first.id))
        assertEquals(second, session.current)
        assertTrue(session.expire(second.id))
        assertNull(session.current)
        session.clear()
        val third = requireNotNull(session.show("saved", 2))
        assertFalse(session.expire(second.id))
        assertEquals(third, session.current)
    }
}
