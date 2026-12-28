package com.crow.module_book.reader.chrome

import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderChromeControllerTest {
    private val controller = ReaderChromeController()

    @Test
    fun controllerStoresExplicitPercentIndependentOfModeAndPage() {
        controller.updateReadingMode(ComicCategories.READER_MODE_STRIPT)
        controller.updateInfoValues(1, 3, 1, 3)
        assertEquals(0, controller.infoPercent)
        controller.updateInfoPercent(42)
        assertEquals(42, controller.infoPercent)
        controller.updateInfoValues(2, 3, 2, 3)
        controller.updateReadingMode(ComicCategories.READER_MODE_PAGE_HORIZONTAL_LTR)
        assertEquals(42, controller.infoPercent)
        controller.updateInfoPercent(7)
        assertEquals(7, controller.infoPercent)
        controller.updateReadingMode(ComicCategories.READER_MODE_STRIPT)
        assertEquals(7, controller.infoPercent)
    }

    @Test
    fun controllerClampsPercentRange() {
        controller.updateInfoPercent(50)
        controller.updateInfoPercent(50)
        assertEquals(50, controller.infoPercent)
        controller.updateInfoPercent(-5)
        assertEquals(0, controller.infoPercent)
        controller.updateInfoPercent(150)
        assertEquals(100, controller.infoPercent)
    }

    @Test
    fun stripSamePagePositionsAndScrollBackAreSymmetric() {
        val forward =
            listOf(0, 250, 500, 750, 1000).map { viewportEnd ->
                stripReadPercent(
                    pagePos = 2,
                    pageOffset = 0,
                    pageSize = 1000,
                    viewportEndOffset = viewportEnd,
                    totalPages = 3,
                )
            }
        assertEquals(listOf(33, 41, 50, 58, 66), forward)
        val backward =
            listOf(1000, 750, 500, 250, 0).map { viewportEnd ->
                stripReadPercent(
                    pagePos = 2,
                    pageOffset = 0,
                    pageSize = 1000,
                    viewportEndOffset = viewportEnd,
                    totalPages = 3,
                )
            }
        assertEquals(forward.reversed(), backward)
    }

    @Test
    fun stripSingleLongPageChangesContinuouslyAndReaches100AtBottom() {
        assertEquals(0, stripReadPercent(1, 0, 1000, 0, 1))
        assertEquals(1, stripReadPercent(1, 0, 1000, 10, 1))
        assertEquals(50, stripReadPercent(1, 0, 1000, 500, 1))
        assertEquals(99, stripReadPercent(1, 0, 1000, 999, 1))
        assertEquals(100, stripReadPercent(1, 0, 1000, 1000, 1))
        assertEquals(50, stripReadPercent(1, -250, 1000, 250, 1))
    }

    @Test
    fun stripLastPageDoesNotReach100BeforeBottomAndBoundarySwitchesChapter() {
        assertEquals(99, stripReadPercent(3, 0, 1000, 999, 3))
        assertEquals(100, stripReadPercent(3, 0, 1000, 1000, 3))
        assertEquals(10, stripReadPercent(1, 0, 1000, 500, 5))
        assertEquals(0, stripReadPercent(1, 0, 1000, 0, 5))
    }

    @Test
    fun stripEmptyHeightFallsBackToCompletedPages() {
        assertEquals(0, stripReadPercent(1, 0, 0, 1000, 3))
        assertEquals(33, stripReadPercent(2, 0, 0, 1000, 3))
        assertEquals(66, stripReadPercent(3, 0, -1, 1000, 3))
    }

    @Test
    fun pagedNormalAndDoubleSpreadUseActualLastPage() {
        assertEquals(33, pagedReadPercent(1, 0, 3))
        assertEquals(66, pagedReadPercent(2, 0, 3))
        assertEquals(100, pagedReadPercent(3, 0, 3))
        assertEquals(20, pagedReadPercent(1, 0, 5))
        assertEquals(100, pagedReadPercent(4, 5, 5))
        assertEquals(40, pagedReadPercent(1, 2, 5))
        assertEquals(0, pagedReadPercent(1, 0, 0))
    }

    @Test
    fun largePageAndTotalDoNotOverflow() {
        assertEquals(100, pagedReadPercent(Int.MAX_VALUE, 0, Int.MAX_VALUE))
        assertEquals(49, pagedReadPercent(Int.MAX_VALUE / 2, 0, Int.MAX_VALUE))
        assertEquals(99, stripReadPercent(Int.MAX_VALUE, 0, Int.MAX_VALUE, 0, Int.MAX_VALUE))
        assertEquals(100, stripReadPercent(Int.MAX_VALUE, 0, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE))
    }
}
