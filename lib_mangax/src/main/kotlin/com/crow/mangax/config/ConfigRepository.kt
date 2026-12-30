package com.crow.mangax.config

import com.crow.base.application.AppMessage
import com.crow.mangax.tools.signature.ConfigSignature
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 仅在提供了磁盘缓存且所有镜像都因明确网络异常失败时使用。 */
class ConfigTransportUnavailable(
    cause: Throwable,
) : IOException(cause.message, cause)

private class HttpStatusException(
    val code: Int,
    url: String,
) : IOException("$url -> HTTP $code")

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
     * @param cacheFile 可选的私有磁盘缓存；仅完整校验且两响应均非 no-store 时原子写入。
     */
    fun <T> read(
        file: String,
        serializer: KSerializer<T>,
        cacheFile: File? = null,
    ): Result<T> {
        var lastError: Throwable? = null
        var transportOnly = true
        for (mirror in mirrors) {
            try {
                return Result.success(readFrom(mirror, file, serializer, cacheFile))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                if (!isTransportFailure(error)) transportOnly = false
            }
        }
        if (lastError != null && cacheFile != null && transportOnly) {
            return Result.failure(ConfigTransportUnavailable(lastError))
        }
        return Result.failure(lastError ?: IOException(AppMessage.CONFIG_MIRRORS()))
    }

    /**
     * 只读磁盘缓存，不发起网络请求；过期、未来时间、长度越界、截断或尾部多余字节都返回失败。
     * 校验、解密和解析复用在线读取的同一流程。
     */
    fun <T> readCached(
        file: String,
        serializer: KSerializer<T>,
        cacheFile: File,
        maxAgeMillis: Long,
    ): Result<T> =
        try {
            val now = System.currentTimeMillis()
            val modified = cacheFile.lastModified()
            if (modified <= 0L || modified > now || now - modified >= maxAgeMillis) {
                throw IOException(AppMessage.CONFIG_CACHE())
            }
            val length = cacheFile.length()
            if (length <= SIGNATURE_BYTES || length > SIGNATURE_BYTES.toLong() + MAX_CONFIG_SIZE) {
                throw IOException(AppMessage.CONFIG_CACHE())
            }
            val signature = ByteArray(SIGNATURE_BYTES)
            val sealed = ByteArray(length.toInt() - SIGNATURE_BYTES)
            DataInputStream(FileInputStream(cacheFile)).use { input ->
                input.readFully(signature)
                input.readFully(sealed)
                if (input.read() != -1) throw IOException(AppMessage.CONFIG_CACHE())
            }
            Result.success(verifyAndDecode(file, serializer, signature, sealed))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }

    private data class Resource(
        val bytes: ByteArray,
        val etag: String?,
        val noStore: Boolean = false,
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
        cacheFile: File?,
    ): T {
        val url = mirror + file
        val previous = synchronized(snapshots) { snapshots[url] }
        val sign = fetch(url + SIGNATURE_SUFFIX, MAX_SIGNATURE_SIZE, previous?.signature, cacheFile)
        val signature = decodeSignature(sign.bytes)
        val payload = fetch(url, MAX_CONFIG_SIZE, previous?.payload, cacheFile)
        val sealed = payload.bytes
        val noStore = sign.noStore || payload.noStore
        val result = verifyAndDecode(file, serializer, signature, sealed)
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
        if (cacheFile != null && !noStore) writeCache(cacheFile, signature, sealed)
        return result
    }

    private fun <T> verifyAndDecode(
        file: String,
        serializer: KSerializer<T>,
        signature: ByteArray,
        sealed: ByteArray,
    ): T {
        // 顺序不能颠倒：先验签再解密。
        // 验签确认"这份密文是持私钥者发布的"，解密确认"密文没被篡改、文件名没被改过"。
        if (!verifier.verify(file, sealed, signature)) {
            throw IOException(AppMessage.CONFIG_SIGN(file))
        }
        val plain = opener.open(file, sealed) ?: throw IOException(AppMessage.CONFIG_OPEN(file))
        return json.decodeFromString(serializer, plain.decodeToString())
    }

    // 临时文件与目标同目录，关闭后原子替换；缓存失败不能影响已经成功的在线结果。
    private fun writeCache(
        cacheFile: File,
        signature: ByteArray,
        sealed: ByteArray,
    ) {
        val target = cacheFile.absoluteFile
        var temp: File? = null
        try {
            val file = File.createTempFile("config-", ".tmp", target.parentFile)
            temp = file
            FileOutputStream(file).use { output ->
                output.write(signature)
                output.write(sealed)
            }
            // 同目录原子替换由依赖库兼容 Android API 23，目标已存在时直接替换旧缓存。
            FileSystem.SYSTEM.atomicMove(file.toOkioPath(), target.toOkioPath())
            // 原子移动成功后临时路径已不存在，不再重复删除。
            temp = null
        } catch (_: Exception) {
            // 写入或替换失败时仅清理临时文件，保留在线读取结果。
        } finally {
            temp?.let(::deleteQuietly)
        }
    }

    private fun deleteQuietly(file: File) {
        // 清理失败不能影响在线结果。
        runCatching { file.delete() }
    }

    private fun isTransportFailure(error: Throwable): Boolean {
        if (error is UnknownHostException) return true
        if (error is SocketException) return true
        if (error is SocketTimeoutException) return true
        if (error is EOFException) return true
        if (error is HttpStatusException) {
            return error.code == 408 || error.code == 429 || error.code in 500..599
        }
        return false
    }

    private fun fetch(
        url: String,
        maxBytes: Int,
        cached: Resource?,
        cacheFile: File?,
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
            val noStore = response.cacheControl.noStore
            if (cacheFile != null && noStore) deleteQuietly(cacheFile)
            if (response.code == 304) {
                if (cached == null) throw IOException(AppMessage.CONFIG_CACHE())
                if (etag != null && etag.removePrefix("W/") != cached.etag?.removePrefix("W/")) {
                    throw IOException(AppMessage.CONFIG_ETAG())
                }
                return if (noStore) cached.copy(etag = null, noStore = true) else cached
            }
            if (!response.isSuccessful) throw HttpStatusException(response.code, url)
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
            return Resource(bytes, etag.takeUnless { noStore }, noStore)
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
