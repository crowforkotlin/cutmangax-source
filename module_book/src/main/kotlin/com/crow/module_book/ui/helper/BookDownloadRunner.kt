package com.crow.module_book.ui.helper

import android.content.Context
import com.crow.base.application.AppMessage
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ChapterDownloadTask
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadExecutor
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadSpace
import com.crow.mangax.tools.download.NOVEL_STAGE_END
import com.crow.mangax.tools.download.NOVEL_STAGE_START
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.network.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.crow.mangax.R as mangaR

/**
 * 漫画与轻小说下载任务的统一执行器工厂。
 *
 * 将下载闭包收拢为可由 [DownloadQueueItem] 字段重建的无页面依赖执行器：
 * 选章页现场入列与进程重启后从 `download_queue.json` 恢复队列共用同一套实现。
 */
object BookDownloadRunner {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    @Volatile
    private var sharedDownloader: ComicDownloader? = null

    private fun downloader(appContext: Context): ComicDownloader {
        sharedDownloader?.let { return it }
        return synchronized(this) {
            sharedDownloader ?: ComicDownloader(appContext).also { sharedDownloader = it }
        }
    }

    /** 在应用启动且请求头补丁重放完成后挂载本地队列持久化并恢复未完成任务。 */
    fun install(
        context: Context,
        repository: BookRepository,
    ) {
        val appContext = context.applicationContext
        DownloadQueue.configure(
            context = appContext,
            isCompleteOnDisk = { item ->
                when (item.kind) {
                    DownloadKind.COMIC -> ComicDownloadStore.isDownloaded(appContext, item.bookKey, item.itemId)
                    DownloadKind.NOVEL -> NovelDownloadStore.isDownloaded(appContext, item.bookKey, item.itemId)
                }
            },
            executorFactory = { item -> createExecutor(appContext, repository, item) },
        )
    }

    fun ensureComicBookInfo(
        context: Context,
        repository: BookRepository,
        bookUuid: String,
        pathword: String,
    ) {
        if (bookUuid.isBlank() || pathword.isBlank()) return
        val appContext = context.applicationContext
        DownloadQueue.writeMetadata(DownloadKind.COMIC, bookUuid) {
            runCatching {
                val resp = repository.getComicInfo(pathword).toDataNullable() ?: return@runCatching
                if (resp.mCode != 200) return@runCatching
                ComicDownloadStore.writeInfo(
                    appContext,
                    bookUuid,
                    json.encodeToString(ComicInfoResp.serializer(), resp.mResults),
                )
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

    fun createExecutor(
        context: Context,
        repository: BookRepository,
        item: DownloadQueueItem,
    ): DownloadExecutor {
        val appContext = context.applicationContext
        val loadErrorText = appContext.getString(mangaR.string.mangax_loading_error)
        val client = downloader(appContext)
        return when (item.kind) {
            DownloadKind.COMIC -> comic@{ report ->
                val spaceError = withContext(Dispatchers.IO) { DownloadSpace.lowSpaceMessage(appContext) }
                if (spaceError != null) {
                    return@comic spaceError
                }
                val resolvedPathword =
                    item.pathword.ifBlank {
                        ComicDownloadStore.readPathWord(appContext, item.bookKey).orEmpty()
                    }
                if (resolvedPathword.isBlank()) {
                    loadErrorText
                } else {
                    if (ComicDownloadStore.readInfo(appContext, item.bookKey) == null) {
                        ensureComicBookInfo(appContext, repository, item.bookKey, resolvedPathword)
                    }
                    val resp =
                        runCatching {
                            repository.getBackgroundComicPage(resolvedPathword, item.itemId).toDataNullable()
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                    if (resp == null || resp.mCode != 200) {
                        resp?.mMessage?.takeIf { it.isNotBlank() }?.take(60) ?: loadErrorText
                    } else {
                        val tree = ModelTreeCoercer.complete(resp.mResults)
                        val page = toTypeEntity<ComicPageResp>(tree) ?: toTypeEntity<ComicPageResp>(resp.mResults)
                        if (page == null) {
                            AppMessage.PARSE()
                        } else {
                            val urls =
                                page.mChapter.mContents
                                    .map { it.mImageUrl }
                                    .filter { it.isNotBlank() }
                            val finalState =
                                client.download(
                                    ChapterDownloadTask(
                                        mBookUuid = item.bookKey,
                                        mPathWord = resolvedPathword,
                                        mBookName = item.bookName,
                                        mChapterUuid = item.itemId,
                                        mChapterName = item.itemName,
                                        mPageUrls = urls,
                                        group = item.group.ifBlank { "default" },
                                        chapterIndex = item.chapterIndex,
                                        chapterCount = page.mChapter.mCount,
                                        previous = item.previous.ifBlank { page.mChapter.mPrev },
                                        next = item.next.ifBlank { page.mChapter.mNext },
                                    ),
                                ) { state ->
                                    val fraction =
                                        if (state.mTotalPages > 0) {
                                            (state.mSavedPages.toFloat() / state.mTotalPages).coerceIn(0f, 1f)
                                        } else {
                                            null
                                        }
                                    report(state.mSavedPages, state.mTotalPages, fraction)
                                }
                            if (finalState.isComplete) null else finalState.mFailure ?: loadErrorText
                        }
                    }
                }
            }
            DownloadKind.NOVEL -> novel@{ report ->
                val spaceError = withContext(Dispatchers.IO) { DownloadSpace.lowSpaceMessage(appContext) }
                if (spaceError != null) {
                    return@novel spaceError
                }
                val pathword = item.pathword.ifBlank { item.bookKey }
                report(0, 100, 0f)
                val catalogue =
                    runCatching {
                        repository.getBackgroundNovelVolume(pathword, item.itemId).toDataNullable()
                    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                val catalogueVolume = catalogue?.mResults?.volume
                val address = catalogueVolume?.txtAddr.orEmpty()
                if (catalogueVolume == null || address.isBlank()) {
                    loadErrorText
                } else {
                    report(NOVEL_STAGE_START, 100, NOVEL_STAGE_START / 100f)
                    val (text, reason) = client.fetchTextResult(address)
                    if (text.isNullOrEmpty()) {
                        reason.ifBlank { loadErrorText }
                    } else {
                        val meta = json.encodeToString(Volume.serializer(), catalogueVolume)
                        val writeSpaceError =
                            withContext(Dispatchers.IO) {
                                DownloadSpace.lowSpaceMessage(
                                    appContext,
                                    DownloadSpace.novelRequiredBytes(text, meta),
                                )
                            }
                        if (writeSpaceError != null) {
                            return@novel writeSpaceError
                        }
                        report(NOVEL_STAGE_END, 100, NOVEL_STAGE_END / 100f)
                        NovelDownloadStore.writeBookInfo(appContext, pathword, item.bookName, null)
                        val ok =
                            NovelDownloadStore.save(
                                context = appContext,
                                pathword = pathword,
                                volumeId = item.itemId,
                                text = text,
                                meta = meta,
                                markDownloaded = true,
                            )
                        if (ok) {
                            report(100, 100, 1f)
                            null
                        } else {
                            loadErrorText
                        }
                    }
                }
            }
        }
    }
}
