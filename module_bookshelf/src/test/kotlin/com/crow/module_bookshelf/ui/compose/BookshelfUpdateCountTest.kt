package com.crow.module_bookshelf.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class BookshelfUpdateCountTest {
    @Test
    fun badgeContent() {
        assertBadge("+1", BookshelfUpdateBadgeKind.EXACT, 1, 1, false)
        assertBadge("+99", BookshelfUpdateBadgeKind.EXACT, 99, 99, false)
        assertBadge("≈1", BookshelfUpdateBadgeKind.ESTIMATED, 1, 1, true)
        assertBadge("≈99", BookshelfUpdateBadgeKind.ESTIMATED, 99, 99, true)
        assertBadge("NEW", BookshelfUpdateBadgeKind.UNKNOWN, null, null, false)
        assertBadge("NEW", BookshelfUpdateBadgeKind.UNKNOWN, null, 0, true)
        assertBadge("NEW", BookshelfUpdateBadgeKind.UNKNOWN, null, -1, false)
    }

    @Test
    fun boundedBadgeKeepsFullCountAndKind() {
        assertBadge("99+", BookshelfUpdateBadgeKind.EXACT, 100, 100, false)
        assertBadge("99+", BookshelfUpdateBadgeKind.ESTIMATED, 100, 100, true)
        assertBadge("99+", BookshelfUpdateBadgeKind.EXACT, Int.MAX_VALUE, Int.MAX_VALUE, false)
        assertBadge("99+", BookshelfUpdateBadgeKind.ESTIMATED, Int.MAX_VALUE, Int.MAX_VALUE, true)
    }

    @Test
    fun numberGapAcceptsSameUnit() {
        assertGap(2, "第12话", "第10话")
        assertGap(2, "１２話", "10话")
        assertGap(2, "第0012卷", "10卷")
        assertGap(2, "008章", "第6章")
        assertGap(3, "第10回", "7回")
        assertGap(2, "００１２", "10")
        assertGap(7, "第2147483647话", "第2147483640话")
        assertGap(1, "第2024话", "第2023话")
        assertGap(1, "第2024话", "第2023話")
        assertGap(1, "第２０２４话", "第２０２３話")
    }

    @Test
    fun numberGapRejectsInvalidInput() {
        assertGap(null, "第12话", "12话")
        assertGap(null, "10话", "第12话")
        assertGap(null, "第12话", "第10章")
        assertGap(null, "12", "10话")
        assertGap(null, "2024-01-01", "2023-12-31")
        assertGap(null, "20240101", "20231231")
        assertGap(null, "２０２４０１０１", "２０２３１２３１")
        assertGap(null, "202401", "202312")
        assertGap(null, "000202401", "000202312")
        assertGap(null, "2024", "2023")
        assertGap(null, "２０２４", "２０２３")
        assertGap(null, "番外12", "第10话")
        assertGap(null, "第-1话", "第-2话")
        assertGap(null, "第1.5话", "第1.0话")
        assertGap(null, " 第12话", "第10话")
        assertGap(null, "第12话 ", "第10话")
        assertGap(null, "第12话x", "第10话")
        assertGap(null, "2147483648", "1")
        assertGap(null, "第2147483648话", "第2147483640话")
        assertGap(null, "第0话", "第0话")
    }

    private fun assertBadge(
        label: String,
        kind: BookshelfUpdateBadgeKind,
        count: Int?,
        updateCount: Int?,
        isEstimated: Boolean,
    ) {
        assertEquals(
            BookshelfUpdateBadgeContent(label, kind, count),
            bookshelfUpdateBadgeContent(updateCount, isEstimated),
        )
    }

    private fun assertGap(
        expected: Int?,
        latest: String,
        read: String,
    ) {
        assertEquals(expected, bookshelfNumberGap(latest, read))
    }
}
