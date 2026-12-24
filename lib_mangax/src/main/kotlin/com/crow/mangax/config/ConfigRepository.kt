package com.crow.mangax.config

import com.crow.base.application.AppMessage
import com.crow.mangax.tools.signature.ConfigSignature
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * 远程配置的读取、验签与解密。
 *
 * 流程固定为四步，顺序不能颠倒：
 * 1. 取 `<name>.json.sig`，一行十六进制，128 字符；
 * 2. 取 `<name>.json` 原始字节（**密文**，仓库里不放明文）；
 * 3. `ConfigSignature.verify(name, bytes, sig)` 验签，确认这份密文由持私钥者发布；
 * 4. `ConfigSignature.open(name, bytes)` 解密并校验 Poly1305 标签，得到明文。
 *
 * 两步都要做：签名挡"换成别人写的内容"，标签挡"密文被改动或文件名被换"。
 *
 * 先取签名再取内容，是为了在内容异常大或异常慢时不必先下载完再丢弃；
 * 但签名与内容之间不是原子的，所以校验的是最终拿到的那份字节，而不是下载过程中的哈希。
 *
 * 304 只复用本次条件请求对应的字节，仍需完整验签、解密和解析。任一步失败都按镜像顺序回退。
 * 全部失败返回 [Result.failure]，调用方必须把它当成"没有配置"，不许回退到未验签的内容。
 */
class ConfigRepository(
    private val client: OkHttpClient,
    private val json: Json,
    private val mirrors: List<String>,
    private val verifier: Verifier =
        Verifier { fileId, payload, signature ->
            ConfigSignature.verify(fileId, payload, signature)
        },
    private val opener: Opener = Opener { fileId, sealed -> ConfigSignature.open(fileId, sealed) },
) {
    /** 抽出来便于单测注入假的验签实现。 */
    fun interface Verifier {
        fun verify(
            fileId: String,
            payload: ByteArray,
            signature: ByteArray,
        ): Boolean
    }

    /** 同理，解密抽成接口，测试不需要真实密钥。 */
    fun interface Opener {
        fun open(
            fileId: String,
            sealed: ByteArray,
        ): ByteArray?
    }

    /**
     * 读取并校验一份配置。
     *
     * @param file 仓库里的文件名，例如 `site.json`；同时作为签名域的 fileId。
     * @param serializer 目标类型的序列化器，由调用方显式传入，避免 reified 在此处丢失类型。
     */
    fun <T> read(
        file: String,
        serializer: KSerializer<T>,
    ): Result<T> {
        var lastError: Throwable? = null
        for (mirror in mirrors) {
            try {
                return Result.success(readFrom(mirror, file, serializer))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
            }
        }
        return Result.failure(lastError ?: IOException(AppMessage.CONFIG_MIRRORS()))
    }

    private data class Resource(
        val bytes: ByteArray,
        val etag: String?,
    )

    private data class Snapshot(
        val signature: Resource?,
        val payload: Resource?,
    )

    // 签名和密文可能分批发布。按镜像和文件保留同一次校验通过的快照，不缓存明文。
    private val snapshots = LinkedHashMap<String, Snapshot>(8, 0.75f, true)

    private fun <T> readFrom(
        mirror: String,
        file: String,
        serializer: KSerializer<T>,
    ): T {
        val url = mirror + file
        val previous = synchronized(snapshots) { snapshots[url] }
        val sign = fetch(url + SIGNATURE_SUFFIX, MAX_SIGNATURE_SIZE, previous?.signature)
        val signature = decodeSignature(sign.bytes)
        val payload = fetch(url, MAX_CONFIG_SIZE, previous?.payload)
        val sealed = payload.bytes

        // 顺序不能颠倒：先验签再解密。
        // 验签确认"这份密文是持私钥者发布的"，解密确认"密文没被篡改、文件名没被改过"。
        if (!verifier.verify(file, sealed, signature)) {
            throw IOException(AppMessage.CONFIG_SIGN(file))
        }
        val plain = opener.open(file, sealed) ?: throw IOException(AppMessage.CONFIG_OPEN(file))
        val result = json.decodeFromString(serializer, plain.decodeToString())
        synchronized(snapshots) {
            // 并发轮询时，较晚结束的旧请求不能覆盖另一轮已经更新的快照。
            if (snapshots[url] === previous) {
                val sigCache = sign.takeIf { it.etag != null }
                val bodyCache = payload.takeIf { it.etag != null && it.bytes.size <= MAX_CACHED_SIZE }
                if (sigCache == null && bodyCache == null) {
                    snapshots.remove(url)
                } else {
                    snapshots[url] = Snapshot(sigCache, bodyCache)
                    if (snapshots.size > MAX_SNAPSHOTS) snapshots.remove(snapshots.keys.first())
                }
            }
        }
        return result
    }

    private fun fetch(
        url: String,
        maxBytes: Int,
        cached: Resource?,
    ): Resource {
        val request =
            Request
                .Builder()
                .url(url.toHttpUrl())
                .apply {
                    cached?.etag?.let { header("If-None-Match", it) }
                }.build()
        client.newCall(request).execute().use { response ->
            // 通配符会匹配任意版本，不能当作当前文件的版本标记。
            val etag = response.header("ETag")?.takeIf { it.length <= 512 && ENTITY_TAG.matches(it) }
            if (response.code == 304) {
                if (cached == null) throw IOException(AppMessage.CONFIG_CACHE())
                if (etag != null && etag.removePrefix("W/") != cached.etag?.removePrefix("W/")) {
                    throw IOException(AppMessage.CONFIG_ETAG())
                }
                return if (response.cacheControl.noStore) cached.copy(etag = null) else cached
            }
            if (!response.isSuccessful) throw IOException("$url -> HTTP ${response.code}")
            val body = response.body
            if (body.contentLength() > maxBytes) throw IOException(AppMessage.CONFIG_LIMIT(maxBytes))
            // 同时限制流式读取，覆盖 chunked 响应和不可信的 Content-Length。
            val bytes =
                body.byteStream().use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - output.size() + 1))
                        if (count == -1) break
                        if (output.size() + count > maxBytes) throw IOException(AppMessage.CONFIG_LIMIT(maxBytes))
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            return Resource(bytes, etag.takeUnless { response.cacheControl.noStore })
        }
    }

    /**
     * 签名文件是 128 位十六进制加一个换行；用十六进制而不是 base64，
     * 是因为它能直接贴进签名域的测试用例，也不受换行与填充影响。
     */
    private fun decodeSignature(bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString().trim()
        if (text.length != SIGNATURE_HEX_LENGTH) {
            throw IOException(AppMessage.CONFIG_LENGTH(SIGNATURE_HEX_LENGTH, text.length))
        }
        val result = ByteArray(SIGNATURE_BYTES)
        for (index in result.indices) {
            val high = Character.digit(text[index * 2], 16)
            val low = Character.digit(text[index * 2 + 1], 16)
            if (high < 0 || low < 0) throw IOException(AppMessage.CONFIG_HEX())
            result[index] = ((high shl 4) or low).toByte()
        }
        return result
    }

    private companion object {
        val ENTITY_TAG = Regex("(?:W/)?\"[!#-~]*\"")

        // 配置是小型 JSON；分别限制签名与密文，避免异常响应占满内存。
        const val MAX_SIGNATURE_SIZE = 1024
        const val MAX_CONFIG_SIZE = 4 * 1024 * 1024
        const val MAX_CACHED_SIZE = 256 * 1024
        const val MAX_SNAPSHOTS = 8
        const val SIGNATURE_SUFFIX = ".sig"
        const val SIGNATURE_BYTES = 64
        const val SIGNATURE_HEX_LENGTH = SIGNATURE_BYTES * 2
    }
}
