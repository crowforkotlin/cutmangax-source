package com.crow.module_book.ui.helper

import com.crow.module_book.reader.novel.NovelLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelProgressCodecTest {
    @Test
    fun accountAndGuestKeysKeepLegacyFormats() {
        assertEquals("N-PROGRESS-pw-v1", NovelProgressCodec.key("", "pw", "v1"))
        assertEquals("N-PROGRESS-", NovelProgressCodec.prefix(""))
        assertEquals("N2:3:acc:2:pw:v1", NovelProgressCodec.key("acc", "pw", "v1"))
        assertEquals("N2:3:acc:", NovelProgressCodec.prefix("acc"))
        // 账号或作品名里带分隔符时仍靠长度字段区分
        assertEquals("N2:3:a:b:1:c:d", NovelProgressCodec.key("a:b", "c", "d"))
        assertEquals("N-PROGRESS-p-w-v", NovelProgressCodec.key("", "p-w", "v"))
    }

    @Test
    fun decodeLegacyThreeFieldAndFourFieldRecords() {
        val three = NovelProgressCodec.decode("3|2|100")
        assertNotNull(three)
        assertEquals(3, three!!.chapterIndex)
        assertEquals(2, three.index)
        assertEquals(100, three.offset)
        assertEquals(NovelProgressCodec.MODE_SCROLL, three.mode)
        assertNull(three.location)
        assertFalse(three.atEnd)

        val four = NovelProgressCodec.decode("3|2|100|1")
        assertNotNull(four)
        assertEquals(NovelProgressCodec.MODE_PAGED, four!!.mode)
        assertNull(four.location)
        assertFalse(four.atEnd)

        val end = NovelProgressCodec.decode("4|-1|0|1")
        assertNotNull(end)
        assertTrue(end!!.atEnd)
        assertEquals(-1, end.index)
        assertNull(end.location)
    }

    @Test
    fun encodeDecodeUnifiedLocationRoundTrip() {
        val location = NovelLocation(2, 7, 42)
        val record =
            NovelProgressRecord(
                chapterIndex = 2,
                index = 11,
                offset = 0,
                mode = NovelProgressCodec.MODE_PAGED,
                location = location,
            )
        val encoded = NovelProgressCodec.encode(record)
        assertEquals("2|11|0|1|7|42", encoded)
        val decoded = NovelProgressCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.chapterIndex)
        assertEquals(11, decoded.index)
        assertEquals(0, decoded.offset)
        assertEquals(NovelProgressCodec.MODE_PAGED, decoded.mode)
        assertEquals(location, decoded.location)
        assertFalse(decoded.atEnd)

        val scrollLocation = NovelLocation(5, 100, 999)
        val scrollRecord =
            NovelProgressRecord(
                chapterIndex = 5,
                index = 101,
                offset = 234,
                mode = NovelProgressCodec.MODE_SCROLL,
                location = scrollLocation,
            )
        val scrollDecoded = NovelProgressCodec.decode(NovelProgressCodec.encode(scrollRecord))
        assertEquals(scrollLocation, scrollDecoded!!.location)
        assertEquals(101, scrollDecoded.index)
        assertEquals(234, scrollDecoded.offset)
    }

    @Test
    fun encodeOmitsLocationWhenNoLocationOrAtEnd() {
        val legacy =
            NovelProgressRecord(
                chapterIndex = 1,
                index = 4,
                offset = 20,
                mode = NovelProgressCodec.MODE_SCROLL,
                location = null,
            )
        assertEquals("1|4|20|0", NovelProgressCodec.encode(legacy))

        val atEnd =
            NovelProgressRecord(
                chapterIndex = 1,
                index = NovelProgressCodec.AT_END,
                offset = 0,
                mode = NovelProgressCodec.MODE_PAGED,
                location = NovelLocation(1, 5, 10),
                atEnd = true,
            )
        val encodedEnd = NovelProgressCodec.encode(atEnd)
        assertEquals("1|-1|0|1", encodedEnd)
        val decodedEnd = NovelProgressCodec.decode(encodedEnd)
        assertTrue(decodedEnd!!.atEnd)
        assertNull(decodedEnd.location)
    }

    @Test
    fun decodeRejectsMalformedRecords() {
        assertNull(NovelProgressCodec.decode(""))
        assertNull(NovelProgressCodec.decode("1|2"))
        assertNull(NovelProgressCodec.decode("x|2|3"))
        assertNull(NovelProgressCodec.decode("1|x|3"))
        assertNull(NovelProgressCodec.decode("1|2|x"))
        val badLocation = NovelProgressCodec.decode("1|2|3|0|-1|5")
        assertNotNull(badLocation)
        assertNull(badLocation!!.location)
        val badChar = NovelProgressCodec.decode("1|2|3|0|4|-2")
        assertNull(badChar!!.location)
        val badMode = NovelProgressCodec.decode("1|2|3|oops")
        assertEquals(NovelProgressCodec.MODE_SCROLL, badMode!!.mode)
    }
}
