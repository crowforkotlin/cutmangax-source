package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.ui.viewmodel.resolveComicChapterGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterLocationTest {
    @Test
    fun restoresDistinctGroupsWhenPathsCollideWithKeys() {
        val groups =
            linkedMapOf(
                "alias" to Group(mCount = 210, mPathWord = "target"),
                "target" to Group(mCount = 250),
            ).entries.map { chapterGroupKey(it) to it.value.mCount }
        assertEquals(ChapterLocation("alias", 0, 1), restoreChapterLocation(groups, "alias", 1))
        assertEquals(ChapterLocation("target", 1, 2), restoreChapterLocation(groups, "target", 2))
    }

    @Test
    fun prefersRealKeyOverAlias() {
        val groups =
            mapOf(
                "other" to Group(mCount = 200, mPathWord = "target"),
                "target" to Group(mCount = 1),
            )
        assertEquals("target", resolveComicChapterGroup(groups, "target"))
    }

    @Test
    fun resolvesValidPathAndFallsBackForEmptyGroups() {
        val groups =
            mapOf(
                "empty" to Group(),
                "key" to Group(mCount = 10, mPathWord = "path"),
                "big" to Group(mCount = 20),
            )
        assertEquals("key", resolveComicChapterGroup(groups, "path"))
        assertEquals("big", resolveComicChapterGroup(groups, "empty"))
        assertEquals("big", resolveComicChapterGroup(groups, ""))
        assertEquals("big", resolveComicChapterGroup(groups, "missing"))
    }

    @Test
    fun preservesRequestWithoutValidGroups() {
        assertEquals("missing", resolveComicChapterGroup(mapOf("empty" to Group()), "missing"))
        assertEquals("", resolveComicChapterGroup(emptyMap(), ""))
    }

    @Test
    fun retriesFirstPageOnlyForInvalidLaterPages() {
        assertEquals(true, needsFirstChapterPage(1, 100, false))
        assertEquals(true, needsFirstChapterPage(1, 200, true))
        assertEquals(false, needsFirstChapterPage(0, 0, true))
        assertEquals(false, needsFirstChapterPage(1, 200, false))
    }

    @Test
    fun countsPagesAtBoundaries() {
        assertEquals(1, chapterPageCount(0))
        assertEquals(1, chapterPageCount(100))
        assertEquals(2, chapterPageCount(101))
        assertEquals(21474837, chapterPageCount(Int.MAX_VALUE))
    }

    @Test
    fun restoresGroupByPathAndPageAfterReordering() {
        val groups = listOf("default" to 120, "volume" to 250)
        assertEquals(ChapterLocation("volume", 1, 2), restoreChapterLocation(groups, "volume", 2))
        assertEquals(ChapterLocation("volume", 0, 2), restoreChapterLocation(groups.reversed(), "volume", 2))
    }

    @Test
    fun fallsBackWhenGroupOrPageDisappears() {
        val groups = listOf("default" to 101, "volume" to 100)
        assertEquals(ChapterLocation("default", 0, 0), restoreChapterLocation(groups, "missing", 1))
        assertEquals(ChapterLocation("volume", 1, 0), restoreChapterLocation(groups, "volume", 1))
        assertEquals(ChapterLocation("default", 0, 0), restoreChapterLocation(emptyList(), "volume", 3))
        assertEquals(ChapterLocation("default", 0, 0), restoreChapterLocation(groups, "default", -1))
        assertEquals(ChapterLocation("volume", 1, 0), restoreChapterLocation(listOf("default" to 0, "volume" to 101), "default", 1))
    }

    @Test
    fun fallsBackToDefaultForBlankKeyAndPath() {
        assertEquals("path", chapterGroupKey(linkedMapOf("" to Group(mCount = 1, mPathWord = "path")).entries.single()))
        val manualGroups =
            linkedMapOf(
                "" to Group(mCount = 101),
                "big" to Group(mCount = 500),
            )
        val manualKey = chapterGroupKey(manualGroups.entries.first())
        assertEquals("default", manualKey)
        assertEquals("default", resolveComicChapterGroup(manualGroups, manualKey))
        val groups =
            linkedMapOf(
                "" to Group(mCount = 101),
                "volume" to Group(mCount = 100),
            ).entries.map { chapterGroupKey(it) to it.value.mCount }
        assertEquals(ChapterLocation("default", 0, 1), restoreChapterLocation(groups, "", 1))
        assertEquals(ChapterLocation("default", 0, 1), restoreChapterLocation(groups, "   ", 1))
        assertEquals(ChapterLocation("default", 0, 1), restoreChapterLocation(groups, "default", 1))
        assertEquals(ChapterLocation("default", 0, 0), restoreChapterLocation(groups, "default", 2))
        assertEquals(ChapterLocation("default", 0, 0), restoreChapterLocation(groups, null, 1))
        val rawBlankGroups = listOf("   " to 101, "big" to 500)
        assertEquals(ChapterLocation("default", 0, 1), restoreChapterLocation(rawBlankGroups, "default", 1))
    }

    @Test
    fun doesNotCarryEmptyGroupPageToAnotherGroupWithSameKey() {
        val groups =
            linkedMapOf(
                "" to Group(mCount = 0, mPathWord = "target"),
                "target" to Group(mCount = 201),
            ).entries.map { chapterGroupKey(it) to it.value.mCount }
        assertEquals(ChapterLocation("target", 1, 0), restoreChapterLocation(groups, "target", 1))
    }

    @Test
    fun skipsCorruptedCountsWhenRestoring() {
        val groups = listOf("broken" to -3, "volume" to 201)
        assertEquals(ChapterLocation("volume", 1, 0), restoreChapterLocation(groups, "broken", 2))
        assertEquals(ChapterLocation("broken", 0, 0), restoreChapterLocation(listOf("broken" to -3), "broken", 2))
    }

    @Test
    fun restoresBlankKeyPathAndDefaultWithoutChoosingLargerGroup() {
        val pathGroups =
            linkedMapOf(
                "" to Group(mCount = 101, mPathWord = "path"),
                "big" to Group(mCount = 500),
            )
        val pathLocation =
            restoreChapterLocation(
                pathGroups.entries.map { chapterGroupKey(it) to it.value.mCount },
                "path",
                1,
            )
        assertEquals(ChapterLocation("path", 0, 1), pathLocation)
        assertEquals("path", resolveComicChapterGroup(pathGroups, pathLocation.group))

        val defaultGroups =
            linkedMapOf(
                "" to Group(mCount = 201),
                "big" to Group(mCount = 500),
            )
        val defaultLocation =
            restoreChapterLocation(
                defaultGroups.entries.map { chapterGroupKey(it) to it.value.mCount },
                "default",
                1,
            )
        assertEquals(ChapterLocation("default", 0, 1), defaultLocation)
        assertEquals("default", resolveComicChapterGroup(defaultGroups, defaultLocation.group))
    }

    @Test
    fun fallsBackToMostChaptersIncludingBlankKeyGroupAndPreservesMissingRequest() {
        val groups =
            linkedMapOf(
                "" to Group(mCount = 300, mPathWord = "path"),
                "big" to Group(mCount = 200),
            )
        assertEquals("path", resolveComicChapterGroup(groups, "missing"))
        assertEquals("path", resolveComicChapterGroup(groups, ""))
        assertEquals(
            "default",
            resolveComicChapterGroup(mapOf("" to Group(mCount = 5), "empty" to Group()), "missing"),
        )
        assertEquals(
            "missing",
            resolveComicChapterGroup(mapOf("" to Group(), "empty" to Group(mCount = 0)), "missing"),
        )
    }
}
