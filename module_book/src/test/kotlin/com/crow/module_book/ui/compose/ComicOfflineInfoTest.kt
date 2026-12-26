package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.comic_info.ComicInfoResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

class ComicOfflineInfoTest {
    private val bookUuid = "book-uuid"
    private val pathWord = "book-path"

    @Test
    fun keepsMetadataWhenCachedComicIdentityMatches() {
        val cached =
            ComicInfoResp(
                mComic =
                    ComicInfoResult(
                        mName = "缓存标题",
                        mBrief = "缓存简介",
                        mCover = "https://example.invalid/cover.jpg",
                        mPathWord = pathWord,
                        mUuid = bookUuid,
                    ),
                mPopular = 42,
            )

        val result = resolveOfflineComicInfo(cached, bookUuid, pathWord, "本地标题")

        assertSame(cached, result)
        assertEquals("缓存标题", result.mComic?.mName)
        assertEquals("缓存简介", result.mComic?.mBrief)
        assertEquals("https://example.invalid/cover.jpg", result.mComic?.mCover)
        assertEquals(42, result.mPopular)
    }

    @Test
    fun buildsFallbackWhenCacheMissing() {
        val result = resolveOfflineComicInfo(null, bookUuid, pathWord, "本地标题")

        assertFallback(result, "本地标题")
    }

    @Test
    fun buildsFallbackWhenCacheLacksComic() {
        val cached = ComicInfoResp(mComic = null, mPopular = 7)

        val result = resolveOfflineComicInfo(cached, bookUuid, pathWord, "本地标题")

        assertFallback(result, "本地标题")
        assertEquals(0, result.mPopular)
    }

    @Test
    fun buildsFallbackWhenCachedUuidDiffers() {
        val cached =
            ComicInfoResp(
                mComic =
                    ComicInfoResult(
                        mName = "错误缓存",
                        mPathWord = pathWord,
                        mUuid = "other-uuid",
                    ),
            )

        val result = resolveOfflineComicInfo(cached, bookUuid, pathWord, "本地标题")

        assertFallback(result, "本地标题")
    }

    @Test
    fun buildsFallbackWhenCachedPathWordDiffers() {
        val cached =
            ComicInfoResp(
                mComic =
                    ComicInfoResult(
                        mName = "错误缓存",
                        mPathWord = "other-path",
                        mUuid = bookUuid,
                    ),
            )

        val result = resolveOfflineComicInfo(cached, bookUuid, pathWord, "本地标题")

        assertFallback(result, "本地标题")
    }

    @Test
    fun usesPathWordWhenLocalBookNameMissing() {
        val result = resolveOfflineComicInfo(null, bookUuid, pathWord, null)

        assertFallback(result, pathWord)
    }

    @Test
    fun usesPathWordWhenLocalBookNameBlank() {
        val result = resolveOfflineComicInfo(null, bookUuid, pathWord, "  ")

        assertFallback(result, pathWord)
    }

    private fun assertFallback(
        result: ComicInfoResp,
        expectedName: String,
    ) {
        val comic = result.mComic
        assertNotNull(comic)
        assertEquals(bookUuid, comic?.mUuid)
        assertEquals(pathWord, comic?.mPathWord)
        assertEquals(expectedName, comic?.mName)
    }
}
