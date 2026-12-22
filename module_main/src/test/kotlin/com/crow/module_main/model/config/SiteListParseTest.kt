package com.crow.module_main.model.config

import com.crow.base.tools.extensions.toTypeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线上 `site.json.plain` 的两组结构与客户端模型必须对得上。
 *
 * 键名从 `detailSites` 改成过 `detail_sites`：`SiteList` 用的是
 * `@SerialName("detail_sites")`，而仓库里的明文由 qq-trigger 写。
 * 两边写错一个字符不会报错——`detailSites` 会静默解析成空列表，
 * 客户端把所有详情请求打到内置主机。这个测试就是钉住那一处契约。
 */
class SiteListParseTest {
    /** 与 `cut-remote/site.json.plain` 同结构。 */
    private val sitePlain =
        """
        {
          "sites": [
            {"name":"api.copy202602.com","url":"https://api.copy202602.com","desc":"主线路","level":1,"magic":false,"updated":"2026-11-17"}
          ],
          "detail_sites": [
            {"name":"mapi.hotmangasg.com","url":"https://mapi.hotmangasg.com","desc":"详情与章节图","level":1,"magic":false,"updated":"2026-11-17"}
          ]
        }
        """.trimIndent()

    @Test
    fun `两组主机都能解析出来`() {
        val parsed = sitePlain.toTypeEntity<SiteList>()
        assertEquals("列表组解析失败", 1, parsed?.sites?.size)
        assertEquals("详情组解析失败——键名是不是写成 detailSites 了", 1, parsed?.detailSites?.size)
    }

    @Test
    fun `两组主机分别是 api 与 mapi 前缀`() {
        val parsed = sitePlain.toTypeEntity<SiteList>()!!
        assertTrue(
            parsed.sites
                .single()
                .url
                .startsWith("https://api."),
        )
        assertTrue(
            parsed.detailSites
                .single()
                .url
                .startsWith("https://mapi."),
        )
    }

    @Test
    fun `缺 detail_sites 时回退为空列表而不是抛异常`() {
        val without = """{"sites":[{"name":"a","url":"https://api.example.com","level":1}]}"""
        val parsed = without.toTypeEntity<SiteList>()
        assertEquals(1, parsed?.sites?.size)
        assertEquals(0, parsed?.detailSites?.size)
    }

    @Test
    fun `qq-trigger 实际写出的文件能解析`() {
        // 由 qq-trigger 的 /site add 生成（test/resources/site_generated.json），
        // 用来钉住"写入端产出 → 客户端解析"这条跨仓库契约
        // 单元测试的工作目录是模块根，resources 未加入源码集，按相对路径直接读
        val file = java.io.File("src/test/resources/site_generated.json")
        assertTrue("缺少生成样例", file.exists())
        val parsed = file.readText().toTypeEntity<SiteList>()
        assertEquals(1, parsed?.sites?.size)
        assertEquals("写入端产出的键名必须是 detail_sites", 1, parsed?.detailSites?.size)
        assertTrue(
            parsed!!
                .sites
                .single()
                .url
                .startsWith("https://api."),
        )
        assertTrue(
            parsed.detailSites
                .single()
                .url
                .startsWith("https://mapi."),
        )
    }

    @Test
    fun `未知字段被忽略`() {
        val extra = """{"sites":[],"detail_sites":[],"future_key":"x"}"""
        assertEquals(0, extra.toTypeEntity<SiteList>()?.sites?.size)
    }
}
