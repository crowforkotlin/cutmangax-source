package com.crow.mangax.tools.download

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** One chapter queued for download. */
data class ChapterDownloadTask(
    val mBookUuid: String,
    /** 详情页要用 pathword 定位作品；只存 bookUuid 打不开详情。 */
    val mPathWord: String,
    val mBookName: String,
    val mChapterUuid: String,
    val mChapterName: String,
    val mPageUrls: List<String>
)

/** Progress of a single chapter. */
data class ChapterDownloadState(
    val mChapterUuid: String,
    val mChapterName: String,
    val mSavedPages: Int,
    val mTotalPages: Int,
    val mFailure: String? = null
) {
    val isComplete: Boolean get() = mFailure == null && mTotalPages > 0 && mSavedPages == mTotalPages
}

/**
 * Saves a chapter's page images to [ComicDownloadStore] and writes the manifest.
 *
 * The page URLs come from `/api/v3/comic/{pathword}/chapter2download/{uuid}`
 * (verified separately); this class only fetches and stores them, so a failure
 * here cannot be confused with a failure to read the chapter.
 *
 * The client is separate from the API client on purpose: image hosts are CDN
 * domains and must not receive the API headers (the `platform`/`version` pair is
 * rejected by anything but the API host).
 */
class ComicDownloader(context: Context) {

    private val appContext = context.applicationContext

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Downloads [task] and reports progress through [onProgress].
     *
     * Re-running a task resumes: pages already on disk are counted and skipped, so
     * an interrupted chapter continues instead of starting over.
     */
    suspend fun download(
        task: ChapterDownloadTask,
        onProgress: (ChapterDownloadState) -> Unit = {}
    ): ChapterDownloadState = withContext(Dispatchers.IO) {
        val total = task.mPageUrls.size
        if (total == 0) {
            return@withContext ChapterDownloadState(
                task.mChapterUuid, task.mChapterName, 0, 0, "本章没有图片"
            )
        }

        val dir = ComicDownloadStore.chapterDir(appContext, task.mBookUuid, task.mChapterUuid)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext ChapterDownloadState(
                task.mChapterUuid, task.mChapterName, 0, total, "无法创建下载目录"
            )
        }

        var saved = 0
        for ((index, url) in task.mPageUrls.withIndex()) {
            val target = File(dir, pageFileName(index, url))
            if (target.isFile && target.length() > 0) {
                saved++
                onProgress(ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total))
                continue
            }
            val failure = fetch(url, target)
            if (failure != null) {
                val state = ChapterDownloadState(
                    task.mChapterUuid, task.mChapterName, saved, total, failure
                )
                onProgress(state)
                return@withContext state
            }
            saved++
            onProgress(ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total))
        }

        writeManifest(task, dir)
        ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total)
    }

    /** Returns null on success, or a short reason on failure. */
    private fun fetch(url: String, target: File): String? {
        val request = Request.Builder().url(url).get().build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return "HTTP ${response.code}"
                val body = response.body ?: return "响应为空"
                val temp = File(target.parentFile, "${target.name}.part")
                body.byteStream().use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                if (temp.length() == 0L) {
                    temp.delete()
                    return "图片为空"
                }
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return "写入失败"
                }
                null
            }
        } catch (failure: Exception) {
            target.delete()
            failure.javaClass.simpleName
        }
    }

    /**
     * Writes the page list next to the images.
     *
     * The service sometimes answers `contents` with a single URL for a whole page
     * strip and sometimes with several, and the count can differ between
     * `chapter2download` and `chapter`. Storing the page count with the URLs keeps
     * the offline reader on the same numbering the images were saved under.
     */
    private fun writeManifest(task: ChapterDownloadTask, dir: File) {
        val pages = task.mPageUrls.mapIndexed { index, url ->
            mapOf("index" to index, "url" to url, "file" to pageFileName(index, url))
        }
        val manifest = mapOf(
            "book_uuid" to task.mBookUuid,
            "path_word" to task.mPathWord,
            "book_name" to task.mBookName,
            "chapter_uuid" to task.mChapterUuid,
            "chapter_name" to task.mChapterName,
            "total" to task.mPageUrls.size,
            "pages" to pages
        )
        val text = buildString {
            append('{')
            append("\"book_uuid\":\"").append(escape(task.mBookUuid)).append("\",")
            append("\"book_name\":\"").append(escape(task.mBookName)).append("\",")
            append("\"chapter_uuid\":\"").append(escape(task.mChapterUuid)).append("\",")
            append("\"chapter_name\":\"").append(escape(task.mChapterName)).append("\",")
            append("\"path_word\":\"").append(escape(task.mPathWord)).append("\",")
            append("\"total\":").append(task.mPageUrls.size).append(',')
            append("\"pages\":[")
            append(pages.joinToString(",") { page ->
                "{\"index\":${page["index"]},\"url\":\"${escape(page["url"] as String)}\"," +
                    "\"file\":\"${escape(page["file"] as String)}\"}"
            })
            append("]}")
        }
        ComicDownloadStore.manifestFile(appContext, task.mBookUuid, task.mChapterUuid)
            .writeText(text, Charsets.UTF_8)
    }

    private fun pageFileName(index: Int, url: String): String {
        val extension = url.substringAfterLast('.', "jpg")
            .substringBefore('?')
            .takeIf { it.length in 1..5 } ?: "jpg"
        return "%04d.%s".format(index, extension)
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "")

    /**
     * Fetches a novel volume's text file and decodes it.
     *
     * The address is a CDN URL, not an API path: sending it through Retrofit's
     * `@Url` on the API client prefixes the host with a base URL and the request
     * ends up at `/book/...` on the API host instead of the CDN. This client also
     * must not carry the API headers, for the same reason the image downloads do not.
     *
     * Volumes declare their encoding in `txt_encoding` (GBK for most); decoding is
     * attempted for the known set and the first result without replacement characters
     * wins.
     */
    suspend fun fetchText(address: String): String? = fetchTextResult(address).first

    /**
     * Same as [fetchText] but keeps the reason, which the caller logs.
     *
     * Suspends instead of blocking: OkHttp's `execute()` throws
     * `NetworkOnMainThreadException` when the caller is a UI coroutine, which is
     * exactly where a reader loads its chapter. The call runs on the IO dispatcher.
     */
    suspend fun fetchTextResult(address: String): Pair<String?, String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(address).get().build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null to "HTTP ${response.code}"
                    val bytes = response.body?.bytes() ?: return@withContext null to "empty body"
                    if (bytes.isEmpty()) return@withContext null to "zero bytes"
                    val decoded = decode(bytes)
                    if (decoded == null) null to "decode failed (${bytes.size} bytes)"
                    else decoded to "ok ${bytes.size} bytes"
                }
            } catch (failure: Exception) {
                null to "${failure.javaClass.simpleName}: ${failure.message?.take(80)}"
            }
        }

    /**
     * Picks the encoding by evidence, not by order.
     *
     * `txt_encoding` says GBK for most volumes, but this one's file is UTF-8, and a
     * wrong-but-tolerant decode produces mojibake with very few replacement
     * characters (`绗竴鍗� chapter01`) — a length-ratio test therefore accepts it.
     * Counting replacement characters over all candidates and keeping the smallest
     * is what actually separates the two.
     */
    private fun decode(bytes: ByteArray): String? {
        var best: String? = null
        var bestBad = Int.MAX_VALUE
        for (charset in TEXT_CHARSETS) {
            val decoded = runCatching { String(bytes, charset) }.getOrNull() ?: continue
            if (decoded.isEmpty()) continue
            val bad = decoded.count { it == '\uFFFD' }
            if (bad < bestBad) {
                best = decoded
                bestBad = bad
                if (bad == 0) break
            }
        }
        return best
    }

    private companion object {
        val TEXT_CHARSETS = listOf(
            java.nio.charset.Charset.forName("UTF-8"),
            java.nio.charset.Charset.forName("GBK"),
            java.nio.charset.Charset.forName("GB18030"),
            java.nio.charset.Charset.forName("BIG5")
        )
    }
}
