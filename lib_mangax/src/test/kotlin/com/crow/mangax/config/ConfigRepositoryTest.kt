package com.crow.mangax.config

import com.crow.base.tools.extensions.baseJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置读取链路：验签 → 解密 → 反序列化。
 *
 * 用固定字节代替网络，覆盖三类会让配置"悄悄失效"的情况：
 * 1. 签名与解密都通过 → 正常拿到对象
 * 2. 验签失败 → 不返回半成品
 * 3. 解密失败（密文被改或文件名不符）→ 同样不返回内容
 *
 * 真实的加解密由 native 完成，这里用可注入的 Opener 验证调用顺序与失败传播。
 */
class ConfigRepositoryTest {

    @Serializable
    data class Payload(
        @SerialName("value") val value: String = ""
    )

    private fun clientReturning(sealed: String, signature: String) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val name = chain.request().url.pathSegments.last()
            val body = if (name.endsWith(".sig")) signature else sealed
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }
        .build()

    private fun repository(
        sealed: String = "ciphertext-placeholder",
        signature: String = "0".repeat(128),
        verifier: ConfigRepository.Verifier = ConfigRepository.Verifier { _, _, _ -> true },
        opener: ConfigRepository.Opener = ConfigRepository.Opener { _, _ -> """{"value":"ok"}""".toByteArray() }
    ) = ConfigRepository(clientReturning(sealed, signature), baseJson, listOf("https://example.invalid/"), verifier, opener)

    @Test
    fun `验签与解密都通过时返回对象`() {
        val result = repository().read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isSuccess)
        assertEquals("ok", result.getOrThrow().value)
    }

    @Test
    fun `验签失败时不返回任何内容`() {
        val result = repository(verifier = ConfigRepository.Verifier { _, _, _ -> false })
            .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue("验签失败必须是 failure", result.isFailure)
        assertNull(result.getOrNull())
    }

    @Test
    fun `解密失败时不返回任何内容`() {
        val result = repository(opener = ConfigRepository.Opener { _, _ -> null })
            .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue("解密失败必须是 failure", result.isFailure)
        assertNull(result.getOrNull())
    }

    @Test
    fun `解密拿到的明文交给反序列化器`() {
        var decryptedFileId: String? = null
        val result = repository(
            opener = ConfigRepository.Opener { fileId, _ ->
                decryptedFileId = fileId
                """{"value":"from-native"}""".toByteArray()
            }
        ).read("notice.json", kotlinx.serialization.serializer<Payload>())
        assertEquals("notice.json", decryptedFileId)
        assertEquals("from-native", result.getOrThrow().value)
    }

    @Test
    fun `明文不是合法 JSON 时失败而不是返回空对象`() {
        val result = repository(opener = ConfigRepository.Opener { _, _ -> "<html>".toByteArray() })
            .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
    }

    @Test
    fun `签名长度非法时立即失败`() {
        val result = repository(signature = "zz")
            .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
    }

    @Test
    fun `超大签名在验签前失败`() {
        var verified = false
        val result = repository(
            signature = "0".repeat(1025),
            verifier = ConfigRepository.Verifier { _, _, _ -> verified = true; true }
        ).read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertEquals(false, verified)
    }

    @Test
    fun `超大配置在验签前失败`() {
        var verified = false
        val result = repository(
            sealed = "x".repeat(4 * 1024 * 1024 + 1),
            verifier = ConfigRepository.Verifier { _, _, _ -> verified = true; true }
        ).read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertEquals(false, verified)
    }

    @Test
    fun `取消异常直接传播而不是回退镜像`() {
        val cancelled = kotlinx.coroutines.CancellationException("cancelled")
        try {
            repository(verifier = ConfigRepository.Verifier { _, _, _ -> throw cancelled })
                .read("site.json", kotlinx.serialization.serializer<Payload>())
            org.junit.Assert.fail("Expected cancellation")
        } catch (actual: kotlinx.coroutines.CancellationException) {
            org.junit.Assert.assertSame(cancelled, actual)
        }
    }

    @Test
    fun `所有镜像都 404 时返回 failure`() {
        val failing = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val repository = ConfigRepository(
            failing, baseJson,
            listOf("https://a.invalid/", "https://b.invalid/"),
            ConfigRepository.Verifier { _, _, _ -> true },
            ConfigRepository.Opener { _, _ -> "{}".toByteArray() }
        )
        val result = repository.read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("HTTP 404"))
    }
}
