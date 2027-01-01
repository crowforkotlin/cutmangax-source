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

    /**
     * 汇总下载根目录下的作品摘要。
     *
     * 严格模式直接上抛目录读取失败；默认模式供备份导出使用，跳过单个读取失败的作品。
     * [sortByName] 为 true 时按目录名排序，否则保持目录枚举顺序。
     */
    fun <T> listBookSummaries(
        root: File,
        strictSummary: Boolean,
        sortByName: Boolean,
        readSummary: (File, Boolean) -> T?,
    ): List<T> {
        val entries =
            root.listFiles() ?: if (strictSummary) {
                throw IOException("无法读取下载目录")
            } else {
                return emptyList()
            }
        // 一次筛选收集作品目录，排序与结果汇总复用同一列表，减少中间列表创建。
        val books = ArrayList<File>(entries.size)
        for (entry in entries) {
            if (entry.isDirectory) books.add(entry)
        }
        if (sortByName) books.sortBy { it.name }
        val summaries = ArrayList<T>(books.size)
        for (book in books) {
            val summary =
                if (strictSummary) {
                    readSummary(book, true)
                } else {
                    try {
                        readSummary(book, false)
                    } catch (_: IOException) {
                        // 备份导出跳过读取失败的作品，继续输出其余可用内容。
                        null
                    }
                }
            if (summary != null) summaries.add(summary)
        }
        return summaries
    }
}
