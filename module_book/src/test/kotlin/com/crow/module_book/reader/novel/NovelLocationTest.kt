package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelLocationTest {
    private fun pages(vararg starts: NovelPageStart): List<NovelPage> =
        starts.map { start -> NovelPage(columns = emptyList(), start = start) }

    private fun lineMetrics(
        lineCount: Int,
        charsPerLine: Int,
        lineHeight: Float,
    ): NovelParagraphMetrics {
        val lines = ArrayList<NovelLineMetrics>(lineCount)
        for (index in 0 until lineCount) {
            val start = index * charsPerLine
            lines +=
                NovelLineMetrics(
                    top = index * lineHeight,
                    height = lineHeight,
                    start = start,
                    end = start + charsPerLine,
                )
        }
        return NovelParagraphMetrics(lineCount * lineHeight, lines)
    }

    @Test
    fun locationOrdersByChapterThenParagraphThenCharOffset() {
        val a = NovelLocation(1, 2, 3)
        val b = NovelLocation(1, 2, 4)
        val c = NovelLocation(1, 3, 0)
        val d = NovelLocation(2, 0, 0)
        assertTrue(a < b)
        assertTrue(b < c)
        assertTrue(c < d)
        assertEquals(0, a.compareTo(NovelLocation(1, 2, 3)))
    }

    @Test
    fun pagedRestoreResolvesUnifiedLocationAcrossLayoutChanges() {
        val pages =
            pages(
                NovelPageStart(0, 0),
                NovelPageStart(0, 40),
                NovelPageStart(0, 80),
                NovelPageStart(1, 0),
                NovelPageStart(2, 5),
            )

        fun resolve(
            restore: NovelRestore?,
            chapterIndex: Int = 1,
            initialPage: Int = 0,
        ): Int = NovelRestoreResolver.resolvePagedPage(pages, restore, chapterIndex, initialPage)

        assertEquals(1, resolve(NovelRestore(1, location = NovelLocation(1, 0, 40))))
        assertEquals(1, resolve(NovelRestore(1, location = NovelLocation(1, 0, 79))))
        assertEquals(2, resolve(NovelRestore(1, location = NovelLocation(1, 0, 80))))
        assertEquals(3, resolve(NovelRestore(1, location = NovelLocation(1, 1, 0))))
        assertEquals(3, resolve(NovelRestore(1, location = NovelLocation(1, 2, 0))))
        assertEquals(4, resolve(NovelRestore(1, location = NovelLocation(1, 2, 5))))
        assertEquals(4, resolve(NovelRestore(1, location = NovelLocation(1, 9, 999))))

        // 章末哨兵与旧页号兼容
        assertEquals(4, resolve(NovelRestore(1, atEnd = true)))
        assertEquals(2, resolve(NovelRestore(1, legacyPageIndex = 2)))
        assertEquals(4, resolve(NovelRestore(1, legacyPageIndex = -1)))
        assertEquals(4, resolve(NovelRestore(1, legacyPageIndex = 99)))
        assertEquals(4, resolve(NovelRestore(1, legacyPageIndex = -5)))

        // 无恢复请求时兼容旧 initialPage
        assertEquals(2, resolve(null, initialPage = 2))
        assertEquals(4, resolve(null, initialPage = -1))
        assertEquals(4, resolve(null, initialPage = 99))

        // 位置章节不匹配时回退到旧页号/初始页
        assertEquals(
            2,
            resolve(
                NovelRestore(1, location = NovelLocation(2, 0, 0), legacyPageIndex = 2),
            ),
        )
    }

    @Test
    fun mapperHandlesVeryLongParagraphAndClampsBounds() {
        val metrics = lineMetrics(lineCount = 50, charsPerLine = 30, lineHeight = 20f)
        assertEquals(0, NovelLocationMapper.charOffsetAtY(metrics, 0f, rawLength = 1500))
        assertEquals(0, NovelLocationMapper.charOffsetAtY(metrics, 19f, rawLength = 1500))
        assertEquals(30, NovelLocationMapper.charOffsetAtY(metrics, 20f, rawLength = 1500))
        assertEquals(30, NovelLocationMapper.charOffsetAtY(metrics, 25f, rawLength = 1500))
        assertEquals(1470, NovelLocationMapper.charOffsetAtY(metrics, 999f, rawLength = 1500))
        assertEquals(1470, NovelLocationMapper.charOffsetAtY(metrics, 5000f, rawLength = 1500))

        assertEquals(0f, NovelLocationMapper.lineTopForChar(metrics, 0, rawLength = 1500), 0f)
        assertEquals(0f, NovelLocationMapper.lineTopForChar(metrics, 29, rawLength = 1500), 0f)
        assertEquals(20f, NovelLocationMapper.lineTopForChar(metrics, 30, rawLength = 1500), 0f)
        assertEquals(20f, NovelLocationMapper.lineTopForChar(metrics, 31, rawLength = 1500), 0f)
        assertEquals(980f, NovelLocationMapper.lineTopForChar(metrics, 1499, rawLength = 1500), 0f)
        assertEquals(980f, NovelLocationMapper.lineTopForChar(metrics, 1500, rawLength = 1500), 0f)
    }

    @Test
    fun scrollRestoreUsesLineLayoutForLongParagraphAndKeepsLocationAcrossReflow() {
        val paragraphs = listOf("短", "长".repeat(100), "末")
        val normalMetrics: (Int) -> NovelParagraphMetrics = { index ->
            when (index) {
                0 -> lineMetrics(lineCount = 1, charsPerLine = 1, lineHeight = 20f)
                1 -> lineMetrics(lineCount = 10, charsPerLine = 10, lineHeight = 20f)
                else -> lineMetrics(lineCount = 1, charsPerLine = 1, lineHeight = 20f)
            }
        }
        val largerMetrics: (Int) -> NovelParagraphMetrics = { index ->
            when (index) {
                0 -> lineMetrics(lineCount = 1, charsPerLine = 1, lineHeight = 30f)
                1 -> lineMetrics(lineCount = 10, charsPerLine = 10, lineHeight = 30f)
                else -> lineMetrics(lineCount = 1, charsPerLine = 1, lineHeight = 30f)
            }
        }

        val longRestore =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = NovelRestore(chapterIndex = 1, location = NovelLocation(1, 1, 35)),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = normalMetrics,
            )
        // 段落 1 -> LazyColumn 条目 2；字符 35 在第 4 行（行首 30），行顶 60
        assertEquals(2, longRestore.itemIndex)
        assertEquals(60, longRestore.offsetPx)
        assertEquals(NovelLocation(1, 1, 35), longRestore.location)

        // 字号变大后按同一统一位置重新计算行顶，不退回段首/页首
        val reflowed =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = null,
                chapterIndex = 1,
                anchorLocation = NovelLocation(1, 1, 35),
                sameChapterReflow = true,
                metricsOf = largerMetrics,
            )
        assertEquals(2, reflowed.itemIndex)
        assertEquals(90, reflowed.offsetPx)
        assertEquals(NovelLocation(1, 1, 35), reflowed.location)

        val chapterStart =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = NovelRestore(chapterIndex = 1, location = NovelLocation(1, 0, 0)),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = normalMetrics,
            )
        assertEquals(0, chapterStart.itemIndex)
        assertEquals(0, chapterStart.offsetPx)
        assertEquals(NovelLocation(1, 0, 0), chapterStart.location)

        val paragraphStart =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = NovelRestore(chapterIndex = 1, location = NovelLocation(1, 1, 0)),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = normalMetrics,
            )
        assertEquals(2, paragraphStart.itemIndex)
        assertEquals(0, paragraphStart.offsetPx)
        assertEquals(NovelLocation(1, 1, 0), paragraphStart.location)

        val atEnd =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore = NovelRestore(chapterIndex = 1, atEnd = true),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = normalMetrics,
            )
        assertEquals(3, atEnd.itemIndex)
        assertEquals(0, atEnd.offsetPx)
        assertEquals(NovelLocation(1, 2, 0), atEnd.location)
    }

    @Test
    fun scrollRestorePreservesPixelsOnlyOnTheSavedParagraphAndLine() {
        val location = NovelLocation(1, 10, 38)
        val saved = NovelRestore(1, location, legacyScrollItemIndex = 11, legacyScrollOffset = 195)
        val paragraphs = List(11) { "字".repeat(95) }

        fun resolve(
            pending: NovelRestore,
            reflow: Boolean = false,
            charsPerLine: Int = 19,
        ) = NovelScrollResolver.resolveTarget(
            paragraphs = paragraphs,
            restore = pending,
            chapterIndex = 1,
            anchorLocation = null,
            sameChapterReflow = reflow,
            metricsOf = { lineMetrics(5, charsPerLine, 80f) },
        )

        assertEquals(NovelScrollTarget(11, 195, location), resolve(saved))
        assertEquals(160, resolve(saved.copy(legacyScrollItemIndex = 10)).offsetPx)
        assertEquals(160, resolve(saved.copy(legacyScrollOffset = 125)).offsetPx)
        assertEquals(160, resolve(saved.copy(legacyScrollOffset = -1)).offsetPx)
        assertEquals(160, resolve(saved, reflow = true).offsetPx)
        assertEquals(80, resolve(saved, charsPerLine = 21).offsetPx)
        val end = saved.copy(location = NovelLocation(1, 10, 76), legacyScrollOffset = Int.MAX_VALUE)
        assertEquals(320, resolve(end).offsetPx)
    }

    @Test
    fun firstParagraphAndChapterTitleAreDifferentScrollPositions() {
        val start = NovelLocation(1, 0, 0)

        fun resolve(item: Int) =
            NovelScrollResolver.resolveTarget(
                paragraphs = listOf("开头"),
                restore = NovelRestore(1, start, legacyScrollItemIndex = item, legacyScrollOffset = 12),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = { lineMetrics(1, 2, 40f) },
            )

        assertEquals(NovelScrollTarget(0, 0, start), resolve(0))
        assertEquals(NovelScrollTarget(1, 12, start), resolve(1))
    }

    @Test
    fun legacyScrollProgressKeepsPixelOffsetAndDerivesCharOffset() {
        val paragraphs = listOf("短", "长".repeat(100), "末")
        val metrics: (Int) -> NovelParagraphMetrics = { index ->
            if (index == 1) {
                lineMetrics(lineCount = 10, charsPerLine = 10, lineHeight = 20f)
            } else {
                lineMetrics(lineCount = 1, charsPerLine = 1, lineHeight = 20f)
            }
        }
        val legacy =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore =
                    NovelRestore(
                        chapterIndex = 1,
                        location = null,
                        legacyScrollItemIndex = 2,
                        legacyScrollOffset = 65,
                    ),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = metrics,
            )
        // 旧条目下标 2 对应段落 1；65px 落在第 4 行（行首 60，字符 30）
        assertEquals(2, legacy.itemIndex)
        assertEquals(65, legacy.offsetPx)
        assertEquals(NovelLocation(1, 1, 30), legacy.location)

        val legacyTitle =
            NovelScrollResolver.resolveTarget(
                paragraphs = paragraphs,
                restore =
                    NovelRestore(
                        chapterIndex = 1,
                        location = null,
                        legacyScrollItemIndex = 0,
                        legacyScrollOffset = 0,
                    ),
                chapterIndex = 1,
                anchorLocation = null,
                sameChapterReflow = false,
                metricsOf = metrics,
            )
        assertEquals(0, legacyTitle.itemIndex)
        assertEquals(NovelLocation(1, 0, 0), legacyTitle.location)
    }

    @Test
    fun contentAndLayoutKeysInvalidateWhenContentOrTypographyChanges() {
        val contentA = novelContentKey(listOf("第一段", "第二段"))
        val contentASame = novelContentKey(listOf("第一段", "第二段"))
        val contentB = novelContentKey(listOf("第一段", "改过的第二段"))
        assertEquals(contentA, contentASame)
        assertNotEquals(contentA, contentB)

        val base =
            novelLayoutKey(
                columnWidthPx = 800,
                columnHeightPx = 1200,
                columns = 1,
                fontSize = 18,
                lineHeightPercent = 180,
                paragraphSpacing = 10,
                sidePadding = 18,
                firstLineIndent = true,
                justify = true,
                fontFamilyId = 1,
                density = 2.5f,
                fontScale = 1f,
            )
        assertEquals(
            base,
            novelLayoutKey(
                columnWidthPx = 800,
                columnHeightPx = 1200,
                columns = 1,
                fontSize = 18,
                lineHeightPercent = 180,
                paragraphSpacing = 10,
                sidePadding = 18,
                firstLineIndent = true,
                justify = true,
                fontFamilyId = 1,
                density = 2.5f,
                fontScale = 1f,
            ),
        )
        assertNotEquals(
            base,
            novelLayoutKey(
                columnWidthPx = 800,
                columnHeightPx = 1200,
                columns = 2,
                fontSize = 18,
                lineHeightPercent = 180,
                paragraphSpacing = 10,
                sidePadding = 18,
                firstLineIndent = true,
                justify = true,
                fontFamilyId = 1,
                density = 2.5f,
                fontScale = 1f,
            ),
        )
        assertNotEquals(
            base,
            novelLayoutKey(
                columnWidthPx = 800,
                columnHeightPx = 1200,
                columns = 1,
                fontSize = 20,
                lineHeightPercent = 180,
                paragraphSpacing = 10,
                sidePadding = 18,
                firstLineIndent = true,
                justify = true,
                fontFamilyId = 1,
                density = 2.5f,
                fontScale = 1f,
            ),
        )
        assertNotEquals(
            base,
            novelLayoutKey(
                columnWidthPx = 800,
                columnHeightPx = 1200,
                columns = 1,
                fontSize = 18,
                lineHeightPercent = 180,
                paragraphSpacing = 10,
                sidePadding = 18,
                firstLineIndent = true,
                justify = true,
                fontFamilyId = 1,
                density = 3f,
                fontScale = 1f,
            ),
        )
    }
}
