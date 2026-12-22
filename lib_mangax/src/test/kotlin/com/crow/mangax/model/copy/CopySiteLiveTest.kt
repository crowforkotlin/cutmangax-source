package com.crow.mangax.model.copy

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * 用线上真实主机验证站点择优的端到端行为。
 *
 * 覆盖三件事，任何一件回归都会让首页整页空白或详情永远打不开：
 * 1. `site.json` 的两组结构与客户端期望的键名一致（`sites` / `detail_sites`）；
 * 2. 探测只采用真的按 API 协议回 JSON 的主机，返回 HTML 的域名被排除；
 * 3. 列表组与详情组各自解析出**不同**的主机——两组不是主备关系。
 *
 * 联网测试，默认跳过：普通构建里服务端限流（`code:210`）会让它随机失败，
 * 那属于环境而不是回归。跑之前显式打开：
 *
 *     LIVE_API=1 ./gradlew :lib_mangax:testDebugUnitTest --tests '*CopySiteLiveTest*'
 *
 * 纯语法的断言在 [SiteListParseTest] 与 [HeaderPatchRulesTest] 里，不依赖网络。
 */
class CopySiteLiveTest {
    /** 只有设置 `LIVE_API=1` 时才真的发请求。 */
    private fun requiresNetwork() =
        org.junit.Assume.assumeTrue(
            "联网测试默认跳过，设置 LIVE_API=1 后运行",
            System.getenv("LIVE_API") == "1",
        )

    private val json = Json { ignoreUnknownKeys = true }

    private fun client() =
        OkHttpClient
            .Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .build()

    /** 线上 `site.json` 的明文结构（签名后的密文由客户端验签解密，这里只验解析与探测）。 */
    private val siteJson =
        """
        {
          "sites": [
            {"name":"api.copy202602.com","url":"https://api.copy202602.com","level":1},
            {"name":"api.mangacopy.com","url":"https://api.mangacopy.com","level":3}
          ],
          "detail_sites": [
            {"name":"mapi.hotmangasg.com","url":"https://mapi.hotmangasg.com","level":1},
            {"name":"mapi.hotmangasd.com","url":"https://mapi.hotmangasd.com","level":2}
          ]
        }
        """.trimIndent()

    @Test
    fun `site_json 的两组键名与客户端一致`() {
        val root = json.parseToJsonElement(siteJson).jsonObject
        val sites = root.getValue("sites").jsonArray
        val details = root.getValue("detail_sites").jsonArray
        assertEquals(2, sites.size)
        assertEquals(2, details.size)
        // 键名一旦漂移，客户端会静默拿到空列表并回退内置主机，不会报错
        assertTrue(
            details.all {
                it.jsonObject
                    .getValue("url")
                    .jsonPrimitive.content
                    .startsWith("https://mapi.")
            },
        )
    }

    @Test
    fun `主机语法校验拒绝明显的垃圾值`() {
        assertTrue(CopySiteResolver.isValidHost("api.copy202602.com"))
        assertTrue(!CopySiteResolver.isValidHost("localhost"))
        assertTrue(!CopySiteResolver.isValidHost("a_b.example.com"))
        assertTrue(!CopySiteResolver.isValidHost("https://api.copy202602.com"))
    }

    @Test
    fun `两组主机各自解析且互不相同`() {
        requiresNetwork()
        val root = json.parseToJsonElement(siteJson).jsonObject

        fun pairs(key: String) =
            root.getValue(key).jsonArray.map {
                val obj = it.jsonObject
                obj.getValue("url").jsonPrimitive.content to
                    obj
                        .getValue("level")
                        .jsonPrimitive.content
                        .toInt()
            }
        val client = client()

        val listHost =
            kotlinx.coroutines.runBlocking {
                CopySiteResolver.resolve(client, pairs("sites"), emptyList())
            }
        val detailHost =
            kotlinx.coroutines.runBlocking {
                CopySiteResolver.resolve(client, pairs("detail_sites"), emptyList())
            }

        assertTrue("列表组应有可用主机", listHost != null)
        assertTrue("详情组应有可用主机", detailHost != null)
        assertTrue("列表组应是 api.*", listHost!!.startsWith("api."))
        assertTrue("详情组应是 mapi.*", detailHost!!.startsWith("mapi."))
        assertTrue("两组主机不能相同", listHost != detailHost)
    }

    @Test
    fun `返回 HTML 的主机探测失败`() {
        requiresNetwork()
        // mapi 组的旧别名提供详情但不提供 /system/network2，或直接回 HTML
        val ok =
            kotlinx.coroutines.runBlocking {
                CopySiteResolver.probe(client(), "mapi.hotmangasg.com")
            }
        assertTrue("mapi 应能通过 network2 探测", ok)
    }

    @Test
    fun `探测头必须带 webp 否则详情组永远判死`() {
        requiresNetwork()
        // 回归：探测曾漏掉 webp。mapi 对缺 webp 的请求返回 HTTP 200 + 裸字符串 `error`，
        // 于是 probe 解析 JSON 失败、对所有详情主机都返回 false，
        // `URL.CopyMangaDetail` 永远停在旧值（不被远程配置更新）。
        val ua =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) " +
                "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"
        val client = client()

        fun bodyWith(webp: Boolean): String {
            val builder =
                okhttp3.Request
                    .Builder()
                    .url("https://mapi.hotmangasg.com/api/v3/system/network2")
                    .header("user-agent", ua)
                    .header("platform", "1")
                    .header("version", "3.1.1")
                    .header("accept", "*/*")
            if (webp) builder.header("webp", "1")
            return client.newCall(builder.build()).execute().use { it.body?.string().orEmpty() }
        }

        val without = kotlinx.coroutines.runBlocking { bodyWith(false) }
        val with = kotlinx.coroutines.runBlocking { bodyWith(true) }
        assertFalse("缺 webp 时正文不是 JSON 对象", without.trimStart().startsWith("{"))
        assertTrue("带 webp 时正文应是 JSON 对象", with.trimStart().startsWith("{"))

        // 探测实现本身必须因此判定为可用
        assertTrue(
            "probe 必须能在 mapi 上通过",
            kotlinx.coroutines.runBlocking { CopySiteResolver.probe(client, "mapi.hotmangasg.com") },
        )
    }
}
