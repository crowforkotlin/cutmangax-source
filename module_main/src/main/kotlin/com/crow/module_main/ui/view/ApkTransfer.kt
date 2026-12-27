package com.crow.module_main.ui.view

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

// 固定文件名；版本和 URL 写入元数据并在读取时校验，避免旧分片被复用。
internal class ApkTransfer(
    private val dir: File,
    private val version: Int,
    private val url: String,
) {
    private val lock = Any()
    private val partFile = File(dir, "update.apk.part")
    private val metaFile = File(dir, "update.apk.meta")
    private val metaTmpFile = File(dir, "update.apk.meta.tmp")
    private val readyFile = File(dir, "update.apk")

    val offset: Long
        get() = synchronized(lock) { loadStateLocked().offset }

    val validator: String?
        get() = synchronized(lock) { loadStateLocked().validator }

    fun reset() {
        synchronized(lock) {
            cleanupPartialLocked()
            deleteQuietly(readyFile)
        }
    }

    @Throws(IOException::class)
    fun receive(
        code: Int,
        length: Long,
        range: String?,
        etag: String?,
        input: InputStream,
        progress: (Long, Long) -> Unit,
    ): File =
        synchronized(lock) {
            when (code) {
                200 -> receiveFull(length, etag, input, progress)
                206 -> receiveRange(length, range, etag, input, progress)
                416 -> {
                    cleanupPartialLocked()
                    throw IOException("HTTP 416")
                }
                else -> throw IOException("unexpected HTTP status $code")
            }
        }

    private fun receiveFull(
        length: Long,
        etag: String?,
        input: InputStream,
        progress: (Long, Long) -> Unit,
    ): File {
        if (length < -1L) throw IOException("invalid Content-Length: $length")
        val validator = strongValidator(etag)
        // 200 代表完整表示，即使服务端忽略 Range 也必须清空旧分片并从零写入。
        resetForFull()
        if (length == 0L) throw IOException("empty response")
        ensureDir()
        writeMeta(Meta(version, url, validator, length))
        return writeBody(input, 0, length, length, progress)
    }

    private fun receiveRange(
        length: Long,
        range: String?,
        etag: String?,
        input: InputStream,
        progress: (Long, Long) -> Unit,
    ): File {
        val state = loadStateLocked()
        if (state.offset <= 0L) {
            cleanupPartialLocked()
            throw IOException("no partial data for 206")
        }
        val contentRange = parseContentRange(range)
        if (contentRange == null) {
            cleanupPartialLocked()
            throw IOException("invalid Content-Range: $range")
        }
        val responseEtag = strongValidator(etag)
        val expectedLength = contentRange.end - contentRange.start + 1L
        if (contentRange.start != state.offset ||
            length != expectedLength ||
            responseEtag != state.validator ||
            (state.total > 0L && state.total != contentRange.total)
        ) {
            // 范围或校验器不一致时不能拼接，清理后让调用方从 200 重试。
            cleanupPartialLocked()
            throw IOException("invalid 206 response")
        }
        if (state.total < 0L) {
            // 接受 206 的总长后立即绑定，后续分片必须使用同一总长。
            writeMeta(Meta(version, url, state.validator, contentRange.total))
        }
        return writeBody(input, state.offset, expectedLength, contentRange.total, progress)
    }

    class MoreRanges : IOException()

    private fun writeBody(
        input: InputStream,
        start: Long,
        length: Long,
        total: Long,
        progress: (Long, Long) -> Unit,
    ): File {
        if (partFile.length() != start) {
            cleanupPartialLocked()
            throw IOException("partial length changed")
        }
        var received = 0L
        // 短读与断网保留已落盘的字节，下一次按实际文件大小续传。
        FileOutputStream(partFile, start > 0).use { out ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n == 0 || (length >= 0 && n > length - received)) {
                    cleanupPartialLocked()
                    throw IOException("unexpected response size")
                }
                out.write(buffer, 0, n)
                received += n
                progress(start + received, total)
            }
        }
        if (received == 0L || (length >= 0 && received != length)) throw IOException("truncated response")
        // 单次请求可能只覆盖剩余范围的一部分，继续请求下一段。
        if (total > start + received) throw MoreRanges()
        return finalizeLocked()
    }

    private fun loadStateLocked(): State {
        if (!dir.isDirectory) return EMPTY
        val meta = readMeta()
        if (meta == null || meta.version != version || meta.url != url) {
            cleanupPartialLocked()
            return EMPTY
        }
        if (!partFile.isFile) {
            cleanupPartialLocked()
            return EMPTY
        }
        val length = partFile.length()
        if (length <= 0L || (meta.total > 0L && length >= meta.total)) {
            cleanupPartialLocked()
            return EMPTY
        }
        return State(length, meta.etag, meta.total)
    }

    private fun readMeta(): Meta? {
        if (!metaFile.isFile) return null
        return try {
            DataInputStream(metaFile.inputStream().buffered()).use { input ->
                if (input.readUTF() != META_MAGIC) return null
                val target = input.readInt()
                val link = input.readUTF()
                val tag = input.readUTF().ifEmpty { null }
                val size = input.readLong()
                if (size < -1 || size == 0L || tag != strongValidator(tag) || input.read() != -1) return null
                Meta(target, link, tag, size)
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun writeMeta(meta: Meta) {
        ensureDir()
        try {
            DataOutputStream(metaTmpFile.outputStream().buffered()).use { out ->
                out.writeUTF(META_MAGIC)
                out.writeInt(meta.version)
                out.writeUTF(meta.url)
                out.writeUTF(meta.etag.orEmpty())
                out.writeLong(meta.total)
            }
            if (!metaTmpFile.renameTo(metaFile)) {
                if (metaFile.exists() && !metaFile.delete()) {
                    throw IOException("cannot replace metadata")
                }
                if (!metaTmpFile.renameTo(metaFile)) {
                    throw IOException("cannot commit metadata")
                }
            }
        } catch (e: IOException) {
            deleteQuietly(metaTmpFile)
            throw e
        }
    }

    private fun finalizeLocked(): File {
        if (readyFile.exists() && !readyFile.delete()) {
            throw IOException("cannot delete old ready file")
        }
        if (!partFile.renameTo(readyFile)) {
            try {
                partFile.inputStream().use { input ->
                    readyFile.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (e: IOException) {
                deleteQuietly(readyFile)
                throw e
            }
            if (readyFile.length() != partFile.length()) {
                deleteQuietly(readyFile)
                throw IOException("copy length mismatch")
            }
            deleteQuietly(partFile)
        }
        deleteQuietly(metaFile)
        deleteQuietly(metaTmpFile)
        return readyFile
    }

    private fun resetForFull() {
        cleanupPartialLocked()
        if (readyFile.exists() && !readyFile.delete()) {
            throw IOException("cannot delete old ready file")
        }
    }

    private fun cleanupPartialLocked() {
        deleteQuietly(metaFile)
        deleteQuietly(metaTmpFile)
        deleteQuietly(partFile)
    }

    private fun ensureDir() {
        if (dir.isDirectory) return
        if (dir.exists() || !dir.mkdirs()) {
            if (!dir.isDirectory) throw IOException("cache dir unavailable: $dir")
        }
    }

    private fun parseContentRange(header: String?): ContentRange? {
        val value = header?.trim() ?: return null
        val match = CONTENT_RANGE.matchEntire(value) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        if (end < start || total <= end) return null
        return ContentRange(start, end, total)
    }

    private fun strongValidator(raw: String?): String? {
        if (raw == null) return null
        val value = raw.trim()
        // 仅在没有强 ETag 时，允许使用服务端返回的标准 HTTP 日期作为 If-Range。
        if (HTTP_DATE.matches(value)) return value
        if (value.startsWith("W/", ignoreCase = true)) return null
        if (value.length < 2 || value[0] != '"' || value[value.length - 1] != '"') return null
        for (i in 1 until value.length - 1) {
            val c = value[i]
            if (c == '"' || c.code !in 33..126) return null
        }
        return value
    }

    private fun deleteQuietly(file: File): Boolean =
        try {
            !file.exists() || file.delete()
        } catch (_: SecurityException) {
            false
        }

    private data class Meta(
        val version: Int,
        val url: String,
        val etag: String?,
        val total: Long,
    )

    private data class State(
        val offset: Long,
        val validator: String?,
        val total: Long,
    )

    private data class ContentRange(
        val start: Long,
        val end: Long,
        val total: Long,
    )

    private companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val META_MAGIC = "apk-transfer-1"
        private val EMPTY = State(0L, null, -1L)
        private val HTTP_DATE = Regex("""[A-Za-z]{3}, [0-9]{2} [A-Za-z]{3} [0-9]{4} [0-9]{2}:[0-9]{2}:[0-9]{2} GMT""")
        private val CONTENT_RANGE = Regex("bytes[ \\t]+([0-9]+)-([0-9]+)/([0-9]+)", RegexOption.IGNORE_CASE)
    }
}
