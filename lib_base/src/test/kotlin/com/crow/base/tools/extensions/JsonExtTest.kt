package com.crow.base.tools.extensions

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JSON 解析容错的回归测试。
 *
 * 这几条用例对应线上真实出现过的失败，改 `baseJson` 的配置或补全逻辑时它们会先失败：
 * 1. 正常解析
 * 2. 非空字段被发成 null → 落回默认值
 * 3. 错误信封缺 `results` → 仍能读出 code 与 message
 * 4. 未知字段 → 忽略
 * 5. 编码时不输出 null 成员
 */
class JsonExtTest {

    @Serializable
    data class Inner(
        @SerialName("name") val mName: String = "",
        @SerialName("n") val mN: Int = 0
    )

    @Serializable
    data class Envelope<T>(
        @SerialName("code") val mCode: Int = 0,
        @SerialName("message") val mMessage: String = "",
        @SerialName("results") val mResults: T
    )

    @Serializable
    data class Payload(
        @SerialName("list") val mList: List<Inner> = emptyList(),
        @SerialName("prev") val mPrev: String = "",
        @SerialName("free_type") val mFreeType: Int = 7
    )

    @Test
    fun `正常响应按模型解析`() {
        val json = """{"code":200,"message":"ok","results":{"list":[{"name":"a","n":1}],"prev":"x"}}"""
        val parsed = json.toTypeEntity<Envelope<Payload>>()
        assertNotNull(parsed)
        assertEquals(200, parsed!!.mCode)
        assertEquals(1, parsed.mResults.mList.size)
        assertEquals("a", parsed.mResults.mList.first().mName)
        assertEquals("x", parsed.mResults.mPrev)
    }

    @Test
    fun `显式 null 落回属性默认值`() {
        val json = """{"code":200,"message":"ok","results":{"list":[],"prev":null,"free_type":null}}"""
        val parsed = json.toTypeEntity<Envelope<Payload>>()
        assertNotNull(parsed)
        assertEquals("", parsed!!.mResults.mPrev)
        assertEquals(7, parsed.mResults.mFreeType)
    }

    @Test
    fun `错误信封缺少 results 时仍能读出文案`() {
        val json = """{"code":210,"message":"該作品已下架或已合并入其他同系列作品。"}"""
        val parsed = json.toTypeEntityRepaired<Envelope<Payload>>()
        assertNotNull(parsed)
        assertEquals(210, parsed!!.mCode)
        assertEquals("該作品已下架或已合并入其他同系列作品。", parsed.mMessage)
    }

    @Test
    fun `未知字段被忽略`() {
        val json = """{"code":200,"message":"ok","results":{"list":[],"prev":"","newField":1},"extra":true}"""
        val parsed = json.toTypeEntity<Envelope<Payload>>()
        assertNotNull(parsed)
        assertEquals(200, parsed!!.mCode)
    }

    @Test
    fun `编码时省略 null 成员`() {
        val encoded = toJson(Envelope<Payload>(200, "ok", Payload()))
        assertTrue(encoded, !encoded.contains("null"))
        assertTrue(encoded, encoded.contains("\"code\":200"))
    }

    @Test
    fun `非法 JSON 返回 null 而不是抛异常`() {
        assertNull("<html>not json</html>".toTypeEntity<Envelope<Payload>>())
    }

    @Test
    fun `树可以被转成 JsonElement 再按类型解析`() {
        val tree: Any = mapOf("code" to 200, "message" to "ok", "results" to mapOf("list" to emptyList<Any>(), "prev" to ""))
        val parsed = toTypeEntity<Envelope<Payload>>(tree)
        assertNotNull(parsed)
        assertEquals(200, parsed!!.mCode)
    }

    @Test
    fun `withoutNulls 删除对象里的 null 但保留 false 与 0`() {
        val element: JsonElement = baseJson.parseToJsonElement(
            """{"a":null,"b":false,"c":0,"d":{"e":null,"f":"x"},"g":[{"h":null}]}"""
        )
        val cleaned = element.withoutNulls().toString()
        assertTrue(cleaned, !cleaned.contains("\"a\""))
        assertTrue(cleaned, !cleaned.contains("\"e\""))
        assertTrue(cleaned, !cleaned.contains("\"h\""))
        assertTrue(cleaned, cleaned.contains("\"b\":false"))
        assertTrue(cleaned, cleaned.contains("\"c\":0"))
        assertTrue(cleaned, cleaned.contains("\"f\":\"x\""))
    }

    @Test
    fun `数组里的 null 保留，避免分页索引错位`() {
        val element: JsonElement = baseJson.parseToJsonElement("""{"list":[null,{"name":"a"},null]}""")
        val cleaned = element.withoutNulls().toString()
        val array = baseJson.parseToJsonElement(cleaned).jsonObject["list"]!!.jsonArray
        assertEquals(3, array.size)
        assertTrue(array[0].toString() == "null")
        assertEquals("a", array[1].jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `JsonPrimitive 之类的叶子值不被误删`() {
        val element = JsonPrimitive("0")
        assertEquals("0", element.withoutNulls().toString().trim('"'))
    }
}
