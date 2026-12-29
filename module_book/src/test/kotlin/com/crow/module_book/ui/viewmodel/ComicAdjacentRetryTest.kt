package com.crow.module_book.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicAdjacentRetryTest {
    @Test
    fun blocksOnlySameTargetAutoRetry() {
        assertTrue(
            shouldBlockAutoAdjacentLoad(
                isNext = true,
                targetUuid = "chapter-b",
                errorIsNext = true,
                errorUuid = "chapter-b",
                manual = false,
            ),
        )
        assertFalse(
            shouldBlockAutoAdjacentLoad(
                isNext = true,
                targetUuid = "chapter-b",
                errorIsNext = false,
                errorUuid = "chapter-b",
                manual = false,
            ),
        )
        assertFalse(
            shouldBlockAutoAdjacentLoad(
                isNext = true,
                targetUuid = "chapter-c",
                errorIsNext = true,
                errorUuid = "chapter-b",
                manual = false,
            ),
        )
        assertFalse(
            shouldBlockAutoAdjacentLoad(
                isNext = true,
                targetUuid = "chapter-b",
                errorIsNext = true,
                errorUuid = "chapter-b",
                manual = true,
            ),
        )
        assertFalse(
            shouldBlockAutoAdjacentLoad(
                isNext = false,
                targetUuid = "chapter-a",
                errorIsNext = null,
                errorUuid = null,
                manual = false,
            ),
        )
    }
}
