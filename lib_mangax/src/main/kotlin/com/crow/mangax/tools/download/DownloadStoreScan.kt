package com.crow.mangax.tools.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal object DownloadStoreScan {
    fun canonicalOrNull(file: File): File? =
        try {
            file.canonicalFile
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    fun isSafeKey(raw: String): Boolean =
        raw.isNotBlank() && raw != "." && raw != ".." &&
            raw.none { it == '/' || it == '\\' || it == '\u0000' }

    fun verifiedChild(
        parent: File,
        raw: String,
        sanitise: (String) -> String,
    ): File? {
        if (!isSafeKey(raw)) return null
        val name = sanitise(raw).takeIf { it != "." && it != ".." } ?: return null
        val expected = parent.resolve(name)
        val actual = canonicalOrNull(expected) ?: return null
        // 规范路径必须仍指向父目录下的同名直接子项，拒绝链接与越界。
        return actual.takeIf { it == expected }
    }

    suspend fun downloadedBookKeys(
        candidates: Set<String>,
        resolveRoot: () -> File,
        isDownloaded: suspend (File, String) -> Boolean,
    ): Set<String> {
        if (candidates.isEmpty()) return emptySet()
        return withContext(Dispatchers.IO) {
            val canonicalRoot = canonicalOrNull(resolveRoot()) ?: return@withContext emptySet()
            val matched = HashSet<String>()
            for (raw in candidates) {
                currentCoroutineContext().ensureActive()
                val available =
                    try {
                        isDownloaded(canonicalRoot, raw)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 单个候选异常只跳过当前作品。
                        false
                    }
                if (available) matched.add(raw)
            }
            matched
        }
    }

    suspend fun anyDownloadedEntry(
        entries: Array<File>?,
        predicate: suspend (File) -> Boolean,
    ): Boolean {
        for (entry in entries.orEmpty()) {
            currentCoroutineContext().ensureActive()
            val matched =
                try {
                    predicate(entry)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 单个章节目录或损坏卷不影响同作品其它项。
                    false
                }
            if (matched) return true
        }
        return false
    }

    suspend fun allValidEntries(
        entries: Iterable<File>,
        predicate: (File) -> Boolean,
    ): Boolean {
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            if (!predicate(entry)) return false
        }
        return true
    }
}
