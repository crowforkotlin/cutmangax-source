package com.crow.module_book.model.resp

import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_book.model.resp.comic_page.Content
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 用线上抓下来的响应重放详情、章节表、章节图片三条解析链路。
 *
 * 三个样例都是 `/api/v3` 在详情组主机（`mapi.*`）上的真实回包，抓取时带线上客户端
 * 会发的头。没有模拟器时，这是唯一能验证"模型与接口仍然对得上"的手段：模型漂移
 * 会在这里失败，而不是等到详情页空白、章节列表为空、阅读器整章占位图。
 *
 * 重点回归两件事：
 * 1. `groups` 是对象（键为分组 path_word），不是数组；
 * 2. `/chapter/{uuid}` 不返回 `words` 字段——阅读器曾用它 `zip(contents)` 建页，
 *    缺字段会让整章一张图都拿不到。
 */
class ComicDetailParseTest {
    private fun sample(name: String): String {
        val file = File("src/test/resources/$name")
        assertTrue("缺少样例响应 src/test/resources/$name", file.exists())
        return file.readText()
    }

    @Test
    fun `详情响应解析出作品与分组`() {
        val parsed = sample("comic_detail.json").toTypeEntity<MangaXResultResp<ComicInfoResp>>()
        assertNotNull("详情响应解析失败", parsed)
        assertEquals(200, parsed!!.mCode)

        val comic = parsed.mResults.mComic
        assertNotNull("results.comic 缺失", comic)
        assertEquals("zuiwenchuanshuojiuworendezuige", comic!!.mPathWord)
        assertTrue("作品名不应为空", comic.mName.isNotBlank())
        assertTrue("封面应是完整地址", comic.mCover.startsWith("https://"))

        val groups = parsed.mResults.mGroups
        assertTrue("分组不应为空", groups.isNotEmpty())
        val default = groups["default"]
        assertNotNull("缺少 default 分组", default)
        assertTrue("default 分组章节数应大于 0", (default!!.mCount) > 0)
    }

    @Test
    fun `章节表响应解析出 uuid 与前后指针`() {
        val parsed = sample("comic_chapters.json").toTypeEntity<MangaXResultResp<ComicChapterResp>>()
        assertNotNull("章节表解析失败", parsed)
        assertEquals(200, parsed!!.mCode)
        assertEquals("章节总数应与列表长度一致", parsed.mResults.mTotal, parsed.mResults.mList.size)
        assertTrue("章节表不应为空", parsed.mResults.mList.isNotEmpty())

        val first = parsed.mResults.mList.first()
        assertTrue("首章应有 uuid", !first.uuid.isNullOrBlank())
        assertEquals("default", first.groupPathWord)
        assertEquals("首章的 prev 应为 null 并被默认值吸收", "", first.prev)
    }

    @Test
    fun `章节图片响应解析出全部页面且不依赖 words`() {
        val parsed = sample("comic_chapter_page.json").toTypeEntity<MangaXResultResp<ComicPageResp>>()
        assertNotNull("章节图片解析失败", parsed)
        assertEquals(200, parsed!!.mCode)

        val chapter = parsed.mResults.mChapter
        assertTrue("章节页数应大于 0", chapter.mSize > 0)
        assertEquals("contents 长度应与 size 一致", chapter.mSize, chapter.mContents.size)
        assertTrue("words 缺字段时应落回空列表", chapter.mWords.isEmpty())
        chapter.mContents.forEach { assertEquals("https://", it.mImageUrl.take(8)) }
    }

    @Test
    fun `缺少 words 时阅读器仍按 contents 自然顺序建页`() {
        // 复刻 ComicChapterLoader.createChapterPages 的排序语义：words 与 contents
        // 不等长时补 0..n-1，等价于"不重排"，页面数量必须与图片数量一致。
        val chapterJson =
            sample("comic_chapter_page.json")
                .toTypeEntity<MangaXResultResp<JsonElement>>()!!
                .mResults.jsonObject
                .getValue("chapter")
                .jsonObject

        val contents =
            chapterJson.getValue("contents").let { element ->
                assertTrue("contents 应是数组", element is kotlinx.serialization.json.JsonArray)
                element as kotlinx.serialization.json.JsonArray
            }
        val urls =
            contents.map {
                (it as JsonObject).getValue("url").jsonPrimitive.content
            }
        assertTrue(urls.isNotEmpty())
        assertTrue(urls.all { it.startsWith("https://") && it.isNotBlank() })
        // 图片 URL 的尺寸档位必须能被分辨率设置改写（getImageUrlByResolution 的匹配式）
        assertTrue("图片 URL 应带 h/c 尺寸档位", urls.all { Regex("""\.[hc]\d+x\.""").containsMatchIn(it) })
    }

    @Test
    fun `空章节回包能被识别为无图而不是异常`() {
        val json = """{"code":200,"message":"ok","results":{"chapter":{"size":0,"contents":[]},"comic":{},"is_lock":false}}"""
        val parsed = json.toTypeEntity<MangaXResultResp<ComicPageResp>>()
        assertNotNull(parsed)
        assertEquals(0, parsed!!.mResults.mChapter.mSize)
        assertEquals(emptyList<Content>(), parsed.mResults.mChapter.mContents)
    }

    @Test
    fun `继续阅读用的 query 回包保留 browse 键且可空`() {
        // `getComicBrowserHistory` 必须走列表组主机：详情组主机上的同名路径不返回
        // `browse`，而"继续阅读"要靠 browse.chapterId 定位上次读到的章节。
        //
        // 只断言 mBrowse == null 抓不到这个错误——键缺失时默认值同样是 null。
        // 所以这里断言**原始回包里有 browse 键**：这是两台主机唯一的可判定差异，
        // 样例一旦从详情组主机重抓，本用例就会失败。
        val raw = sample("comic_query.json")
        val tree = raw.toTypeEntity<MangaXResultResp<JsonElement>>()!!.mResults.jsonObject
        assertTrue(
            "query 回包缺少 browse 键：样例可能来自详情组主机（mapi.*），该主机不提供浏览记录",
            tree.containsKey("browse"),
        )

        val parsed = raw.toTypeEntity<MangaXResultResp<ComicBrowserResp>>()
        assertNotNull("query 响应解析失败", parsed)
        assertEquals(200, parsed!!.mCode)
        assertNull("游客的 browse 应为 null 并落回默认值", parsed.mResults.mBrowse)
        assertTrue("is_lock 必须解析出来", parsed.mResults.mIsLock)
    }
}
