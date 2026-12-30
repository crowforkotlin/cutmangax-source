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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun conditionalRepository(
        mirrors: List<String> = listOf("https://one.invalid/"),
        respond: (okhttp3.Request, Response.Builder) -> Unit,
    ): ConfigRepository {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val signature = request.url.encodedPath.endsWith(".sig")
                    val response =
                        Response
                            .Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("ETag", if (signature) "\"sig\"" else "\"body\"")
                            .body((if (signature) "0".repeat(128) else "ok").toResponseBody())
                    respond(request, response)
                    response.build()
                }.build()
        return ConfigRepository(
            client,
            baseJson,
            mirrors,
            ConfigRepository.Verifier { _, bytes, sig -> bytes.decodeToString() == "ok" && sig.all { it == 0.toByte() } },
            ConfigRepository.Opener { _, _ -> """{"value":"ok"}""".toByteArray() },
        )
    }

    @Test
    fun `同一镜像分别复用签名和密文且拒绝不匹配的更新`() {
        var round = 0
        val repo =
            conditionalRepository { request, response ->
                val signature = request.url.encodedPath.endsWith(".sig")
                val tag = if (signature) "\"sig\"" else "\"body\""
                assertEquals(if (round == 0) null else tag, request.header("If-None-Match"))
                if (round == 1 && !signature) {
                    response.header("ETag", "\"changed\"").body("invalid".toResponseBody())
                } else if (round > 0) {
                    response.code(304).body("".toResponseBody())
                }
            }
        val serializer = kotlinx.serialization.serializer<Payload>()
        assertEquals("ok", repo.read("notice.json", serializer).getOrThrow().value)
        round++
        assertTrue(repo.read("notice.json", serializer).isFailure)
        round++
        assertEquals("ok", repo.read("notice.json", serializer).getOrThrow().value)
    }

    @Test
    fun `无缓存的304回退到下一镜像且不跨镜像发送标签`() {
        var fallbackCalls = 0
        val repo =
            conditionalRepository(listOf("https://one.invalid/", "https://two.invalid/")) { request, response ->
                if (request.url.host == "one.invalid") {
                    assertNull(request.header("If-None-Match"))
                    response.code(304).body("".toResponseBody())
                } else {
                    if (fallbackCalls++ >= 2) assertTrue(request.header("If-None-Match") != null)
                }
            }
        repeat(2) { repo.read("notice.json", kotlinx.serialization.serializer<Payload>()).getOrThrow() }
        assertEquals(4, fallbackCalls)
    }

    @Test
    fun `通配符不可复用且304必须对应请求版本`() {
        var second = false
        val repo =
            conditionalRepository { request, response ->
                if (request.url.encodedPath.endsWith(".sig")) {
                    assertNull(request.header("If-None-Match"))
                    response.header("ETag", "*")
                } else if (second) {
                    assertEquals("W/\"body\"", request.header("If-None-Match"))
                    response.code(304).header("ETag", "\"other\"").body("".toResponseBody())
                } else {
                    response.header("ETag", "W/\"body\"")
                }
            }
        val serializer = kotlinx.serialization.serializer<Payload>()
        repo.read("notice.json", serializer).getOrThrow()
        second = true
        assertTrue(repo.read("notice.json", serializer).isFailure)
    }

    @Test
    fun `禁止缓存和没有标签的资源下次依然完整请求`() {
        val repo =
            conditionalRepository { request, response ->
                assertNull(request.header("If-None-Match"))
                if (request.url.encodedPath.endsWith(".sig")) {
                    response.header("Cache-Control", "no-store")
                } else {
                    response.removeHeader("ETag")
                }
            }
        repeat(2) { repo.read("notice.json", kotlinx.serialization.serializer<Payload>()).getOrThrow() }
    }

    @Serializable
    data class Payload(
        @SerialName("value") val value: String = "",
    )

    private fun clientReturning(
        sealed: String,
        signature: String,
    ) = OkHttpClient
        .Builder()
        .addInterceptor { chain ->
            val name =
                chain
                    .request()
                    .url.pathSegments
                    .last()
            val body = if (name.endsWith(".sig")) signature else sealed
            Response
                .Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }.build()

    private fun repository(
        sealed: String = "ciphertext-placeholder",
        signature: String = "0".repeat(128),
        verifier: ConfigRepository.Verifier = ConfigRepository.Verifier { _, _, _ -> true },
        opener: ConfigRepository.Opener = ConfigRepository.Opener { _, _ -> """{"value":"ok"}""".toByteArray() },
    ) = ConfigRepository(clientReturning(sealed, signature), baseJson, listOf("https://example.invalid/"), verifier, opener)

    @Test
    fun `验签与解密都通过时返回对象`() {
        val result = repository().read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isSuccess)
        assertEquals("ok", result.getOrThrow().value)
    }

    @Test
    fun `验签失败时不返回任何内容`() {
        val result =
            repository(verifier = ConfigRepository.Verifier { _, _, _ -> false })
                .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue("验签失败必须是 failure", result.isFailure)
        assertNull(result.getOrNull())
    }

    @Test
    fun `解密失败时不返回任何内容`() {
        val result =
            repository(opener = ConfigRepository.Opener { _, _ -> null })
                .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue("解密失败必须是 failure", result.isFailure)
        assertNull(result.getOrNull())
    }

    @Test
    fun `解密拿到的明文交给反序列化器`() {
        var decryptedFileId: String? = null
        val result =
            repository(
                opener =
                    ConfigRepository.Opener { fileId, _ ->
                        decryptedFileId = fileId
                        """{"value":"from-native"}""".toByteArray()
                    },
            ).read("notice.json", kotlinx.serialization.serializer<Payload>())
        assertEquals("notice.json", decryptedFileId)
        assertEquals("from-native", result.getOrThrow().value)
    }

    @Test
    fun `明文不是合法 JSON 时失败而不是返回空对象`() {
        val result =
            repository(opener = ConfigRepository.Opener { _, _ -> "<html>".toByteArray() })
                .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
    }

    @Test
    fun `签名长度非法时立即失败`() {
        val result =
            repository(signature = "zz")
                .read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
    }

    @Test
    fun `超大签名在验签前失败`() {
        var verified = false
        val result =
            repository(
                signature = "0".repeat(1025),
                verifier =
                    ConfigRepository.Verifier { _, _, _ ->
                        verified = true
                        true
                    },
            ).read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertEquals(false, verified)
    }

    @Test
    fun `超大配置在验签前失败`() {
        var verified = false
        val result =
            repository(
                sealed = "x".repeat(4 * 1024 * 1024 + 1),
                verifier =
                    ConfigRepository.Verifier { _, _, _ ->
                        verified = true
                        true
                    },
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
        val failing =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("".toResponseBody())
                        .build()
                }.build()
        val repository =
            ConfigRepository(
                failing,
                baseJson,
                listOf("https://a.invalid/", "https://b.invalid/"),
                ConfigRepository.Verifier { _, _, _ -> true },
                ConfigRepository.Opener { _, _ -> "{}".toByteArray() },
            )
        val result = repository.read("site.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("HTTP 404"))
    }

    @Test
    fun `成功联网后缓存文件只写签名与密文`() {
        val cacheFile = temporaryFolder.newFile()
        val result =
            conditionalRepository { _, _ -> }
                .read("notice.json", kotlinx.serialization.serializer<Payload>(), cacheFile)
        assertEquals("ok", result.getOrThrow().value)
        // 缓存布局固定为 64 字节签名后接密文，不能落盘明文。
        val cached = cacheFile.readBytes()
        assertEquals(66, cached.size)
        assertTrue(cached.take(64).all { it == 0.toByte() })
        assertEquals("ok", cached.copyOfRange(64, cached.size).decodeToString())
        assertTrue(!cached.decodeToString().contains("""{"value":"ok"}"""))
    }

    @Test
    fun `有效快照纯本地读取不发起请求`() {
        var requests = 0
        val repo = conditionalRepository { _, _ -> requests++ }
        val cacheFile = temporaryFolder.newFile()
        val serializer = kotlinx.serialization.serializer<Payload>()
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        assertEquals(2, requests)
        assertEquals("ok", repo.readCached("notice.json", serializer, cacheFile, 60_000).getOrThrow().value)
        assertEquals(2, requests)
    }

    @Test
    fun `过期和未来时间戳的快照均被拒绝`() {
        var requests = 0
        val repo = conditionalRepository { _, _ -> requests++ }
        val serializer = kotlinx.serialization.serializer<Payload>()
        val expired = temporaryFolder.newFile()
        val future = temporaryFolder.newFile()
        repo.read("old.json", serializer, expired).getOrThrow()
        repo.read("future.json", serializer, future).getOrThrow()
        val before = requests
        val now = System.currentTimeMillis()
        assertTrue(expired.setLastModified(now - 60_000))
        assertTrue(future.setLastModified(now + 60_000))
        assertTrue(repo.readCached("old.json", serializer, expired, 1_000).isFailure)
        assertTrue(repo.readCached("future.json", serializer, future, 60_000).isFailure)
        assertEquals(before, requests)
    }

    @Test
    fun `受损快照本地读取重新校验并失败`() {
        val repo = conditionalRepository { _, _ -> }
        val cacheFile = temporaryFolder.newFile()
        val serializer = kotlinx.serialization.serializer<Payload>()
        repo.read("notice.json", serializer, cacheFile).getOrThrow()
        val damaged = cacheFile.readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        cacheFile.writeBytes(damaged)
        assertTrue(repo.readCached("notice.json", serializer, cacheFile, 60_000).isFailure)
    }

    @Test
    fun `no-store 响应丢弃已有快照`() {
        var round = 0
        val repo =
            conditionalRepository { _, response ->
                if (round > 0) response.header("Cache-Control", "no-store")
            }
        val cacheFile = temporaryFolder.newFile()
        val serializer = kotlinx.serialization.serializer<Payload>()
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        round++
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        assertTrue(repo.readCached("notice.json", serializer, cacheFile, 60_000).isFailure)
    }

    @Test
    fun `304 no-store 丢弃本地快照`() {
        var round = 0
        val repo =
            conditionalRepository { _, response ->
                if (round > 0) {
                    response
                        .code(304)
                        .header("Cache-Control", "no-store")
                        .body("".toResponseBody())
                }
            }
        val cacheFile = temporaryFolder.newFile()
        val serializer = kotlinx.serialization.serializer<Payload>()
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        round++
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        assertTrue(repo.readCached("notice.json", serializer, cacheFile, 60_000).isFailure)
    }

    @Test
    fun `截断的快照本地读取失败`() {
        val repo = conditionalRepository { _, _ -> }
        val cacheFile = temporaryFolder.newFile()
        val serializer = kotlinx.serialization.serializer<Payload>()
        repo.read("notice.json", serializer, cacheFile).getOrThrow()
        val truncated = cacheFile.readBytes().let { it.copyOf(it.size - 1) }
        cacheFile.writeBytes(truncated)
        assertTrue(repo.readCached("notice.json", serializer, cacheFile, 60_000).isFailure)
    }

    @Test
    fun `默认 cacheFile 为 null 时不改写原调用者异常类型`() {
        val repo =
            conditionalRepository(listOf("https://one.invalid/", "https://two.invalid/")) { _, _ ->
                throw java.net.UnknownHostException("dns")
            }
        val result = repo.read("notice.json", kotlinx.serialization.serializer<Payload>())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is java.net.UnknownHostException)
        assertTrue(result.exceptionOrNull() !is ConfigTransportUnavailable)
    }

    @Test
    fun `全部镜像传输异常或 5xx 时报告传输不可用`() {
        val hosts = mutableSetOf<String>()
        val mirrors = listOf("https://one.invalid/", "https://two.invalid/", "https://three.invalid/")
        val repo =
            conditionalRepository(mirrors) { request, response ->
                hosts += request.url.host
                when (request.url.host) {
                    "one.invalid" -> throw java.net.UnknownHostException("dns")
                    "two.invalid" -> throw java.net.SocketTimeoutException("timeout")
                    else -> response.code(503).message("Service Unavailable").body("".toResponseBody())
                }
            }
        val result = repo.read("notice.json", kotlinx.serialization.serializer<Payload>(), temporaryFolder.newFile())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is ConfigTransportUnavailable)
        assertEquals(setOf("one.invalid", "two.invalid", "three.invalid"), hosts)
    }

    @Test
    fun `404 与传输异常混合时不算传输不可用`() {
        val hosts = mutableSetOf<String>()
        val repo =
            conditionalRepository(listOf("https://one.invalid/", "https://two.invalid/")) { request, response ->
                hosts += request.url.host
                if (request.url.host == "one.invalid") {
                    response.code(404).message("Not Found").body("".toResponseBody())
                } else {
                    throw java.net.UnknownHostException("dns")
                }
            }
        val result = repo.read("notice.json", kotlinx.serialization.serializer<Payload>(), temporaryFolder.newFile())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() !is ConfigTransportUnavailable)
        assertEquals(setOf("one.invalid", "two.invalid"), hosts)
    }

    @Test
    fun `坏签名失败不归类为传输不可用`() {
        val repo =
            conditionalRepository { request, response ->
                if (request.url.encodedPath.endsWith(".sig")) {
                    response.body("zz".toResponseBody())
                }
            }
        val result = repo.read("notice.json", kotlinx.serialization.serializer<Payload>(), temporaryFolder.newFile())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() !is ConfigTransportUnavailable)
    }

    @Test
    fun `损坏旧缓存被在线替换且无法校验的更新不覆盖有效快照`() {
        val cacheFile = temporaryFolder.newFile()
        // 旧内容不足最小快照长度，用于确认在线读取会替换损坏的本地文件。
        cacheFile.writeBytes("bad-old-cache".toByteArray())
        var rejectUpdate = false
        val repo =
            conditionalRepository { request, response ->
                if (rejectUpdate && !request.url.encodedPath.endsWith(".sig")) {
                    response.header("ETag", "\"changed\"").body("invalid".toResponseBody())
                }
            }
        val serializer = kotlinx.serialization.serializer<Payload>()
        assertEquals("ok", repo.read("notice.json", serializer, cacheFile).getOrThrow().value)
        assertEquals("ok", repo.readCached("notice.json", serializer, cacheFile, 60_000).getOrThrow().value)
        rejectUpdate = true
        assertTrue(repo.read("notice.json", serializer, cacheFile).isFailure)
        // 校验失败不得落盘，原有有效快照仍需可供本地读取。
        assertEquals("ok", repo.readCached("notice.json", serializer, cacheFile, 60_000).getOrThrow().value)
    }
}
