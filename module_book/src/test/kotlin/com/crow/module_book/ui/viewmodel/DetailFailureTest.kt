package com.crow.module_book.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailFailureTest {
    @Test fun validDetailsCanLoadChapters() {
        assertNull(DetailFailure.fromResponse(200, "", "book-id"))
        assertNull(DetailFailure.fromResponse(200, "请下载官方 app，操作频繁，作品已下架", "book-id"))
    }

    @Test fun missingBookIdCannotReplaceCachedDetails() {
        assertEquals(DetailFailure.INCOMPLETE, DetailFailure.fromResponse(200, "", null))
        assertEquals(DetailFailure.INCOMPLETE, DetailFailure.fromResponse(200, "", "  "))
        assertEquals(DetailFailure.OFFICIAL_APP, DetailFailure.fromResponse(200, "请下载官方 app", null))
        assertEquals(DetailFailure.LIMITED, DetailFailure.fromResponse(200, "操作频繁", ""))
        assertEquals(
            DetailFailure.WORK_GONE,
            DetailFailure.fromResponse(200, "該作品已下架或已合并入其他同系列作品。【您可以用作品名稱搜索…】", null),
        )
        assertEquals(DetailFailure.INCOMPLETE, DetailFailure.fromResponse(200, "普通未知消息", null))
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

    @Test fun goneAndMergedWorksAreNotOrdinarySearchFailures() {
        val messages =
            listOf(
                "該作品已下架或已合并入其他同系列作品。【您可以用作品名稱搜索…】",
                "作品已合并",
                "作品已合併",
            )
        for (message in messages) {
            assertEquals(DetailFailure.WORK_GONE, DetailFailure.fromResponse(210, message, null))
        }
        assertEquals(DetailFailure.REJECTED, DetailFailure.fromResponse(210, "搜索成功", null))
        assertEquals(DetailFailure.REJECTED, DetailFailure.fromResponse(500, "请使用搜索", null))
    }

    @Test fun onlyExplicitThrottlingIsLimited() {
        assertEquals(DetailFailure.LIMITED, DetailFailure.fromResponse(210, "操作频繁，请稍后再试", null))
        assertEquals(DetailFailure.LIMITED, DetailFailure.fromResponse(210, "請求過於頻繁", null))
        assertEquals(DetailFailure.LIMITED, DetailFailure.fromResponse(210, "触发限流", null))
        assertEquals(DetailFailure.REJECTED, DetailFailure.fromResponse(210, "服务器繁忙", null))
        assertEquals(DetailFailure.REJECTED, DetailFailure.fromResponse(210, "", null))
    }

    @Test fun onlyKnownHintsReachTheScreen() {
        val hint = DetailFailure.OFFICIAL_APP.hint
        assertEquals(hint, DetailFailure.display(hint))
        val goneHint = DetailFailure.WORK_GONE.hint
        assertEquals(goneHint, DetailFailure.display(goneHint))
        assertEquals(DetailFailure.UNAVAILABLE.hint, DetailFailure.display("untrusted response"))
        assertEquals(DetailFailure.UNAVAILABLE.hint, DetailFailure.display(null))
    }
}
