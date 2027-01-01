package com.crow.mangax.model.resp

import org.junit.Assert.assertEquals
import org.junit.Test

class ResultErrorTextTest {
    @Test
    fun officialAppMessageIsOfficial() {
        assertEquals(ResultErrorKind.OFFICIAL, classifyResultError(210, "請到官網更新最新APP"))
        assertEquals(ResultErrorKind.OFFICIAL, classifyResultError(210, "请到官网更新最新 app"))
        assertEquals(ResultErrorKind.OFFICIAL, classifyResultError(210, "官 網 版 A P P 需要更新"))
        assertEquals(ResultErrorKind.OFFICIAL, classifyResultError(500, "官方App版本过旧"))
    }

    @Test
    fun officialKeywordWithoutAppIsRejected() {
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "官网公告：系统维护"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "app 更新失败"))
    }

    @Test
    fun throttleCodeAndMessageAreLimited() {
        assertEquals(ResultErrorKind.LIMITED, classifyResultError(429, ""))
        assertEquals(ResultErrorKind.LIMITED, classifyResultError(500, "请求过于频繁"))
        assertEquals(ResultErrorKind.LIMITED, classifyResultError(500, "訪問頻繁，請稍後再試"))
        assertEquals(ResultErrorKind.LIMITED, classifyResultError(500, "触发限流"))
        assertEquals(ResultErrorKind.LIMITED, classifyResultError(210, "操作频繁"))
    }

    @Test
    fun code210IsNotAlwaysLimited() {
        assertEquals(ResultErrorKind.OFFICIAL, classifyResultError(210, "請到官網更新最新APP"))
        assertEquals(ResultErrorKind.WORK_GONE, classifyResultError(210, "作品已下架"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(210, "其他提示"))
    }

    @Test
    fun goneWorkMessageIsWorkGone() {
        val goneMessage = "該作品已下架或已合并入其他同系列作品。【您可以用作品名稱搜索…】"
        assertEquals(ResultErrorKind.WORK_GONE, classifyResultError(210, goneMessage))
        assertEquals(ResultErrorKind.WORK_GONE, classifyResultError(500, "作品已下架"))
        assertEquals(ResultErrorKind.WORK_GONE, classifyResultError(500, "该作品已合併"))
        assertEquals(ResultErrorKind.WORK_GONE, classifyResultError(210, "作品已合并，搜索失败"))
    }

    @Test
    fun searchAndMergeFailuresAreNotWorkGone() {
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(210, "搜索失败"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(210, "合并失败，请稍后重试"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "搜索及合并失败"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "作品搜索失败"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(210, "搜索结果合并失败"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "作品合併失敗"))
    }

    @Test
    fun unknownMessageIsRejected() {
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, ""))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(500, "服务器内部错误"))
        assertEquals(ResultErrorKind.REJECTED, classifyResultError(210, "未知错误"))
    }
}
