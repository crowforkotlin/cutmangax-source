package com.crow.module_home

import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toTypeEntityRepaired
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_home.model.resp.homepage.results.Results
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 用真实接口响应重放一次解析。
 *
 * `home.json` 是抓下来的 `/api/v3/h5/homeIndex2` 原始响应，放在 `src/test/resources`。
 * 这是在没有模拟器的情况下验证"新 JSON 层能吃掉线上数据"的手段：
 * 一旦模型与接口再次漂移，这里会先失败，而不是等到首页空白。
 *
 * 抓取样例时带上线上客户端会发的头（region/platform/webp/version/user-agent），
 * 否则服务端返回的是另一套结构。
 */
class HomePageParseTest {
    private fun loadSample(): String {
        val file = File("src/test/resources/home.json")
        assertTrue("缺少样例响应 src/test/resources/home.json", file.exists())
        return file.readText()
    }

    @Test
    fun `线上首页响应可以解析成模型`() {
        val parsed = loadSample().toTypeEntity<MangaXResultResp<Results>>()
        assertNotNull("首页响应解析失败", parsed)
        assertEquals(200, parsed!!.mCode)
    }

    @Test
    fun `错误信封缺少 results 时可以读出 code 与 message`() {
        val json = """{"code":210,"message":"該作品已下架或已合并入其他同系列作品。"}"""
        val parsed = json.toTypeEntityRepaired<MangaXResultResp<Results>>()
        assertNotNull(parsed)
        assertEquals(210, parsed!!.mCode)
        assertTrue(parsed.mMessage.contains("下架"))
    }

    @Test
    fun `未知字段不会导致解析失败`() {
        val payload = baseJson.parseToJsonElement(loadSample()).jsonObject.toMutableMap()
        payload["brandNewField"] = baseJson.parseToJsonElement("""{"x":1}""")
        val text =
            baseJson.encodeToString(
                kotlinx.serialization.json.JsonObject
                    .serializer(),
                kotlinx.serialization.json.JsonObject(payload),
            )
        assertNotNull(text.toTypeEntity<MangaXResultResp<Results>>())
    }
}
