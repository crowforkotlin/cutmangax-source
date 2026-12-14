package com.crow.module_book.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailFailureTest {
    @Test fun validDetailsCanLoadChapters() {
        assertNull(DetailFailure.fromResponse(200, "", "book-id"))
    }

    @Test fun missingBookIdCannotReplaceCachedDetails() {
        assertEquals(DetailFailure.INCOMPLETE, DetailFailure.fromResponse(200, "", null))
        assertEquals(DetailFailure.INCOMPLETE, DetailFailure.fromResponse(200, "", "  "))
    }

    @Test fun officialAppMessagesAreDistinctFromNetworkErrors() {
        for (message in listOf("请下载官方 app", "請到官網更新最新APP")) {
            assertEquals(DetailFailure.OFFICIAL_APP, DetailFailure.fromResponse(210, message, null))
        }
    }

    @Test fun failureCodeWinsEvenWhenBookIdIsPresent() {
        assertEquals(DetailFailure.REJECTED, DetailFailure.fromResponse(503, "", "book-id"))
        assertEquals(DetailFailure.LIMITED, DetailFailure.fromResponse(429, "", "book-id"))
    }

    @Test fun onlyKnownHintsReachTheScreen() {
        val hint = DetailFailure.OFFICIAL_APP.hint
        assertEquals(hint, DetailFailure.display(hint))
        assertEquals(DetailFailure.UNAVAILABLE.hint, DetailFailure.display("untrusted response"))
        assertEquals(DetailFailure.UNAVAILABLE.hint, DetailFailure.display(null))
    }
}
