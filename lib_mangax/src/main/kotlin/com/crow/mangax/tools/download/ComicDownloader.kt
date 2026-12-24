package com.crow.mangax.tools.download

import android.content.Context
import com.crow.base.application.AppMessage
import com.crow.base.application.networkHint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One chapter queued for download. */
data class ChapterDownloadTask(
    val mBookUuid: String,
    /** 详情页要用 pathword 定位作品；只存 bookUuid 打不开详情。 */
    val mPathWord: String,
    val mBookName: String,
    val mChapterUuid: String,
    val mChapterName: String,
    val mPageUrls: List<String>,
    val group: String,
    val chapterIndex: Int,
    val previous: String,
    val next: String,
)

/** Progress of a single chapter. */
data class ChapterDownloadState(
    val mChapterUuid: String,
    val mChapterName: String,
    val mSavedPages: Int,
    val mTotalPages: Int,
    val mFailure: String? = null,
) {
    val isComplete: Boolean get() = mFailure == null && mTotalPages > 0 && mSavedPages == mTotalPages
}

/**
 * Saves a chapter's page images to [ComicDownloadStore] and writes the manifest.
 *
 * The page URLs come from `/api/v3/comic/{pathword}/chapter/{uuid}`
 * (verified separately); this class only fetches and stores them, so a failure
 * here cannot be confused with a failure to read the chapter.
 *
 * The client is separate from the API client on purpose: image hosts are CDN
 * domains and must not receive the API headers (the `platform`/`version` pair is
 * rejected by anything but the API host).
 */
class ComicDownloader(
    context: Context,
) {
    private val appContext = context.applicationContext

    private val client =
        OkHttpClient
            .Builder()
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
        onProgress: (ChapterDownloadState) -> Unit = {},
    ): ChapterDownloadState =
        withContext(Dispatchers.IO) {
            val total = task.mPageUrls.size
            if (total == 0) {
                return@withContext ChapterDownloadState(
                    task.mChapterUuid,
                    task.mChapterName,
                    0,
                    0,
                    AppMessage.NO_IMAGES(),
                )
            }

            val dir = ComicDownloadStore.chapterDir(appContext, task.mBookUuid, task.mChapterUuid).canonicalFile
            withChapterLock(dir.path) { downloadChapter(task, dir, onProgress) }
        }

    private suspend fun downloadChapter(
        task: ChapterDownloadTask,
        dir: File,
        onProgress: (ChapterDownloadState) -> Unit,
    ): ChapterDownloadState {
        currentCoroutineContext().ensureActive()
        val total = task.mPageUrls.size
        // 在取得锁后重新读取磁盘：另一实例可能已经下载完成，且 CDN URL 后缀可能变化。
        val existingPages = ComicDownloadStore.localPagePaths(appContext, task.mBookUuid, task.mChapterUuid)
        if (existingPages.size == total) {
            return ChapterDownloadState(task.mChapterUuid, task.mChapterName, total, total).also(onProgress)
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return ChapterDownloadState(
                task.mChapterUuid,
                task.mChapterName,
                0,
                total,
                AppMessage.DOWNLOAD_DIR(),
            )
        }

        var saved = 0
        for ((index, url) in task.mPageUrls.withIndex()) {
            currentCoroutineContext().ensureActive()
            val target = File(dir, pageFileName(index, url))
            if (target.isFile && target.length() > 0) {
                saved++
                if (saved < total) onProgress(ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total))
                continue
            }
            val failure = fetch(url, target)
            if (failure != null) {
                val state =
                    ChapterDownloadState(
                        task.mChapterUuid,
                        task.mChapterName,
                        saved,
                        total,
                        failure,
                    )
                onProgress(state)
                return state
            }
            saved++
            if (saved < total) onProgress(ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total))
        }

        currentCoroutineContext().ensureActive()
        try {
            writeManifest(task, dir)
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            val state =
                ChapterDownloadState(
                    task.mChapterUuid,
                    task.mChapterName,
                    saved,
                    total,
                    AppMessage.MANIFEST(),
                )
            onProgress(state)
            return state
        }
        return ChapterDownloadState(task.mChapterUuid, task.mChapterName, saved, total).also(onProgress)
    }

    /** Returns null on success, or a short reason on failure. */
    private suspend fun fetch(
        url: String,
        target: File,
    ): String? {
        val temp = File(target.parentFile, "${target.name}.part")
        val context = currentCoroutineContext()
        return try {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .get()
                    .build()
            requestResult(request) { response ->
                try {
                    if (!response.isSuccessful) return@requestResult "HTTP ${response.code}"
                    val body = response.body ?: return@requestResult AppMessage.EMPTY_RESPONSE()
                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                context.ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    context.ensureActive()
                    if (temp.length() == 0L) return@requestResult AppMessage.EMPTY_IMAGE()
                    if (!temp.renameTo(target)) return@requestResult AppMessage.WRITE()
                    null
                } finally {
                    temp.delete()
                }
            }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            context.ensureActive()
            failure.networkHint() ?: AppMessage.DOWNLOAD_FAILED()
        }
    }

    /** Keep cancellation attached until the response body has been consumed and closed. */
    private suspend fun <T> requestResult(
        request: Request,
        read: (Response) -> T,
    ): T {
        val finished = CompletableDeferred<Unit>()
        try {
            return suspendCancellableCoroutine { continuation ->
                try {
                    val call = client.newCall(request)
                    continuation.invokeOnCancellation { call.cancel() }
                    call.enqueue(
                        object : Callback {
                            override fun onFailure(
                                call: Call,
                                e: IOException,
                            ) {
                                try {
                                    continuation.resumeWith(Result.failure(e))
                                } finally {
                                    finished.complete(Unit)
                                }
                            }

                            override fun onResponse(
                                call: Call,
                                response: Response,
                            ) {
                                try {
                                    val result =
                                        runCatching {
                                            response.use {
                                                continuation.context.ensureActive()
                                                read(it)
                                            }
                                        }
                                    continuation.resumeWith(result)
                                } finally {
                                    finished.complete(Unit)
                                }
                            }
                        },
                    )
                } catch (failure: Exception) {
                    finished.complete(Unit)
                    continuation.resumeWith(Result.failure(failure))
                }
            }
        } finally {
            // 取消只停止等待会让回调仍在写/删除 .part；等回调关闭响应并完成清理后才释放章节锁。
            withContext(NonCancellable) { finished.await() }
        }
    }

    /**
     * Writes the page list next to the images.
     *
     * The service sometimes answers `contents` with a single URL for a whole page
     * strip and sometimes with several, and the count can differ between a
     * guest read and a logged-in read. Storing the page count with the URLs keeps
     * the offline reader on the same numbering the images were saved under.
     */
    private fun writeManifest(
        task: ChapterDownloadTask,
        dir: File,
    ) {
        val manifest =
            buildJsonObject {
                put("book_uuid", task.mBookUuid)
                put("book_name", task.mBookName)
                put("chapter_uuid", task.mChapterUuid)
                put("chapter_name", task.mChapterName)
                put("group", task.group)
                put("chapter_index", task.chapterIndex)
                put("previous", task.previous)
                put("next", task.next)
                put("path_word", task.mPathWord)
                put("total", task.mPageUrls.size)
                put(
                    "pages",
                    buildJsonArray {
                        task.mPageUrls.forEachIndexed { index, url ->
                            add(
                                buildJsonObject {
                                    put("index", index)
                                    put("url", url)
                                    put("file", pageFileName(index, url))
                                },
                            )
                        }
                    },
                )
            }
        val temp = File(dir, "pages.json.part")
        try {
            temp.writeText(manifest.toString(), Charsets.UTF_8)
            val target = ComicDownloadStore.manifestFile(appContext, task.mBookUuid, task.mChapterUuid)
            if (!temp.renameTo(target)) throw IOException("Manifest rename failed")
        } finally {
            temp.delete()
        }
    }

    private fun pageFileName(
        index: Int,
        url: String,
    ): String {
        val extension =
            url
                .substringAfterLast('.', "jpg")
                .substringBefore('?')
                .takeIf { it.length in 1..5 } ?: "jpg"
        return "%04d.%s".format(index, extension)
    }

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
     * OkHttp consumes the response on its callback thread. Cancelling the calling
     * coroutine cancels the call, including an in-progress response body read.
     */
    suspend fun fetchTextResult(address: String): Pair<String?, String> =
        withContext(Dispatchers.IO) {
            try {
                val request =
                    Request
                        .Builder()
                        .url(address)
                        .get()
                        .build()
                val context = currentCoroutineContext()
                requestResult(request) { response ->
                    if (!response.isSuccessful) return@requestResult null to "HTTP ${response.code}"
                    val bytes = response.body?.bytes() ?: return@requestResult null to AppMessage.EMPTY_RESPONSE()
                    context.ensureActive()
                    if (bytes.isEmpty()) return@requestResult null to AppMessage.EMPTY_RESPONSE()
                    val decoded = decode(bytes)
                    if (decoded == null) {
                        null to AppMessage.DECODE()
                    } else {
                        decoded to "ok ${bytes.size} bytes"
                    }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                currentCoroutineContext().ensureActive()
                null to (failure.networkHint() ?: AppMessage.DOWNLOAD_FAILED())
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
        private class ChapterLock {
            val mutex = Mutex()
            var users = 0
        }

        private val chapterLocks = mutableMapOf<String, ChapterLock>()

        /** 持有者和等待者都计数；最后一个调用退出时移除，避免章节数持续增加缓存。 */
        private suspend fun <T> withChapterLock(
            path: String,
            action: suspend () -> T,
        ): T {
            val entry =
                synchronized(chapterLocks) {
                    chapterLocks.getOrPut(path) { ChapterLock() }.also { it.users++ }
                }
            try {
                return entry.mutex.withLock { action() }
            } finally {
                synchronized(chapterLocks) {
                    entry.users--
                    if (entry.users == 0) chapterLocks.remove(path)
                }
            }
        }

        val TEXT_CHARSETS =
            listOf(
                java.nio.charset.Charset
                    .forName("UTF-8"),
                java.nio.charset.Charset
                    .forName("GBK"),
                java.nio.charset.Charset
                    .forName("GB18030"),
                java.nio.charset.Charset
                    .forName("BIG5"),
            )
    }
}
