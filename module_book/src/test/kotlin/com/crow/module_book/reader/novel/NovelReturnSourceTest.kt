package com.crow.module_book.reader.novel

import com.crow.module_book.ui.helper.NovelProgressStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelReturnSourceTest {
    private fun progress(
        chapterIndex: Int,
        index: Int = 0,
        offset: Int = 0,
        mode: Int = NovelProgressStore.MODE_SCROLL,
        location: NovelLocation? = NovelLocation(chapterIndex, 0, 0),
    ): NovelProgressStore.Progress =
        NovelProgressStore.Progress(
            chapterIndex = chapterIndex,
            index = index,
            offset = offset,
            mode = mode,
            location = location,
        )

    @Test
    fun recordSourceOnlyOnValidDifferentPlaceJump() {
        val existing = NovelReturnSource("v1", progress(0))
        val settled = progress(2, index = 3, offset = 12, location = NovelLocation(2, 1, 4))
        assertSame(
            existing,
            updateNovelReturnSource(existing, settled, "v1", accountMatches = true, samePlace = true),
        )
        assertSame(
            existing,
            updateNovelReturnSource(existing, settled, "v1", accountMatches = false, samePlace = false),
        )
        assertSame(
            existing,
            updateNovelReturnSource(existing, null, "v1", accountMatches = true, samePlace = false),
        )
        assertEquals(
            NovelReturnSource("v1", settled),
            updateNovelReturnSource(existing, settled, "v1", accountMatches = true, samePlace = false),
        )
        assertNull(novelReturnOrigin(null, "v1", accountMatches = true, samePlace = false))
        assertNull(novelReturnOrigin(settled, "", accountMatches = true, samePlace = false))
        assertNull(novelReturnOrigin(settled, "v1", accountMatches = true, samePlace = true))
        assertEquals(
            NovelReturnSource("v1", settled),
            novelReturnOrigin(settled, "v1", accountMatches = true, samePlace = false),
        )
    }

    @Test
    fun detectSamePlaceForPagedAndScrollTargets() {
        val paged = progress(1, index = 2, mode = NovelProgressStore.MODE_PAGED, location = null)
        assertTrue(isNovelJumpSamePlace(paged, paged.copy(), sameVolume = true))
        assertFalse(isNovelJumpSamePlace(paged, paged.copy(index = 3), sameVolume = true))
        assertFalse(isNovelJumpSamePlace(paged, paged.copy(), sameVolume = false))

        val scroll = progress(1, index = 3, location = NovelLocation(1, 2, 0))
        assertTrue(isNovelJumpSamePlace(scroll, scroll.copy(), sameVolume = true, paragraphCount = 4))
        assertFalse(
            isNovelJumpSamePlace(
                scroll.copy(offset = 8),
                scroll,
                sameVolume = true,
                paragraphCount = 4,
            ),
        )
        assertFalse(
            isNovelJumpSamePlace(
                scroll.copy(location = NovelLocation(1, 2, 5)),
                scroll,
                sameVolume = true,
                paragraphCount = 4,
            ),
        )

        val firstParagraphTarget = progress(1, index = 1, location = null)
        assertTrue(
            isNovelJumpSamePlace(
                progress(1, index = 1, location = NovelLocation(1, 0, 0)),
                firstParagraphTarget,
                sameVolume = true,
                paragraphCount = 4,
            ),
        )

        val atEndTarget = progress(1, index = NovelProgressStore.AT_END, location = null)
        assertTrue(
            isNovelJumpSamePlace(
                progress(1, index = 4, location = NovelLocation(1, 3, 10)),
                atEndTarget,
                sameVolume = true,
                paragraphCount = 4,
                lastParagraphLength = 10,
            ),
        )
        assertFalse(
            isNovelJumpSamePlace(
                progress(1, index = 4, location = NovelLocation(1, 3, 9)),
                atEndTarget,
                sameVolume = true,
                paragraphCount = 4,
                lastParagraphLength = 10,
            ),
        )
    }

    @Test
    fun normalizeInvalidLocationFallsBackToLegacyFields() {
        val paragraphs = listOf("abc", "defg")
        val invalid =
            progress(0, index = 5, offset = 30, location = NovelLocation(0, 9, 0))
        val normalized = normalizeNovelJumpProgress(invalid, paragraphs)
        assertNull(normalized.location)
        assertEquals(5, normalized.index)
        assertEquals(30, normalized.offset)

        val valid = progress(0, index = 2, location = NovelLocation(0, 1, 2))
        assertEquals(valid, normalizeNovelJumpProgress(valid, paragraphs))

        val mismatchedChapter = progress(0, location = NovelLocation(1, 0, 0))
        assertNull(normalizeNovelJumpProgress(mismatchedChapter, paragraphs).location)
    }

    @Test
    fun resolveJumpProgressMatchesTargetWithoutExtraIo() {
        var loads = 0
        val jumpProgress = progress(1, index = 4, mode = NovelProgressStore.MODE_PAGED, location = null)
        val jump = NovelVolumeJump("v2", jumpProgress, consumeReturn = true)
        assertEquals(
            jumpProgress,
            resolveNovelJumpProgress(jump, "v2", switching = true) {
                loads++
                error("不应读取落盘进度")
            },
        )
        assertEquals(0, loads)
        assertNull(
            resolveNovelJumpProgress(null, "v2", switching = true) {
                loads++
                progress(0)
            },
        )
        assertEquals(0, loads)

        val saved = progress(0)
        val mismatched = NovelVolumeJump("v3", jumpProgress)
        assertEquals(
            saved,
            resolveNovelJumpProgress(mismatched, "v2", switching = false) {
                loads++
                saved
            },
        )
        assertEquals(1, loads)
    }

    @Test
    fun consumeReturnOnlyWhenVolumeAndProgressMatch() {
        val source = NovelReturnSource("v1", progress(2))
        assertTrue(matchesNovelReturnSource(source, "v1", progress(2)))
        assertFalse(matchesNovelReturnSource(source, "v2", progress(2)))
        assertFalse(matchesNovelReturnSource(source, "v1", progress(3)))
        assertNull(consumeNovelReturnSource(source, "v1", progress(2)))
        assertSame(source, consumeNovelReturnSource(source, "v2", progress(2)))
        assertSame(source, consumeNovelReturnSource(source, "v1", null))
    }

    @Test
    fun originAppliesOnlyWhenMatchingTargetRenders() {
        val previous = NovelReturnSource("v0", progress(0))
        val origin = NovelReturnSource("v1", progress(2))
        val jump = NovelVolumeJump("v2", progress(1), origin = origin)
        assertSame(previous, resolveNovelReturnSourceAfterRender(previous, null, "v2"))
        assertSame(previous, resolveNovelReturnSourceAfterRender(previous, jump, "v3"))
        assertEquals(origin, resolveNovelReturnSourceAfterRender(previous, jump, "v2"))
    }

    @Test
    fun failedOrOverriddenReturnKeepsSource() {
        val source = NovelReturnSource("v1", progress(2))
        val consume = NovelVolumeJump("v1", progress(2), consumeReturn = true)
        val mismatched = NovelVolumeJump("v1", progress(9), consumeReturn = true)
        assertSame(source, resolveNovelReturnSourceAfterRender(source, mismatched, "v1"))
        assertSame(source, resolveNovelReturnSourceAfterRender(source, consume, "v2"))
        assertSame(
            source,
            resolveNovelReturnSourceAfterRender(source, consume, "v1", progressValid = false),
        )
        assertNull(resolveNovelReturnSourceAfterRender(source, consume, "v1"))
    }
}
