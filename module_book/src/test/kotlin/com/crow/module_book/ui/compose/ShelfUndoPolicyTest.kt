package com.crow.module_book.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfUndoPolicyTest {
    private val key = ShelfKey("account", "book", "session")
    private val remove = ShelfMutation(1, key, false)
    private val add = ShelfMutation(2, key, true)

    @Test
    fun onlySuccessfulRemovalOffersUndo() {
        val pending = ShelfUndoPolicy().begin(remove)
        assertNull(pending.offer)
        assertNull(pending.finish(1, key, false).offer)
        assertNull(pending.finish(1, key.copy(revision = "other"), true).offer)
        assertEquals(remove, pending.finish(1, key, true).offer)
        assertNull(ShelfUndoPolicy().begin(add).finish(2, key, true).offer)
    }

    @Test
    fun pendingAndStaleResultsCannotReplaceCurrentRequest() {
        val pending = ShelfUndoPolicy().begin(remove)
        assertEquals(pending, pending.begin(add))
        assertEquals(pending, pending.finish(2, key, true))
        assertEquals(ShelfUndoPolicy(), pending.finish(1, key, false))
    }

    @Test
    fun manualAddAndIdentityChangesInvalidateUndo() {
        val offered = ShelfUndoPolicy().begin(remove).finish(1, key, true)
        assertTrue(offered.canUndo(remove, key, false))
        assertFalse(offered.canUndo(remove, key, true))
        assertFalse(offered.canUndo(remove, key.copy(book = "other"), false))
        assertFalse(offered.canUndo(remove, key.copy(account = "other"), false))
        assertFalse(offered.canUndo(remove, key.copy(revision = "other"), false))
        assertFalse(offered.begin(add).canUndo(remove, key, false))
    }

    @Test
    fun failedOrMismatchedSyncCanBeRetried() {
        val controller = ShelfUndoController(key.account)
        val revision = controller.historyRevision
        assertTrue(controller.beginSync())
        controller.endSync(revision, null, false)
        assertTrue(controller.beginSync())
        controller.endSync(revision, key, false)
        assertTrue(controller.beginSync())
        controller.endSync(revision, key, true)
        assertFalse(controller.needsSync)
        assertFalse(controller.beginSync())
    }
}
