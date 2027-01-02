package com.crow.module_main.ui.view

import com.crow.module_main.model.config.UpdateLaunch
import com.crow.module_main.model.config.isValidApkDigest
import com.crow.module_main.model.config.resolveUpdateLaunch
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Properties

internal class InvalidUpdatePackage : IOException("Unexpected update package")

/** 只有同一目标版本、同一资源和同一服务端校验标记才允许拼接。 */
internal class UpdateDownload(
    private val directory: File,
    private val client: Call.Factory,
    private val verify: (File, Long) -> Boolean,
) {
    private val target = File(directory, UPDATE_APK_NAME)
    private val metadata = File(directory, UPDATE_METADATA_NAME)

    @Volatile private var active: Call? = null

    @Volatile private var cancelled = false

    fun cancel() {
        cancelled = true
        active?.cancel()
    }

    private fun checkActive() {
        if (cancelled) throw IOException("Cancelled")
    }

    fun download(
        url: String,
        version: Long,
        sha256: String? = null,
        progress: (Long, Long) -> Unit = { _, _ -> },
    ): File {
        require(version in 1L..Int.MAX_VALUE.toLong())
        require(resolveUpdateLaunch(online = true, inAppUpdate = true, url = url) == UpdateLaunch.IN_APP)
        require(isValidApkDigest(sha256))
        checkActive()
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cache unavailable")
        val identity =
            version.toString() + "-" + MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val saved =
            runCatching {
                if (!metadata.isFile || metadata.length() > UPDATE_METADATA_MAX_BYTES) return@runCatching null
                Properties().apply { metadata.inputStream().use { load(it) } }
            }.getOrNull()
                ?.takeIf { it.getProperty(UPDATE_ID_KEY) == identity }
        val total = saved?.getProperty(UPDATE_SIZE_KEY)?.toLongOrNull() ?: -1
        if (total > 0 && target.length() == total && matches(target, version, sha256)) {
            checkActive()
            return target
        }
        discard(target)
        // 分片的边界、标识和落盘统一交给 ApkTransfer。只有通过安装校验的文件才能复用。
        val transfer = ApkTransfer(directory, version.toInt(), url)
        var restarted = false
        repeat(64) {
            checkActive()
            val validator = transfer.validator
            val offset = if (validator == null) 0L else transfer.offset
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("Accept-Encoding", "identity")
                    .apply {
                        if (offset > 0 && validator != null) {
                            header("Range", "bytes=$offset-")
                            header("If-Range", validator)
                        }
                    }.build()
            val call = client.newCall(request)
            active = call
            val candidate =
                try {
                    checkActive()
                    call.execute().use { response ->
                        if (!response.request.url.isHttps) throw IOException("Unexpected redirect")
                        if (offset == 0L && response.code == 206) throw IOException("Unsolicited range")
                        val tag =
                            response.header("ETag")?.takeIf { it.startsWith('"') && it.endsWith('"') }
                                ?: response.header("Last-Modified")
                        transfer.receive(
                            response.code,
                            response.body.contentLength(),
                            response.header("Content-Range"),
                            tag,
                            response.body.byteStream(),
                        ) { written, expected ->
                            checkActive()
                            progress(written, expected)
                            checkActive()
                        }
                    }
                } catch (_: ApkTransfer.MoreRanges) {
                    return@repeat
                } catch (error: IOException) {
                    checkActive()
                    if (!restarted && offset > 0L && transfer.offset == 0L) {
                        restarted = true
                        return@repeat
                    }
                    throw error
                } finally {
                    active = null
                }
            try {
                checkActive()
                if (!matches(candidate, version, sha256)) {
                    if (!restarted && offset > 0L) {
                        restarted = true
                        return@repeat
                    }
                    throw InvalidUpdatePackage()
                }
                checkActive()
                save(identity, candidate.length())
                checkActive()
                if (!candidate.renameTo(target)) throw IOException("Cannot publish update")
                return target
            } finally {
                candidate.delete()
            }
        }
        throw IOException("Too many partial responses")
    }

    private fun matches(
        file: File,
        version: Long,
        expected: String?,
    ): Boolean {
        if (expected != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!expected.equals(actual, ignoreCase = true)) return false
        }
        return verify(file, version)
    }

    private fun discard(file: File) {
        if (file.exists() && !file.delete()) throw IOException("Cache unavailable")
    }

    private fun save(
        id: String,
        total: Long,
    ) {
        val values = Properties()
        values.setProperty(UPDATE_ID_KEY, id)
        values.setProperty(UPDATE_SIZE_KEY, total.toString())
        val pending = File(directory, "update.properties.tmp")
        pending.outputStream().use { values.store(it, null) }
        if (!pending.renameTo(metadata)) {
            // 有些文件系统禁止直接覆盖。即使替换中断，缺失的元数据也只会触发完整重下。
            discard(metadata)
            if (!pending.renameTo(metadata)) throw IOException("Cannot save update state")
        }
    }
}
