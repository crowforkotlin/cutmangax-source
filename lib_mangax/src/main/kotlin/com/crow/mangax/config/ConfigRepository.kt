package com.crow.mangax.config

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
 * 镜像按 `mirrors` 顺序回退，任意一步失败（网络、非 2xx、验签不过、解析失败）都换下一个。
 * 全部失败返回 [Result.failure]，调用方必须把它当成"没有配置"，不许回退到未验签的内容。
 */
class ConfigRepository(
    private val client: OkHttpClient,
    private val json: Json,
    private val mirrors: List<String>,
    private val verifier: Verifier = Verifier { fileId, payload, signature ->
        ConfigSignature.verify(fileId, payload, signature)
    },
    private val opener: Opener = Opener { fileId, sealed -> ConfigSignature.open(fileId, sealed) }
) {

    /** 抽出来便于单测注入假的验签实现。 */
    fun interface Verifier {
        fun verify(fileId: String, payload: ByteArray, signature: ByteArray): Boolean
    }

    /** 同理，解密抽成接口，测试不需要真实密钥。 */
    fun interface Opener {
        fun open(fileId: String, sealed: ByteArray): ByteArray?
    }

    /**
     * 读取并校验一份配置。
     *
     * @param file 仓库里的文件名，例如 `site.json`；同时作为签名域的 fileId。
     * @param serializer 目标类型的序列化器，由调用方显式传入，避免 reified 在此处丢失类型。
     */
    fun <T> read(file: String, serializer: KSerializer<T>): Result<T> {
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
        return Result.failure(lastError ?: IOException("没有可用的配置镜像"))
    }

    private fun <T> readFrom(mirror: String, file: String, serializer: KSerializer<T>): T {
        val signatureBytes = fetch(mirror + file + SIGNATURE_SUFFIX, MAX_SIGNATURE_SIZE)
        val signature = decodeSignature(signatureBytes)
        val sealed = fetch(mirror + file, MAX_CONFIG_SIZE)

        // 顺序不能颠倒：先验签再解密。
        // 验签确认"这份密文是持私钥者发布的"，解密确认"密文没被篡改、文件名没被改过"。
        if (!verifier.verify(file, sealed, signature)) {
            throw IOException("$file 验签失败")
        }
        val plain = opener.open(file, sealed) ?: throw IOException("$file 解密失败")
        return json.decodeFromString(serializer, plain.decodeToString())
    }

    private fun fetch(url: String, maxBytes: Int): ByteArray {
        val request = Request.Builder().url(url.toHttpUrl()).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("$url -> HTTP ${response.code}")
            val body = response.body
            if (body.contentLength() > maxBytes) throw IOException("配置响应超过 $maxBytes 字节")
            // 同时限制流式读取，覆盖 chunked 响应和不可信的 Content-Length。
            return body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - output.size() + 1))
                    if (count == -1) break
                    if (output.size() + count > maxBytes) throw IOException("配置响应超过 $maxBytes 字节")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        }
    }

    /**
     * 签名文件是 128 位十六进制加一个换行；用十六进制而不是 base64，
     * 是因为它能直接贴进签名域的测试用例，也不受换行与填充影响。
     */
    private fun decodeSignature(bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString().trim()
        if (text.length != SIGNATURE_HEX_LENGTH) {
            throw IOException("签名长度应为 $SIGNATURE_HEX_LENGTH，实际 ${text.length}")
        }
        val result = ByteArray(SIGNATURE_BYTES)
        for (index in result.indices) {
            val high = Character.digit(text[index * 2], 16)
            val low = Character.digit(text[index * 2 + 1], 16)
            if (high < 0 || low < 0) throw IOException("签名不是十六进制")
            result[index] = ((high shl 4) or low).toByte()
        }
        return result
    }

    private companion object {
        // 配置是小型 JSON；分别限制签名与密文，避免异常响应占满内存。
        const val MAX_SIGNATURE_SIZE = 1024
        const val MAX_CONFIG_SIZE = 4 * 1024 * 1024
        const val SIGNATURE_SUFFIX = ".sig"
        const val SIGNATURE_BYTES = 64
        const val SIGNATURE_HEX_LENGTH = SIGNATURE_BYTES * 2
    }
}
