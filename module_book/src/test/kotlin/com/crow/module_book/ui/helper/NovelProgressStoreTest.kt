package com.crow.module_book.ui.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelProgressStoreTest {
    private fun progress(updatedAt: Long): NovelProgressStore.Progress =
        NovelProgressStore.Progress(
            chapterIndex = 1,
            index = 2,
            offset = 3,
            mode = NovelProgressStore.MODE_SCROLL,
            updatedAt = updatedAt,
        )

    @Test
    fun defaultStrategyWritesOnlyNewerAndKeepsLocalOnTie() {
        assertTrue(NovelProgressStore.newerThanLocal(progress(0L), null))
        assertTrue(NovelProgressStore.newerThanLocal(progress(100L), null))
        assertTrue(NovelProgressStore.newerThanLocal(progress(101L), progress(100L)))
        assertFalse(NovelProgressStore.newerThanLocal(progress(100L), progress(100L)))
        assertFalse(NovelProgressStore.newerThanLocal(progress(99L), progress(100L)))
        assertFalse(NovelProgressStore.newerThanLocal(progress(1L), progress(0L)))
    }

    @Test
    fun onlyMissingStrategyKeepsEveryExistingLocalRecord() {
        assertTrue(NovelProgressStore.newerThanLocal(progress(0L), null, onlyMissing = true))
        assertTrue(NovelProgressStore.newerThanLocal(progress(999L), null, onlyMissing = true))
        assertFalse(NovelProgressStore.newerThanLocal(progress(1L), progress(0L), onlyMissing = true))
        assertFalse(NovelProgressStore.newerThanLocal(progress(101L), progress(100L), onlyMissing = true))
        assertFalse(NovelProgressStore.newerThanLocal(progress(100L), progress(100L), onlyMissing = true))
    }

    @Test
    fun defaultParameterMatchesExplicitFullStrategy() {
        val local = progress(100L)
        val incoming = progress(101L)
        assertEquals(
            NovelProgressStore.newerThanLocal(incoming, local),
            NovelProgressStore.newerThanLocal(incoming, local, onlyMissing = false),
        )
    }
}
