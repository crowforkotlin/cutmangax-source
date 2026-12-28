package com.crow.module_book.reader.novel

import com.crow.module_book.ui.helper.NovelProgressStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale

class NovelBookmarksTest {
    private fun bookmark(
        volumeId: String = "v1",
        chapterIndex: Int = 0,
        paragraphIndex: Int = 0,
        charOffset: Int = 0,
        createdAt: Long = 100L,
        excerpt: String = "摘要",
        volumeName: String = "卷一",
        chapterName: String = "第一章",
    ): NovelBookmark =
        NovelBookmark(
            volumeId = volumeId,
            volumeName = volumeName,
            chapterIndex = chapterIndex,
            chapterName = chapterName,
            paragraphIndex = paragraphIndex,
            charOffset = charOffset,
            excerpt = excerpt,
            createdAt = createdAt,
            index = 3,
            offset = 12,
            mode = 1,
        )

    private fun assertWellFormedSurrogates(text: String) {
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (Character.isHighSurrogate(char)) {
                assertTrue("高代理后缺少低代理", index + 1 < text.length && Character.isLowSurrogate(text[index + 1]))
                index += 2
            } else {
                assertFalse("出现孤立低代理", Character.isLowSurrogate(char))
                index++
            }
        }
    }

    private fun assertDecodeFails(raw: String?) {
        try {
            decodeNovelBookmarks(raw)
            fail("坏数据应显式失败")
        } catch (expected: NovelBookmarkFormatException) {
            assertTrue(expected.message.isNullOrEmpty())
        }
    }

    @Test
    fun storageKeySeparatesAccountsGuestsAndPathWords() {
        assertEquals(
            novelBookmarkStorageKey("account", "book"),
            novelBookmarkStorageKey("account", "book"),
        )
        assertNotEquals(
            novelBookmarkStorageKey("", "book"),
            novelBookmarkStorageKey("guest", "book"),
        )
        assertNotEquals(
            novelBookmarkStorageKey("a:b", "c"),
            novelBookmarkStorageKey("a", "b:c"),
        )
        assertNotEquals(
            novelBookmarkStorageKey("a", "b"),
            novelBookmarkStorageKey("a", "c"),
        )
        assertTrue(novelBookmarkStorageKey("account", "book").startsWith(NOVEL_BOOKMARK_KEY_PREFIX))
    }

    @Test
    fun addBookmarkDeduplicatesPositionAndKeepsNewestFirst() {
        val first = bookmark(createdAt = 100L, excerpt = "旧")
        val samePosition = bookmark(createdAt = 300L, excerpt = "重复")
        val duplicate = addNovelBookmark(listOf(first), samePosition)
        assertFalse(duplicate.added)
        assertEquals(listOf(first), duplicate.bookmarks)

        val other = bookmark(paragraphIndex = 1, createdAt = 200L, excerpt = "新")
        val added = addNovelBookmark(listOf(first), other)
        assertTrue(added.added)
        assertEquals(listOf(other, first), added.bookmarks)
    }

    @Test
    fun addBookmarkKeepsAllBookmarksWithoutTruncation() {
        var bookmarks = emptyList<NovelBookmark>()
        repeat(250) { index ->
            val result =
                addNovelBookmark(
                    bookmarks,
                    bookmark(paragraphIndex = index, createdAt = (index + 1).toLong()),
                )
            assertTrue(result.added)
            bookmarks = result.bookmarks
        }
        assertEquals(250, bookmarks.size)
        assertEquals(250L, bookmarks.first().createdAt)
        assertEquals(1L, bookmarks.last().createdAt)
        assertEquals(bookmarks, decodeNovelBookmarks(encodeNovelBookmarks(bookmarks)))
    }

    @Test
    fun decodeRejectsBadDataAndRoundTripsFlatScalars() {
        assertEquals(emptyList<NovelBookmark>(), decodeNovelBookmarks(null))
        assertEquals(emptyList<NovelBookmark>(), decodeNovelBookmarks("[]"))
        assertDecodeFails("")
        assertDecodeFails("  ")
        assertDecodeFails("{bad json")
        assertDecodeFails("{}")
        assertDecodeFails(
            """
            [
              {
                "volumeId":"","volumeName":"坏","chapterIndex":0,"chapterName":"坏",
                "paragraphIndex":0,"charOffset":0,"excerpt":"坏","createdAt":200
              }
            ]
            """.trimIndent(),
        )
        assertDecodeFails(
            """
            [
              {
                "volumeId":"v1","volumeName":"卷一","chapterIndex":-1,"chapterName":"第一章",
                "paragraphIndex":0,"charOffset":0,"excerpt":"坏","createdAt":200
              }
            ]
            """.trimIndent(),
        )

        val raw =
            """
            [
              {
                "volumeId":"v1","volumeName":"卷一","chapterIndex":0,"chapterName":"第一章",
                "paragraphIndex":0,"charOffset":0,"excerpt":"旧","createdAt":100,
                "index":1,"offset":2,"mode":0
              },
              {
                "volumeId":"v1","volumeName":"卷一","chapterIndex":0,"chapterName":"第一章",
                "paragraphIndex":1,"charOffset":2,"excerpt":"新","createdAt":300,
                "index":4,"offset":5,"mode":1
              }
            ]
            """.trimIndent()
        val decoded = decodeNovelBookmarks(raw)
        assertEquals(2, decoded.size)
        assertEquals("新", decoded[1].excerpt)
        assertEquals(300L, decoded[1].createdAt)
        assertEquals(4, decoded[1].index)
        assertEquals(5, decoded[1].offset)
        assertEquals(1, decoded[1].mode)

        val encoded = encodeNovelBookmarks(decoded)
        assertTrue(encoded.contains("\"paragraphIndex\""))
        assertTrue(encoded.contains("\"charOffset\""))
        assertFalse(encoded.contains("\"location\""))
        assertEquals(decoded, decodeNovelBookmarks(encoded))
        assertEquals("[]", encodeNovelBookmarks(emptyList()))
    }

    @Test
    fun decodeRejectsDuplicatePositionEvenWithDifferentCreatedAt() {
        val raw =
            """
            [
              {
                "volumeId":"v1","volumeName":"卷一","chapterIndex":0,"chapterName":"第一章",
                "paragraphIndex":2,"charOffset":3,"excerpt":"旧","createdAt":100
              },
              {
                "volumeId":"v1","volumeName":"卷一","chapterIndex":0,"chapterName":"第一章",
                "paragraphIndex":2,"charOffset":3,"excerpt":"新","createdAt":300
              }
            ]
            """.trimIndent()
        assertDecodeFails(raw)
    }

    @Test
    fun excerptHandlesChineseEmojiParagraphEndAndBlankParagraphs() {
        val chinese = novelBookmarkExcerpt(listOf("  第一段\n\t内容  "), NovelLocation(0, 0, 0))
        assertEquals("第一段 内容", chinese)

        val emojiParagraph = "开头😀表情后续文字"
        val emoji = novelBookmarkExcerpt(listOf(emojiParagraph), NovelLocation(0, 0, 2), maxChars = 2)
        assertEquals("😀表", emoji)
        assertWellFormedSurrogates(emoji)

        val splitPair = novelBookmarkExcerpt(listOf(emojiParagraph), NovelLocation(0, 0, 3), maxChars = 2)
        assertEquals("😀表", splitPair)
        assertWellFormedSurrogates(splitPair)

        val tailEmoji = novelBookmarkExcerpt(listOf("文字😀"), NovelLocation(0, 0, 4), maxChars = 2)
        assertEquals("字😀", tailEmoji)
        assertWellFormedSurrogates(tailEmoji)

        val paragraphEnd = novelBookmarkExcerpt(listOf("段尾内容很精彩"), NovelLocation(0, 0, 7), maxChars = 3)
        assertEquals("很精彩", paragraphEnd)

        val blankFallback = novelBookmarkExcerpt(listOf("", "下一段内容"), NovelLocation(0, 0, 0))
        assertEquals("下一段内容", blankFallback)

        val longParagraph = "甲".repeat(100) + "尾部"
        val truncated = novelBookmarkExcerpt(listOf(longParagraph), NovelLocation(0, 0, 0), maxChars = 8)
        assertEquals("甲".repeat(8), truncated)
        assertFalse(truncated.contains("尾部"))
    }

    @Test
    fun createBookmarkUsesSettledProgressAndRejectsInvalidLocation() {
        val paragraphs = listOf("一二三四五")
        val progress =
            NovelProgressStore.Progress(
                chapterIndex = 0,
                index = 3,
                offset = 12,
                mode = 1,
                location = NovelLocation(0, 0, 2),
            )
        val created =
            createNovelBookmark(
                volumeId = "v1",
                volumeName = "",
                chapterName = "",
                progress = progress,
                location = NovelLocation(0, 0, 2),
                paragraphs = paragraphs,
                createdAt = 500L,
            ) ?: error("书签应创建成功")
        assertEquals("v1", created.volumeName)
        assertEquals("1", created.chapterName)
        assertEquals("三四五", created.excerpt)
        assertEquals(3, created.index)
        assertEquals(12, created.offset)
        assertEquals(1, created.mode)
        assertEquals(NovelLocation(0, 0, 2), created.toLocation())
        val restored = created.toProgress()
        assertEquals(0, restored.chapterIndex)
        assertEquals(3, restored.index)
        assertEquals(12, restored.offset)
        assertEquals(1, restored.mode)
        assertEquals(NovelLocation(0, 0, 2), restored.location)

        assertNull(
            createNovelBookmark(
                volumeId = "v1",
                volumeName = "卷一",
                chapterName = "第一章",
                progress = progress,
                location = NovelLocation(0, 0, 1),
                paragraphs = paragraphs,
            ),
        )
        assertNull(
            createNovelBookmark(
                volumeId = "v1",
                volumeName = "卷一",
                chapterName = "第一章",
                progress = progress,
                location = NovelLocation(0, 0, 6),
                paragraphs = paragraphs,
            ),
        )
        assertNull(
            createNovelBookmark(
                volumeId = "",
                volumeName = "卷一",
                chapterName = "第一章",
                progress = progress,
                location = NovelLocation(0, 0, 2),
                paragraphs = paragraphs,
            ),
        )
    }

    @Test
    fun jumpCheckReportsUnavailableVolumeAndInvalidLocation() {
        val chapters = listOf(listOf("正文"), listOf("第二段"))
        assertEquals(
            NovelBookmarkJumpStatus.VOLUME_UNAVAILABLE,
            checkNovelBookmarkJump(bookmark(volumeId = "v2"), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.VOLUME_UNAVAILABLE,
            checkNovelBookmarkJump(bookmark(volumeId = ""), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.INVALID_LOCATION,
            checkNovelBookmarkJump(bookmark(chapterIndex = 2), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.INVALID_LOCATION,
            checkNovelBookmarkJump(bookmark(paragraphIndex = 1), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.INVALID_LOCATION,
            checkNovelBookmarkJump(bookmark(charOffset = 3), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.OK,
            checkNovelBookmarkJump(bookmark(charOffset = 2), "v1", listOf("v1"), chapters),
        )
        assertEquals(
            NovelBookmarkJumpStatus.OK,
            checkNovelBookmarkJump(
                bookmark(volumeId = "v2", chapterIndex = 5, paragraphIndex = 9),
                "v1",
                listOf("v1", "v2"),
            ),
        )
        assertEquals(
            NovelBookmarkJumpStatus.INVALID_LOCATION,
            checkNovelBookmarkJump(
                bookmark(volumeId = "v2", chapterIndex = -1),
                "v1",
                listOf("v1", "v2"),
            ),
        )
    }

    @Test
    fun removeBookmarkDeletesOnlyMatchingPosition() {
        val first = bookmark(charOffset = 0)
        val second = bookmark(charOffset = 2)
        assertEquals(listOf(second), removeNovelBookmark(listOf(first, second), first))
        assertEquals(listOf(first, second), removeNovelBookmark(listOf(first, second), bookmark(charOffset = 5)))
    }

    @Test
    fun formatTimeReturnsEmptyForInvalidTimestampAndTextForValid() {
        assertEquals("", formatNovelBookmarkTime(0L, Locale.US))
        assertTrue(formatNovelBookmarkTime(1_700_000_000_000L, Locale.US).isNotBlank())
    }
}
