package com.crow.module_book.reader.novel

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelParagraphSelectionTest {
    @Test
    fun pointerOnBoundsUsesHalfOpenInterval() {
        val topLeft = Offset.Zero
        val insideBottomRight = Offset(WIDTH - 0.01f, HEIGHT - 0.01f)
        assertTrue(isPointerInsideBounds(topLeft, WIDTH, HEIGHT))
        assertTrue(isPointerInsideBounds(insideBottomRight, WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(WIDTH.toFloat(), 0f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(0f, HEIGHT.toFloat()), WIDTH, HEIGHT))
    }

    @Test
    fun pointerOutsideBoundsOrNonPositiveSizeIsRejected() {
        assertFalse(isPointerInsideBounds(Offset(-0.01f, 0f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(0f, -0.01f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(WIDTH + 0.01f, 0f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(0f, HEIGHT + 0.01f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset.Zero, 0, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset.Zero, -1, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset.Zero, WIDTH, 0))
    }

    @Test
    fun pointerWithInvalidCoordinateIsRejected() {
        assertFalse(isPointerInsideBounds(Offset(Float.NaN, 0f), WIDTH, HEIGHT))
        assertFalse(isPointerInsideBounds(Offset(0f, Float.POSITIVE_INFINITY), WIDTH, HEIGHT))
    }

    @Test
    fun movementAtTouchSlopBoundaryIsAllowed() {
        val start = Offset(10f, 20f)
        assertFalse(hasMoveExceededSlop(start, start, 5f))
        assertFalse(hasMoveExceededSlop(start, Offset(13f, 24f), 5f))
        assertFalse(hasMoveExceededSlop(start, Offset(15f, 20f), 5f))
        assertFalse(hasMoveExceededSlop(start, Offset(10f, 15f), 5f))
    }

    @Test
    fun movementBeyondTouchSlopIsRejected() {
        val start = Offset(10f, 20f)
        assertTrue(hasMoveExceededSlop(start, Offset(15.01f, 20f), 5f))
        assertTrue(hasMoveExceededSlop(start, Offset(4.99f, 20f), 5f))
        assertTrue(hasMoveExceededSlop(start, Offset(10f, 25.01f), 5f))
        assertTrue(hasMoveExceededSlop(start, Offset(13.01f, 24f), 5f))
    }

    @Test
    fun zeroTouchSlopRejectsAnyMovement() {
        val start = Offset(10f, 20f)
        assertFalse(hasMoveExceededSlop(start, start, 0f))
        assertTrue(hasMoveExceededSlop(start, Offset(10.01f, 20f), 0f))
    }

    @Test
    fun indentPrefixIsStrippedOnlyWhenEnabled() {
        assertEquals("正文", stripNovelParagraphIndent("${INDENT}正文", firstLineIndent = true))
        assertEquals(
            "${INDENT}正文",
            stripNovelParagraphIndent("${INDENT}正文", firstLineIndent = false),
        )
        assertEquals("正文", stripNovelParagraphIndent("正文", firstLineIndent = true))
        assertEquals("正文", stripNovelParagraphIndent("正文", firstLineIndent = false))
    }

    @Test
    fun extraFullWidthAndAsciiSpacesArePreserved() {
        assertEquals(
            "${INDENT}正文",
            stripNovelParagraphIndent("$INDENT${INDENT}正文", firstLineIndent = true),
        )
        assertEquals(
            "  正文  ",
            stripNovelParagraphIndent("$INDENT  正文  ", firstLineIndent = true),
        )
        assertEquals(
            "${INDENT}正文\t$INDENT",
            stripNovelParagraphIndent("$INDENT${INDENT}正文\t$INDENT", firstLineIndent = true),
        )
        assertEquals(
            "$INDENT${INDENT}正文",
            stripNovelParagraphIndent("$INDENT${INDENT}正文", firstLineIndent = false),
        )
    }

    @Test
    fun multilineTextOnlyLosesTheLeadingLayoutIndent() {
        assertEquals(
            "第一段\n${INDENT}第二段\n  第三段",
            stripNovelParagraphIndent(
                "${INDENT}第一段\n${INDENT}第二段\n  第三段",
                firstLineIndent = true,
            ),
        )
        assertEquals(
            "第一段\n${INDENT}第二段",
            stripNovelParagraphIndent("第一段\n${INDENT}第二段", firstLineIndent = true),
        )
        assertEquals(
            "\n${INDENT}正文",
            stripNovelParagraphIndent("\n${INDENT}正文", firstLineIndent = true),
        )
    }

    @Test
    fun indentOnlyTextLosesOnePrefixPair() {
        assertEquals(INDENT, stripNovelParagraphIndent("$INDENT$INDENT", firstLineIndent = true))
        assertEquals("", stripNovelParagraphIndent(INDENT, firstLineIndent = true))
        assertEquals(
            "$INDENT$INDENT",
            stripNovelParagraphIndent("$INDENT$INDENT", firstLineIndent = false),
        )
    }

    private companion object {
        const val WIDTH = 100
        const val HEIGHT = 50
        const val INDENT = "\u3000\u3000"
    }
}
