package com.crow.mangax.network.okhttp

import com.crow.base.tools.extensions.baseJson
import com.crow.mangax.model.resp.MangaXContentInvalidResp
import com.crow.mangax.model.resp.MangaXResultResp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.Converter
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Retrofit 转换器的修补行为。
 *
 * 这些用例复现线上真实会遇到的三种载荷：
 * 1. 正常响应 → 直接通过，不触发修补
 * 2. 错误信封缺少 results → 按描述符补空值，保住 210 文案
 * 3. 非空字段被发成 null → 删 null 后落回默认值
 */
class LenientConverterTest {
    @Serializable
    data class Body(
        @SerialName("list") val mList: List<JsonElement> = emptyList(),
        @SerialName("prev") val mPrev: String = "",
        @SerialName("free_type") val mFreeType: Int = 7,
    )

    private fun converterFor(type: java.lang.reflect.Type): Converter<okhttp3.ResponseBody, Any?> {
        val delegate = baseJson.asConverterFactory("application/json".toMediaType())
        val factory = LenientConverterFactory(baseJson, delegate)
        val converter =
            factory.responseBodyConverter(
                type,
                emptyArray(),
                retrofit2.Retrofit
                    .Builder()
                    .baseUrl("https://x/")
                    .build(),
            )
        assertNotNull("转换器未创建", converter)
        @Suppress("UNCHECKED_CAST")
        return converter as Converter<okhttp3.ResponseBody, Any?>
    }

    private fun body(text: String) = text.toResponseBody("application/json".toMediaType())

    private val envelopeType: java.lang.reflect.Type =
        object : java.lang.reflect.ParameterizedType {
            override fun getRawType(): java.lang.reflect.Type = MangaXResultResp::class.java

            override fun getOwnerType(): java.lang.reflect.Type? = null

            override fun getActualTypeArguments(): Array<java.lang.reflect.Type> = arrayOf(Body::class.java)
        }

    @Test
    fun `正常响应原样通过`() {
        val result = converterFor(envelopeType).convert(body("""{"code":200,"message":"ok","results":{"list":[],"prev":"x"}}"""))

        @Suppress("UNCHECKED_CAST")
        val envelope = result as MangaXResultResp<Body>
        assertEquals(200, envelope.mCode)
        assertEquals("x", envelope.mResults.mPrev)
    }

    @Test
    fun `错误信封缺少 results 时仍能读出 210 文案`() {
        val result =
            converterFor(envelopeType).convert(
                body("""{"code":210,"message":"請到官網更新最新APP，您或您身邊的人曾經下載過破解版本的拷貝漫畫。"}"""),
            )

        @Suppress("UNCHECKED_CAST")
        val envelope = result as MangaXResultResp<Body>
        assertEquals(210, envelope.mCode)
        assertEquals(true, envelope.mMessage.contains("破解版本"))
    }

    @Test
    fun `非空字段为 null 时落回默认值`() {
        val result =
            converterFor(envelopeType).convert(
                body("""{"code":200,"message":"ok","results":{"list":[],"prev":null,"free_type":null}}"""),
            )

        @Suppress("UNCHECKED_CAST")
        val envelope = result as MangaXResultResp<Body>
        assertEquals("", envelope.mResults.mPrev)
        assertEquals(7, envelope.mResults.mFreeType)
    }

    @Test
    fun `修补仍失败时保留原始异常并附带第二次异常`() {
        val first = IllegalArgumentException("original")
        val second = IllegalStateException("repaired")
        var calls = 0
        val delegate =
            Converter<okhttp3.ResponseBody, Any?> { response ->
                response.close()
                if (calls++ == 0) throw first else throw second
            }
        val converter = LenientConverter(baseJson, delegate, null)
        try {
            converter.convert(body("{}"))
            fail("Expected original exception")
        } catch (actual: IllegalArgumentException) {
            assertSame(first, actual)
            assertSame(second, actual.suppressed.single())
            assertEquals(2, calls)
        }
    }

    @Test
    fun `内容违规响应照常解析`() {
        val result =
            converterFor(MangaXContentInvalidResp::class.java).convert(
                body("""{"code":210,"message":"下架","results":"别的内容"}"""),
            )
        val resp = result as MangaXContentInvalidResp
        assertEquals("别的内容", resp.mResults)
    }
}
