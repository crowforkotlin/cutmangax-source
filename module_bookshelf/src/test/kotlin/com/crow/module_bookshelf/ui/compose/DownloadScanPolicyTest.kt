package com.crow.module_bookshelf.ui.compose

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadScanPolicyTest {
    @Test
    fun failureStopsPendingAndKeepsPreviousMatches() {
        val firstFailure = DownloadedFilterState().start().fail()
        assertFalse(firstFailure.pending)
        assertTrue(firstFailure.failed)
        val previous = DownloadedFilterState().complete(setOf("book"))
        val failedRetry = previous.start().fail()
        assertEquals(setOf("book"), failedRetry.matchedKeys)
        assertFalse(failedRetry.pending)
        assertTrue(failedRetry.start().pending)
        assertFalse(failedRetry.start().cancel().failed)
    }

    @Test
    fun scansOnlyVisibleSignedInDownloadedTab() {
        assertTrue(shouldScanDownloads(true, true, BookshelfFilter.DOWNLOADED))
        assertFalse(shouldScanDownloads(false, true, BookshelfFilter.DOWNLOADED))
        assertFalse(shouldScanDownloads(true, false, BookshelfFilter.DOWNLOADED))
        assertFalse(shouldScanDownloads(true, true, BookshelfFilter.ALL))
    }

    @Test
    fun scansCancelOnChangesAndRestartOnReturn() =
        runBlocking<Unit> {
            withTimeout(5000) {
                val candidates = MutableStateFlow(1)
                val triggers = Channel<Unit>(Channel.UNLIMITED)
                val events = Channel<Int>(Channel.UNLIMITED)

                fun start() =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        collectDownloadScans(candidates, { triggers.receiveAsFlow().onStart { emit(Unit) } }) { value ->
                            events.send(value)
                            try {
                                awaitCancellation()
                            } finally {
                                events.trySend(-value)
                            }
                        }
                    }
                val first = start()
                try {
                    assertEquals(1, events.receive())
                    triggers.send(Unit)
                    assertEquals(-1, events.receive())
                    assertEquals(1, events.receive())
                    candidates.value = 2
                    assertEquals(-1, events.receive())
                    assertEquals(2, events.receive())
                } finally {
                    first.cancelAndJoin()
                }
                assertEquals(-2, events.receive())
                val resumed = start()
                try {
                    assertEquals(2, events.receive())
                } finally {
                    resumed.cancelAndJoin()
                }
                assertEquals(-2, events.receive())
                triggers.close()
                events.close()
            }
        }
}
