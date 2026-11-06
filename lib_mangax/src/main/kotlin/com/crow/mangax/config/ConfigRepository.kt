package com.crow.mangax.config

import com.crow.mangax.tools.signature.ConfigSignature
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException

/**
 * 远程配置的读取与验签。
 *
 * 流程固定为三步，顺序不能颠倒：
 * 1. 取 `<name>.json.sig`，一行十六进制，最大 128 字符；
 * 2. 取 `<name>.json` 原始字节；
 * 3. `ConfigSignature.verify(name, bytes, sig)` 通过后才交给 Moshi。
 *
 * 先取签名再取内容，是为了在内容异常大或异常慢时不必先下载完再丢弃；
 * 但签名与内容之间不是原子的，所以校验的是最终拿到的那份字节，而不是下载过程中的哈希。
 *
 * 镜像按 `MIRRORS` 顺序回退，任意一步失败（网络、非 200、验签不过、解析失败）都换下一个。
 * 全部失败返回 [Result.failure]，调用方必须把它当成"没有配置"，不许回退到未验签的内容。
 */
class ConfigRepository(
    private val client: OkHttpClient,
    private val moshi: Moshi,
    private val mirrors: List<String>,
    private val verifier: Verifier = Verifier { fileId, payload, signature ->
        ConfigSignature.verify(fileId, payload, signature)
    }
) {

    /** 抽出来便于单测注入假的验签实现。 */
    fun interface Verifier {
        fun verify(fileId: String, payload: ByteArray, signature: ByteArray): Boolean
    }

    /**
     * 读取并校验一份配置。
     *
     * @param file 仓库里的文件名，例如 `site.json`；同时作为签名域的 fileId。
     * @param type 反序列化目标，用 Moshi 的 adapter 显式传入，避免 reified 泛型带来的适配器查找开销。
     */
    fun <T> read(file: String, type: Class<T>): Result<T> {
        var lastError: Throwable? = null
        for (mirror in mirrors) {
            try {
                return Result.success(readFrom(mirror, file, type))
            } catch (error: Throwable) {
                lastError = error
            }
        }
        return Result.failure(lastError ?: IOException("没有可用的配置镜像"))
    }

    private fun <T> readFrom(mirror: String, file: String, type: Class<T>): T {
        val signatureBytes = fetch(mirror + file + SIGNATURE_SUFFIX)
        val signature = decodeSignature(signatureBytes)
        val payload = fetch(mirror + file)
        if (!verifier.verify(file, payload, signature)) {
            throw IOException("$file 验签失败")
        }
        val json = payload.decodeToString()
        return moshi.adapter(type).fromJson(json) ?: throw IOException("$file 解析结果为空")
    }

    private fun fetch(url: String): ByteArray {
        val httpUrl = url.toHttpUrl()
        val request = Request.Builder().url(httpUrl).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("$url -> HTTP ${response.code}")
            return response.body.bytes()
        }
    }

    /**
     * 签名文件是 128 位十六进制加一个换行；用十六进制而不是 base64，
     * 是因为它能直接贴进签名域的测试用例，也不受换行与填充影响。
     */
    private fun decodeSignature(bytes: ByteArray): ByteArray {
        val text = bytes.decodeToString().trim()
        if (text.length != SIGNATURE_HEX_LENGTH) throw IOException("签名长度应为 $SIGNATURE_HEX_LENGTH，实际 ${text.length}")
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
        const val SIGNATURE_SUFFIX = ".sig"
        const val SIGNATURE_BYTES = 64
        const val SIGNATURE_HEX_LENGTH = SIGNATURE_BYTES * 2
    }
}
