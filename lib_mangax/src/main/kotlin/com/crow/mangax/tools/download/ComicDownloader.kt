package com.crow.mangax.tools.download

import android.content.Context
import android.graphics.BitmapFactory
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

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
    val chapterCount: Int,
    val previous: String,
    val next: String,
)

data class ChapterDownloadState(
    val mChapterUuid: String,
    val mChapterName: String,
    val mSavedPages: Int,
    val mTotalPages: Int,
    val mFailure: String? = null,
) {
    val isComplete: Boolean get() = mFailure == null && mTotalPages > 0 && mSavedPages == mTotalPages
}

/** 图片和卷正文来自 CDN，使用独立客户端以免携带站点鉴权头。 */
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

    /** 已完成的页可以复用，断点续传只拉取未落盘的页。 */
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
        val context = currentCoroutineContext()
        context.ensureActive()
        val meter = context[ComicDownloadMeter]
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
            val startedAt = System.nanoTime()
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
            // 仅真正下载并落盘的新页进入样本；缓存页已跳过，失败页已提前返回，修复不走本方法。
            meter?.recordPage(System.nanoTime() - startedAt, target.length())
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

    /** 仅在读者主动重试坏页时发起请求。写入前复核清单，避免覆盖另一份下载。 */
    suspend fun repairPage(page: File): Boolean =
        withContext(Dispatchers.IO) {
            val parent = page.canonicalFile.parentFile ?: return@withContext false
            withChapterLock(parent.path) {
                val source = ComicDownloadStore.repairSource(appContext, page) ?: return@withChapterLock false
                fetch(source, page, repair = true) == null
            }
        }

    private fun canDecode(file: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val dimension = maxOf(options.outWidth, options.outHeight)
        if (options.outWidth <= 0 || options.outHeight <= 0) return false
        options.inJustDecodeBounds = false
        while (dimension / options.inSampleSize.coerceAtLeast(1) > 512) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val sample = BitmapFactory.decodeFile(file.path, options) ?: return false
        sample.recycle()
        return true
    }

    private suspend fun fetch(
        url: String,
        target: File,
        repair: Boolean = false,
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
                    val body = response.body
                    val contentLength = body.contentLength()
                    val requiredBytes = if (contentLength >= 0L) contentLength else 0L
                    // 已知 Content-Length 在打开临时文件前检查；未知大小保留 32MiB 余量，探测失败则降级放行。
                    val spaceError = DownloadSpace.lowSpaceMessage(appContext, requiredBytes)
                    if (spaceError != null) return@requestResult spaceError
                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var bytesSinceCheck = 0L
                            while (true) {
                                context.ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                if (contentLength < 0L &&
                                    DownloadSpace.shouldCheckStreamSpace(bytesSinceCheck)
                                ) {
                                    // 未知长度长响应按 MiB 分段复核，避免每个 buffer 都探测分区。
                                    val streamSpaceError =
                                        DownloadSpace.lowSpaceMessage(
                                            appContext,
                                            DownloadSpace.STREAM_CHECK_STEP_BYTES,
                                        )
                                    if (streamSpaceError != null) return@requestResult streamSpaceError
                                    bytesSinceCheck = 0L
                                }
                                output.write(buffer, 0, count)
                                bytesSinceCheck += count
                            }
                        }
                    }
                    context.ensureActive()
                    if (temp.length() == 0L) return@requestResult AppMessage.EMPTY_IMAGE()
                    if (repair &&
                        (!response.request.url.isHttps || !canDecode(temp) || ComicDownloadStore.repairSource(appContext, target) != url)
                    ) {
                        return@requestResult AppMessage.DOWNLOAD_FAILED()
                    }
                    context.ensureActive()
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

    /** 读取响应体期间仍可取消，避免暂停下载后继续消耗流量。 */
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

    /** 清单和图片使用同一份顺序，离线时不依赖在线目录的页数。 */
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
                if (task.chapterCount > 0) put("chapter_count", task.chapterCount)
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

    /** 正文使用目录下发的 CDN 地址。 */
    suspend fun fetchText(address: String): String? = fetchTextResult(address).first

    /** 保留失败原因，供下载任务显示。 */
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
                    val bytes = context[NovelDownloadMeter]?.readBytes(response.body, context) ?: response.body.bytes()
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

    /** 后台预取正文：不落盘，复用现有取消与解码，仅限制实际读入量后返回文本。 */
    suspend fun fetchTextBounded(
        address: String,
        maxBytes: Int = NOVEL_PREFETCH_TEXT_MAX_BYTES,
    ): String? =
        withContext(Dispatchers.IO) {
            if (maxBytes <= 0) return@withContext null
            try {
                val request =
                    Request
                        .Builder()
                        .url(address)
                        .get()
                        .build()
                val context = currentCoroutineContext()
                requestResult(request) { response ->
                    if (!response.isSuccessful) return@requestResult null
                    val body = response.body
                    if (!canAcceptNovelPrefetchContentLength(body.contentLength(), maxBytes)) {
                        return@requestResult null
                    }
                    val output = ByteArrayOutputStream()
                    body.byteStream().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            context.ensureActive()
                            val toRead = nextNovelPrefetchReadSize(total, buffer.size, maxBytes)
                            if (toRead <= 0) return@requestResult null
                            val count = input.read(buffer, 0, toRead)
                            if (count == -1) break
                            if (count == 0) return@requestResult null
                            total += count
                            if (exceedsNovelPrefetchLimit(total, maxBytes)) return@requestResult null
                            output.write(buffer, 0, count)
                        }
                    }
                    context.ensureActive()
                    val bytes = output.toByteArray()
                    if (bytes.isEmpty()) return@requestResult null
                    decode(bytes)
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                currentCoroutineContext().ensureActive()
                null
            }
        }

    /** 选择替换字符最少的编码，避免把能容错解码的乱码当成正文。 */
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
