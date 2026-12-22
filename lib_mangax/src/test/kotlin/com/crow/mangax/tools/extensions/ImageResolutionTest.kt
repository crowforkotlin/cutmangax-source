package com.crow.mangax.tools.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 图片尺寸档位的改写。
 *
 * 服务端有两套前缀，来源不同：封面/列表是 `c800x`，章节图是 `h1500x`。
 * 只改 `c` 前缀时漫画阅读器的分辨率设置完全不生效（章节图恒为服务端默认 h1500x），
 * 这是线上真实出现过的失效方式，所以两种前缀都要有用例。
 *
 * 档位只允许 800/1200/1500：实测 `h2048x`、`h300x`、`c2048x` 都返回 404，
 * 越界设置必须回退而不是拼出必然 404 的地址。
 *
 * 只测纯函数 [rewriteImageResolution]：`MangaXPreferencesConfig` 走 MMKV，单元测试里没有 Android 运行时。
 */
class ImageResolutionTest {
    private val chapterUrl =
        "https://ss.mangafunb.fun/s/starttanxianduipian/71d34/1672668991030003.jpg.h1500x.jpg"
    private val coverUrl =
        "https://ss.mangafunb.fun/s/starttanxianduipian/cover/1672668771.jpg.c800x.jpg"

    @Test
    fun `章节图的 h 档位会被改写`() {
        val reduced = rewriteImageResolution(chapterUrl, 800)
        assertEquals(
            "https://ss.mangafunb.fun/s/starttanxianduipian/71d34/1672668991030003.jpg.h800x.jpg",
            reduced,
        )
        assertFalse("改写后不应残留原来的 h1500x", reduced.contains("h1500x"))
    }

    @Test
    fun `章节图从 h1200x 回到 h1500x`() {
        val url = chapterUrl.replace("h1500x", "h1200x")
        assertEquals(chapterUrl, rewriteImageResolution(url, 1500))
    }

    @Test
    fun `封面图的 c 档位会被改写`() {
        assertEquals(
            "https://ss.mangafunb.fun/s/starttanxianduipian/cover/1672668771.jpg.c1200x.jpg",
            rewriteImageResolution(coverUrl, 1200),
        )
        assertEquals(
            "https://ss.mangafunb.fun/s/starttanxianduipian/cover/1672668771.jpg.c1500x.jpg",
            rewriteImageResolution(coverUrl, 1500),
        )
    }

    @Test
    fun `不支持的档位回退到 1500 而不是拼出 404`() {
        assertEquals(chapterUrl, rewriteImageResolution(chapterUrl, 2048))
        assertEquals(chapterUrl, rewriteImageResolution(chapterUrl, 300))
        assertEquals(
            "https://ss.mangafunb.fun/s/starttanxianduipian/cover/1672668771.jpg.c1500x.jpg",
            rewriteImageResolution(coverUrl, 2048),
        )
    }

    @Test
    fun `没有档位的地址原样返回`() {
        val plain = "https://s3.mangafunb.fun/user/cover/copymanga.png"
        assertEquals(plain, rewriteImageResolution(plain, 800))
    }
}
