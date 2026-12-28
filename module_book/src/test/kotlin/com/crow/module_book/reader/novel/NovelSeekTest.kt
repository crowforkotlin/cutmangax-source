package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovelSeekTest {
    @Test
    fun stopCountCoversRangeAndEmpty() {
        assertEquals(0, novelSeekStopCount(NovelSeekScope.CHAPTER, true, 0, 0, 0))
        assertEquals(1, novelSeekStopCount(NovelSeekScope.CHAPTER, true, 1, 4, 4))
        assertEquals(5, novelSeekStopCount(NovelSeekScope.CHAPTER, true, 5, 4, 4))
        assertEquals(0, novelSeekStopCount(NovelSeekScope.CHAPTER, false, 0, 0, 0))
        assertEquals(2, novelSeekStopCount(NovelSeekScope.CHAPTER, false, 0, 1, 1))
        assertEquals(5, novelSeekStopCount(NovelSeekScope.CHAPTER, false, 0, 4, 4))
        assertEquals(1, novelSeekStopCount(NovelSeekScope.VOLUME, false, 0, 4, 1))
        assertEquals(4, novelSeekStopCount(NovelSeekScope.VOLUME, true, 5, 4, 4))
    }

    @Test
    fun previewHandlesBoundsNaNAndSingleStop() {
        assertNull(novelSeekPreview(NovelSeekScope.CHAPTER, 0f, true, 0, 0, 0))
        assertNull(novelSeekPreview(NovelSeekScope.VOLUME, 0f, false, 0, 4, 0))
        assertEquals(NovelSeekPreview(0, 1, 100), novelSeekPreview(NovelSeekScope.CHAPTER, 0f, true, 1, 4, 4))
        assertEquals(NovelSeekPreview(0, 1, 100), novelSeekPreview(NovelSeekScope.VOLUME, 0f, false, 0, 4, 1))

        assertEquals(NovelSeekPreview(5, 11, 50), novelSeekPreview(NovelSeekScope.CHAPTER, 5f, true, 11, 4, 4))
        assertEquals(0, novelSeekPreview(NovelSeekScope.CHAPTER, -3f, true, 11, 4, 4)?.stop)
        assertEquals(10, novelSeekPreview(NovelSeekScope.CHAPTER, 99f, true, 11, 4, 4)?.stop)
        assertEquals(100, novelSeekPreview(NovelSeekScope.CHAPTER, 99f, true, 11, 4, 4)?.percent)
        assertEquals(0, novelSeekPreview(NovelSeekScope.CHAPTER, Float.NaN, true, 11, 4, 4)?.stop)
        assertEquals(10, novelSeekPreview(NovelSeekScope.CHAPTER, Float.POSITIVE_INFINITY, true, 11, 4, 4)?.stop)
        assertEquals(0, novelSeekPreview(NovelSeekScope.CHAPTER, Float.NEGATIVE_INFINITY, true, 11, 4, 4)?.stop)
    }

    @Test
    fun scrollPreviewMapsTitleParagraphAndEnd() {
        assertNull(novelSeekPreview(NovelSeekScope.CHAPTER, 0f, false, 0, 0, 4))
        assertEquals(NovelSeekPreview(0, 5, 0), novelSeekPreview(NovelSeekScope.CHAPTER, 0f, false, 0, 4, 4))
        assertEquals(NovelSeekPreview(1, 5, 25), novelSeekPreview(NovelSeekScope.CHAPTER, 1f, false, 0, 4, 4))
        assertEquals(NovelSeekPreview(4, 5, 100), novelSeekPreview(NovelSeekScope.CHAPTER, 99f, false, 0, 4, 4))
        assertEquals(NovelSeekPreview(0, 2, 0), novelSeekPreview(NovelSeekScope.CHAPTER, 0f, false, 0, 1, 4))
        assertEquals(NovelSeekPreview(1, 2, 100), novelSeekPreview(NovelSeekScope.CHAPTER, 1f, false, 0, 1, 4))
        assertEquals(0, novelSeekPreview(NovelSeekScope.CHAPTER, Float.NaN, false, 0, 4, 4)?.stop)
    }

    @Test
    fun targetConversionKeepsOriginAndHandlesCrossChapter() {
        assertNull(novelSeekTarget(NovelSeekScope.CHAPTER, 0f, 2, true, 0, 3, 5))
        assertNull(novelSeekTarget(NovelSeekScope.CHAPTER, 0f, 2, false, 0, 0, 5))
        assertNull(novelSeekTarget(NovelSeekScope.VOLUME, 0f, 0, false, 0, 3, 1))

        assertEquals(
            NovelSeekTarget(NovelSeekScope.CHAPTER, 2, 2, pageIndex = 5),
            novelSeekTarget(NovelSeekScope.CHAPTER, 8f, 2, true, 6, 3, 5),
        )
        assertEquals(
            NovelSeekTarget(NovelSeekScope.CHAPTER, 1, 1, itemIndex = 2),
            novelSeekTarget(NovelSeekScope.CHAPTER, 2f, 1, false, 0, 3, 5),
        )
        assertEquals(3, novelSeekTarget(NovelSeekScope.CHAPTER, 9f, 1, false, 0, 3, 5)?.itemIndex)
        assertEquals(
            NovelSeekTarget(NovelSeekScope.VOLUME, 1, 4),
            novelSeekTarget(NovelSeekScope.VOLUME, 4f, 1, false, 0, 3, 5),
        )
    }
}
