package com.crow.module_book.ui.activity

import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovelReaderVolumeDirectoryPolicyTest {
    @Test
    fun keepsOrderFiltersBlankIdsDeduplicatesAndFallsBackToId() {
        val response =
            NovelChapterResp(
                mList =
                    listOf(
                        NovelChapterResult(id = "v2", name = "第二卷"),
                        NovelChapterResult(id = " ", name = "空卷"),
                        NovelChapterResult(id = null, name = "无编号"),
                        NovelChapterResult(id = "v1", name = " "),
                        NovelChapterResult(id = "v2", name = "重复卷"),
                        NovelChapterResult(id = "v3", name = "第三卷"),
                    ),
                mOffset = 0,
                mTotal = 6,
            )

        val result = selectNovelVolumeDirectory(response, "v2", emptyList())

        assertEquals(
            listOf("v2" to "第二卷", "v1" to "v1", "v3" to "第三卷"),
            result,
        )
    }

    @Test
    fun rejectsNonZeroOffset() {
        val response =
            NovelChapterResp(
                mList = listOf(NovelChapterResult(id = "v1", name = "第一卷")),
                mOffset = 1,
                mTotal = null,
            )

        assertNull(selectNovelVolumeDirectory(response, "v1", emptyList()))
    }

    @Test
    fun rejectsDeclaredTotalThatDiffersFromRawCount() {
        val response =
            NovelChapterResp(
                mList =
                    listOf(
                        NovelChapterResult(id = "v1", name = "第一卷"),
                        NovelChapterResult(id = "v2", name = "第二卷"),
                    ),
                mOffset = 0,
                mTotal = 3,
            )

        assertNull(selectNovelVolumeDirectory(response, "v1", emptyList()))
    }

    @Test
    fun acceptsUndeclaredZeroOrMatchingTotalUsingRawCount() {
        val list =
            listOf(
                NovelChapterResult(id = "v1", name = "第一卷"),
                NovelChapterResult(id = "v1", name = "重复卷"),
                NovelChapterResult(id = "v2", name = "第二卷"),
            )
        val expected = listOf("v1" to "第一卷", "v2" to "第二卷")

        assertEquals(
            expected,
            selectNovelVolumeDirectory(NovelChapterResp(mList = list, mOffset = 0, mTotal = null), "v1", emptyList()),
        )
        assertEquals(
            expected,
            selectNovelVolumeDirectory(NovelChapterResp(mList = list, mOffset = 0, mTotal = 0), "v1", emptyList()),
        )
        assertEquals(
            expected,
            selectNovelVolumeDirectory(NovelChapterResp(mList = list, mOffset = 0, mTotal = 3), "v1", emptyList()),
        )
    }

    @Test
    fun rejectsResponseWithoutCurrentVolume() {
        val response =
            NovelChapterResp(
                mList = listOf(NovelChapterResult(id = "v1", name = "第一卷")),
                mOffset = 0,
                mTotal = 1,
            )

        assertNull(selectNovelVolumeDirectory(response, "v2", emptyList()))
    }

    @Test
    fun rejectsShorterThanValidCacheAndAcceptsEqualOrLonger() {
        val cached = listOf("v1" to "第一卷", "v2" to "第二卷")
        val shorter =
            NovelChapterResp(
                mList = listOf(NovelChapterResult(id = "v1", name = "第一卷")),
                mOffset = 0,
                mTotal = 1,
            )
        val equal =
            NovelChapterResp(
                mList =
                    listOf(
                        NovelChapterResult(id = "v1", name = "第一卷"),
                        NovelChapterResult(id = "v2", name = "第二卷"),
                    ),
                mOffset = 0,
                mTotal = 2,
            )
        val longer =
            NovelChapterResp(
                mList =
                    listOf(
                        NovelChapterResult(id = "v1", name = "第一卷"),
                        NovelChapterResult(id = "v2", name = "第二卷"),
                        NovelChapterResult(id = "v3", name = "第三卷"),
                    ),
                mOffset = 0,
                mTotal = 3,
            )

        assertNull(selectNovelVolumeDirectory(shorter, "v1", cached))
        assertEquals(cached, selectNovelVolumeDirectory(equal, "v1", cached))
        assertEquals(
            listOf("v1" to "第一卷", "v2" to "第二卷", "v3" to "第三卷"),
            selectNovelVolumeDirectory(longer, "v1", cached),
        )
    }

    @Test
    fun ignoresCacheWithoutCurrentVolumeWhenCheckingLength() {
        val staleCache = listOf("old1" to "旧卷", "old2" to "旧卷二", "old3" to "旧卷三")
        val response =
            NovelChapterResp(
                mList = listOf(NovelChapterResult(id = "v1", name = "第一卷")),
                mOffset = 0,
                mTotal = 1,
            )

        assertEquals(
            listOf("v1" to "第一卷"),
            selectNovelVolumeDirectory(response, "v1", staleCache),
        )
    }
}
