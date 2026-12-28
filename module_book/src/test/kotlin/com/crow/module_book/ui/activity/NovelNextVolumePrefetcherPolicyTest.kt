package com.crow.module_book.ui.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelNextVolumePrefetcherPolicyTest {
    private fun request(
        volumeIds: List<String> = listOf("v1", "v2", "v3"),
        volumeId: String = "v1",
        chapterIndex: Int = 2,
        chapterCount: Int = 3,
        singleChapterTail: Boolean = false,
        foreground: Boolean = true,
        offlineOnly: Boolean = false,
        busy: Boolean = false,
    ) = NovelPrefetchRequest(
        account = "a",
        pathword = "book",
        volumeId = volumeId,
        volumeIds = volumeIds,
        chapterIndex = chapterIndex,
        chapterCount = chapterCount,
        singleChapterTail = singleChapterTail,
        foreground = foreground,
        offlineOnly = offlineOnly,
        busy = busy,
    )

    @Test
    fun nextVolumeResolvesOnlyAdjacentDirectoryEntry() {
        assertEquals("v2", resolveNextNovelVolumeId(listOf("v1", "v2", "v3"), "v1"))
        assertNull(resolveNextNovelVolumeId(listOf("v1", "v2"), "v2"))
        assertNull(resolveNextNovelVolumeId(listOf("v1"), "missing"))
        assertNull(resolveNextNovelVolumeId(listOf("v1", " "), "v1"))
        assertNull(resolveNextNovelVolumeId(emptyList(), "v1"))
    }

    @Test
    fun boundaryRequiresLastChapterAndSingleChapterTail() {
        assertTrue(isNovelPrefetchBoundary(2, 3, false))
        assertFalse(isNovelPrefetchBoundary(1, 3, false))
        assertFalse(isNovelPrefetchBoundary(0, 1, false))
        assertTrue(isNovelPrefetchBoundary(0, 1, true))
        assertFalse(isNovelPrefetchBoundary(0, 0, true))
    }

    @Test
    fun singleChapterTailUsesParagraphIndexAndConservativePagedFallback() {
        // 统一位置的段落下标从 0 起，直接按总段数后 1/3 阈值判定。
        assertFalse(isNovelSingleChapterTail(10, 0, 0, false))
        assertFalse(isNovelSingleChapterTail(10, 6, 0, false))
        assertTrue(isNovelSingleChapterTail(10, 7, 0, false))
        assertFalse(isNovelSingleChapterTail(1, 0, 0, false))
        // 分页模式按段落下标判定，页码 3 不再单独触发下载。
        assertFalse(isNovelSingleChapterTail(10, 1, 3, true))
        assertFalse(isNovelSingleChapterTail(10, 6, 3, true))
        assertTrue(isNovelSingleChapterTail(10, 7, 0, true))
        // 分页无位置时保守不取，避免把页号当正文进度。
        assertFalse(isNovelSingleChapterTail(10, null, 3, true))
        assertFalse(isNovelSingleChapterTail(10, null, 9, true))
        assertFalse(isNovelSingleChapterTail(10, -1, 3, true))
        // 滚动无位置时退回旧条目下标；非法位置同样按无位置处理。
        assertFalse(isNovelSingleChapterTail(10, null, 0, false))
        assertFalse(isNovelSingleChapterTail(10, null, 6, false))
        assertTrue(isNovelSingleChapterTail(10, null, 7, false))
        assertTrue(isNovelSingleChapterTail(1, null, 1, false))
        assertTrue(isNovelSingleChapterTail(10, -1, 7, false))
        assertFalse(isNovelSingleChapterTail(0, 3, 3, false))
        // 兼容旧调用：无位置滚动退回旧条目下标，分页无位置保守不取。
        assertTrue(isNovelSingleChapterTail(10, 7, false))
        assertFalse(isNovelSingleChapterTail(10, 3, true))
    }

    @Test
    fun networkFetchRequiresNonOfflineUnmeteredAndMemory() {
        assertTrue(canFetchNovelPrefetchOverNetwork(false, true, true))
        assertFalse(canFetchNovelPrefetchOverNetwork(true, true, true))
        assertFalse(canFetchNovelPrefetchOverNetwork(false, false, true))
        assertFalse(canFetchNovelPrefetchOverNetwork(false, true, false))
    }

    @Test
    fun memoryHeadroomHonorsLowMemoryAndMinimum() {
        val total = 1_000_000_000L
        assertFalse(hasNovelPrefetchMemoryHeadroom(500_000_000L, total, true))
        assertFalse(hasNovelPrefetchMemoryHeadroom(49_999_999L, total, false))
        assertTrue(hasNovelPrefetchMemoryHeadroom(50_000_000L, total, false))
        assertFalse(hasNovelPrefetchMemoryHeadroom(0L, total, false))
    }

    @Test
    fun actionCancelsWhenForegroundTargetOrConditionsInvalid() {
        val valid = request()
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(valid.copy(foreground = false), true, null, null, null),
        )
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(valid.copy(offlineOnly = true), true, null, null, null),
        )
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(valid.copy(busy = true), true, null, null, null),
        )
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(valid, false, null, null, null),
        )
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(request(chapterIndex = 1), true, null, null, null),
        )
        assertEquals(
            NovelPrefetchAction.CANCEL_RELEASE,
            decideNovelPrefetchAction(request(volumeId = "v3"), true, null, null, null),
        )
    }

    @Test
    fun actionDedupesActiveCandidateAndHandledKeys() {
        val valid = request()
        val key = novelPrefetchKey("a", "book", "v1", "v2")
        assertEquals(NovelPrefetchAction.START, decideNovelPrefetchAction(valid, true, null, null, null))
        assertEquals(NovelPrefetchAction.KEEP, decideNovelPrefetchAction(valid, true, key, null, null))
        assertEquals(NovelPrefetchAction.KEEP, decideNovelPrefetchAction(valid, true, null, key, null))
        assertEquals(NovelPrefetchAction.SKIP, decideNovelPrefetchAction(valid, true, null, null, key))
        val other = novelPrefetchKey("a", "book", "v1", "v3")
        assertEquals(NovelPrefetchAction.START, decideNovelPrefetchAction(valid, true, null, null, other))
    }

    @Test
    fun keyIsTypeSafeAndSeparatesAccountBookAndVolume() {
        val key = novelPrefetchKey("a", "book", "v1", "v2")
        assertEquals(NovelPrefetchKey("a", "book", "v1", "v2"), key)
        assertFalse(key == novelPrefetchKey("b", "book", "v1", "v2"))
        assertFalse(key == novelPrefetchKey("a", "other", "v1", "v2"))
        assertFalse(key == novelPrefetchKey("a", "book", "v0", "v2"))
        assertFalse(key == novelPrefetchKey("a", "book", "v1", "v3"))
        // 类型安全键按字段比较，字段内含换行也不会像拼接字符串那样串位碰撞。
        assertFalse(
            novelPrefetchKey("a\nb", "book", "v1", "v2") ==
                novelPrefetchKey("a", "b\nbook", "v1", "v2"),
        )
    }

    @Test
    fun candidateUseRequiresMatchingIdentityAndNoLocalCache() {
        assertTrue(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "book", "v2", false, true, false),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "book", "v2", true, true, false),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "book", "v2", false, true, true),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "b", "book", "v2", false, true, false),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "book", "v3", false, true, false),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "other", "v2", false, true, false),
        )
        assertFalse(
            canUseNovelPrefetchCandidate("a", "book", "v2", "a", "book", "v2", false, false, false),
        )
    }
}
