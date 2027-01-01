package com.crow.module_book.ui.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.application.app
import com.crow.base.tools.coroutine.LatestRequest
import com.crow.base.tools.coroutine.baseCoroutineException
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.mangax.model.resp.isWorkGone
import com.crow.module_book.R
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.comic_browser.Browse
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResult
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.helper.ReadingSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import java.net.HttpURLConnection

class BookViewModel(
    val repository: BookRepository,
) : BaseMviViewModel<BookIntent>() {
    private val comicInfoRequest = LatestRequest<List<String>>(viewModelScope)
    private val comicChapterRequest = LatestRequest<List<String>>(viewModelScope)
    private val novelInfoRequest = LatestRequest<List<String>>(viewModelScope)
    private val novelChapterRequest = LatestRequest<List<String>>(viewModelScope)
    private var comicContext: List<String>? = null
    private var novelContext: List<String>? = null

    private fun selectNovel(path: String): List<String> {
        val context = readKey(path)
        if (novelContext == context) return context
        novelInfoRequest.cancel()
        novelChapterRequest.cancel()
        val contextChanged = novelContext != null
        novelContext = context
        if (mNovelInfoPage?.mNovel?.mPathWord != path || contextChanged) {
            mNovelInfoPage = null
            mUuid = null
        }
        mNovelChapterResp = null
        return context
    }

    private fun readKey(path: String) =
        listOf(
            path,
            MangaXPreferencesConfig.mCopyName,
            MangaXPreferencesConfig.mCopyToken.hashCode().toString(),
            MangaXStrings.URL.CopyManga,
            MangaXStrings.URL.CopyMangaDetail,
        )

    private fun selectComic(path: String): List<String> {
        val context = readKey(path)
        if (comicContext == context) return context
        comicInfoRequest.cancel()
        cancelChapterRequest()
        val contextChanged = comicContext != null
        comicContext = context
        if (mComicInfoPage?.mComic?.mPathWord != path || contextChanged) {
            mComicInfoPage = null
            mUuid = null
        }
        mChapterCache.clear()
        return context
    }

    private var chapterTarget: Triple<String, String, Int>? = null
    private var activeChapterPage: ComicChapterResp? = null

    fun cachedChapter(
        path: String,
        group: String,
        index: Int,
    ): ComicChapterResp? {
        selectComic(path)
        val cached = mChapterCache[chapterCacheKey(resolveChapterGroup(group), index * 100)] ?: return null
        comicChapterRequest.cancel()
        chapterTarget = Triple(path, group, index)
        activeChapterPage = null
        return cached
    }

    fun cachedNovelInfo(path: String): NovelInfoResp? {
        selectNovel(path)
        return mNovelInfoPage
    }

    fun cachedComicInfo(path: String): ComicInfoResp? {
        selectComic(path)
        return mComicInfoPage
    }

    fun isCurrentChapter(intent: BookIntent.GetComicChapter): Boolean =
        chapterTarget == Triple(intent.pathword, intent.mGroupPathword, intent.pos.coerceAtLeast(0)) &&
            (intent.comicChapter == null || intent.comicChapter === activeChapterPage)

    fun cancelChapterRequest() {
        chapterTarget = null
        activeChapterPage = null
        comicChapterRequest.cancel()
    }

    fun commitChapterRefresh(intent: BookIntent.GetComicChapter) {
        val page = intent.comicChapter ?: return
        mChapterCache.entries.removeAll { it.value !== page }
    }

    /**
     * 页面UUID (Comic,  Novel)
     *
     * 2023-06-28 22:05:47 周三 下午
     */
    var mUuid: String? = null
        private set

    /** 漫画信息页 */
    var mComicInfoPage: ComicInfoResp? = null

    /**
     * 已取回的章节回包缓存，key = 分组 pathword + 起始位置。
     *
     * 详情页的两个标签栏（分组、分段）本质是同一份章节列表的不同切片，
     * 命中缓存就不再请求，切回来时也不会重新加载。
     */
    private val mChapterCache = mutableMapOf<String, ComicChapterResp>()

    private fun chapterCacheKey(
        group: String,
        startPos: Int,
    ) = "$group#$startPos"

    /** 轻小说信息页 */
    var mNovelInfoPage: NovelInfoResp? = null

    /** 从本地磁盘恢复离线详情时同步给 ViewModel，避免 `mUuid` 为空导致后续查询失效 */
    fun applyCachedNovelInfo(info: NovelInfoResp) {
        mNovelInfoPage = info
        mUuid = info.mNovel?.mUuid
    }

    /** 卷列表回包缓存：从下载页返回时直接用它重绘，不再请求 */
    var mNovelChapterResp: NovelChapterResp? = null
        private set

    private var commentJob: kotlinx.coroutines.Job? = null
    var mComicCommentFlowPage: Flow<PagingData<ComicTotalCommentResult>>? = null

    /**
     * 书页章节实体数据
     *
     * 2023-06-28 22:23:46 周三 下午
     */
    private var _mChapterEntity = MutableStateFlow<MangaXChapterEntity?>(null)
    val mChapterEntity: StateFlow<MangaXChapterEntity?> get() = _mChapterEntity

    /**
     * 漫画历史记录
     *
     * 2024-03-13 21:16:41 周三 下午
     * @author crowforkotlin
     */
    var mComicBrowser: Browse? = null
        private set

    /**
     * 通过检查意图的类型并执行相应的代码来处理意图
     *
     * 2023-06-28 22:08:41 周三 下午
     */
    override fun dispatcher(intent: BookIntent) {
        when (intent) {
            is BookIntent.GetComicInfoPage -> {
                val context = selectComic(intent.pathword)
                comicInfoRequest.launch(context) { getComicInfoPage(intent) }
            }
            is BookIntent.GetComicChapter -> {
                val context = selectComic(intent.pathword)
                chapterTarget = Triple(intent.pathword, intent.mGroupPathword, intent.pos.coerceAtLeast(0))
                val start = intent.pos.coerceAtLeast(0) * 100
                val group = resolveChapterGroup(intent.mGroupPathword)
                comicChapterRequest.launch(
                    context + listOf(intent.mGroupPathword, group, start.toString(), intent.isChangeGroup.toString()),
                ) {
                    activeChapterPage = null
                    getComicChapter(intent, group, start)
                }
            }
            is BookIntent.GetComicBrowserHistory -> getComicBrowserHistory(intent)
            is BookIntent.GetNovelInfoPage -> {
                val context = selectNovel(intent.pathword)
                novelInfoRequest.launch(context) { getNovelInfoPage(intent) }
            }
            is BookIntent.GetNovelChapter -> {
                val context = selectNovel(intent.pathword)
                novelChapterRequest.launch(context) { getNovelChapter(intent) }
            }
            is BookIntent.GetNovelPage -> getNovelPage(intent)
            is BookIntent.GetNovelBrowserHistory -> getNovelBrowserHistory(intent)
            is BookIntent.AddComicToBookshelf -> addComicToBookshelf(intent)
            is BookIntent.AddNovelToBookshelf -> addNovelToBookshelf(intent)
            is BookIntent.GetComicTotalComment -> getComicTotalComment(intent)
            is BookIntent.SubmitComicTotalComment -> submitComicTotalComment(intent)
        }
    }

    private fun submitComicTotalComment(intent: BookIntent.SubmitComicTotalComment) {
        flowResult(intent, repository.submitComicTotalComment(intent.comicId, intent.content)) { value -> intent.copy(resp = value) }
    }

    private fun getComicTotalComment(intent: BookIntent.GetComicTotalComment) {
        commentJob?.cancel()
        val context = viewModelScope.coroutineContext
        val job = kotlinx.coroutines.SupervisorJob(context[kotlinx.coroutines.Job])
        commentJob = job
        mComicCommentFlowPage =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 20,
                        initialLoadSize = 20,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<ComicTotalCommentResult>(AppMessage.BOOK_COMMENTS()) { position, pagesize ->
                        val result =
                            flowResult(
                                repository.getComicTotalComment(intent.comicId, position, pagesize),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.BOOK_COMMENTS())
                                intent.copy(resp = value.mResults)
                            }
                        val page = result.mResults
                        OffsetPage(items = page.mList.orEmpty(), total = page.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(kotlinx.coroutines.CoroutineScope(context + job))
    }

    private fun requireEnvelopeOk(
        value: MangaXResultResp<*>?,
        source: String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source))
        }
    }

    /**
     * 更新数据库中书页章节
     *
     * 2023-06-28 22:24:38 周三 下午

     * One-shot chapter read for screens outside the MVI graph (the download screen).
     *
     * Returns the raw envelope so the caller decides what a non-200 means; the
     * repository instance is already injected here, and opening a second DI path for
     * two calls would only add wiring.
     一次性取漫画详情；下载页用它把详情落盘，供离线进入详情页时展示。 */
    fun getComicInfoOnce(pathword: String): Flow<MangaXResultResp<ComicInfoResp>> = repository.getComicInfo(pathword)

    /**
     * 用本地缓存的详情填充状态，供离线进入详情页时渲染。
     *
     * 与 [getComicInfoOnce] 的区别：不发请求。调用方负责从磁盘读 JSON 并反序列化。
     */
    fun applyCachedComicInfo(info: ComicInfoResp) {
        info.mComic?.mPathWord?.let { selectComic(it) }
        mComicInfoPage = info
        mUuid = info.mComic?.mUuid
    }

    fun getChapterOnce(
        pathword: String,
        group: String,
        offset: Int,
        limit: Int,
    ): Flow<MangaXResultResp<JsonElement>> = repository.getComicChapter(pathword, group, offset, limit)

    /** One-shot page read, same contract as [getChapterOnce]. */
    fun getPageOnce(
        pathword: String,
        uuid: String,
    ): Flow<MangaXResultResp<JsonElement>> = repository.getComicPage(pathword, uuid)

    /** One-shot volume list of a novel (`/volumes`, metadata only). */
    fun getVolumesOnce(pathword: String): Flow<MangaXResultResp<JsonElement>> = repository.getNovelChapter(pathword)

    /** One-shot catalogue read for a specific volume (the novel reader). */
    fun getCatalogueOnce(
        pathword: String,
        volumeId: String,
    ): Flow<MangaXResultResp<NovelCatelogueResp>> = repository.getNovelCatelogueByVolume(pathword, volumeId)

    /** 小说下一卷后台预取入口：复用仓库匿名目录流，不经过阅读同步。 */
    fun getBackgroundNovelVolume(
        pathword: String,
        volumeId: String,
    ): Flow<MangaXResultResp<NovelCatelogueResp>> = repository.getBackgroundNovelVolume(pathword, volumeId)

    /** 离线/缓存阅读轻小说时补发一次卷接口以同步服务端阅读记录（失败静默忽略） */
    fun syncNovelReadProgress(
        pathword: String,
        volumeId: String,
    ) {
        ReadingSync.submit(repository, pathword, volumeId, novel = true)
    }

    /** Encodings the API is known to serve for novel text files. */
    private val legacyCharsets =
        listOf(
            charset("GBK"),
            charset("GB18030"),
            charset("UTF-8"),
            charset("BIG5"),
        )

    private var readingObserver: kotlinx.coroutines.Job? = null

    fun observeReadingChapter(
        bookUuid: String,
        bookType: Int,
    ) {
        readingObserver?.cancel()
        val account = MangaXPreferencesConfig.mCopyName
        readingObserver =
            viewModelScope.launch(baseCoroutineException) {
                appMangaXDatabase.mChapterDao.observeBook(account, bookUuid, bookType).collect { record ->
                    if (account == MangaXPreferencesConfig.mCopyName) _mChapterEntity.value = record
                }
            }
    }

    private fun addNovelToBookshelf(intent: BookIntent.AddNovelToBookshelf) {
        flowResult(
            intent,
            repository.addNovelToBookshelf(intent.novelId, intent.isCollect),
        ) { value -> intent.copy(baseResultResp = value) }
    }

    private fun addComicToBookshelf(intent: BookIntent.AddComicToBookshelf) {
        flowResult(
            intent,
            repository.addComicToBookshelf(intent.comicId, intent.isCollect),
        ) { value -> intent.copy(baseResultResp = value) }
    }

    private fun getComicBrowserHistory(intent: BookIntent.GetComicBrowserHistory) {
        flowResult(
            intent,
            repository.getComicBrowserHistory(intent.pathword),
        ) { value ->
            check(value.mCode == 200) { value.mMessage }
            mComicBrowser = value.mResults.mBrowse
            intent.copy(comicBrowser = value.mResults)
        }
    }

    private suspend fun getComicInfoPage(intent: BookIntent.GetComicInfoPage) {
        collectRequest(intent, { repository.getComicInfo(intent.pathword) }) { value ->
            // 在覆盖已有详情、写缓存或发起目录请求之前先校验业务结果。
            DetailFailure
                .fromResponse(value.mCode, value.mMessage, value.mResults.mComic?.mUuid)
                ?.let { throw IllegalStateException(it.hint) }
            mComicInfoPage = value.mResults
            mUuid = mComicInfoPage?.mComic?.mUuid
            intent.copy(comicInfo = value.mResults)
        }
    }

    private fun chapterFailure(value: MangaXResultResp<*>): String =
        if (value.isWorkGone()) {
            AppMessage.WORK_GONE()
        } else {
            DetailFailure.fromResponse(value.mCode, value.mMessage, null)?.hint ?: DetailFailure.UNAVAILABLE.hint
        }

    private suspend fun getComicChapter(
        intent: BookIntent.GetComicChapter,
        group: String,
        startPos: Int,
    ) {
        collectRequest(intent, { repository.getComicChapter(intent.pathword, group, startPos, 100) }) { value ->
            if (value.mCode == HttpURLConnection.HTTP_OK) {
                // The chapter response is the one the app used to drop on the floor: the
                // request answers 200 with a full body, the adapter stays empty, and the
                // detail page keeps its "refresh to retry" placeholder. The value inside
                // the envelope reaches this point either as a deserialised tree or as the
                // raw JSON string, depending on how the generic `results` field was
                // adapted, so both shapes are handled.
                val parsed = value.mResults.toComicChapterResp()
                trace(
                    "comicChapter code=${value.mCode} parsed=${parsed != null} " +
                        "items=${parsed?.mList?.size ?: -1} total=${parsed?.mTotal ?: -1} " +
                        "resultsClass=${value.mResults?.let { it::class.java.name }}",
                )
                parsed?.let { resp ->
                    activeChapterPage = resp
                    mChapterCache[chapterCacheKey(group, startPos)] = resp
                }
                intent.copy(comicChapter = parsed)
            } else {
                trace("comicChapter code=${value.mCode} message=${value.mMessage.take(60)}")
                intent.copy(invalidResp = chapterFailure(value))
            }
        }
    }

    private fun resolveChapterGroup(requested: String): String = resolveComicChapterGroup(mComicInfoPage?.mGroups.orEmpty(), requested)

    fun defaultChapterGroup(): String = resolveChapterGroup("default")

    private suspend fun getNovelInfoPage(intent: BookIntent.GetNovelInfoPage) {
        collectRequest(intent, { repository.getNovelInfo(intent.pathword) }) { value ->
            // 在覆盖已有详情、写缓存或发起目录请求之前先校验业务结果。
            DetailFailure
                .fromResponse(value.mCode, value.mMessage, value.mResults.mNovel?.mUuid)
                ?.let { throw IllegalStateException(it.hint) }
            mNovelInfoPage = value.mResults
            mUuid = mNovelInfoPage?.mNovel?.mUuid.orEmpty()
            intent.copy(novelInfo = value.mResults)
        }
    }

    private suspend fun getNovelChapter(intent: BookIntent.GetNovelChapter) {
        collectRequest(intent, { repository.getNovelChapter(intent.pathword) }) { value ->
            if (value.mCode == HttpURLConnection.HTTP_OK) {
                val novelChapterResp = toTypeEntity<NovelChapterResp>(value.mResults)
                mNovelChapterResp = novelChapterResp
                intent.copy(novelChapter = novelChapterResp)
            } else {
                intent.copy(invalidResp = chapterFailure(value))
            }
        }
    }

    private fun getNovelBrowserHistory(intent: BookIntent.GetNovelBrowserHistory) {
        flowResult(intent, repository.getNovelBrowserHistory(intent.pathword)) { value ->
            check(value.mCode == 200) { value.mMessage }
            intent.copy(novelBrowser = value.mResults)
        }
    }

    private fun getNovelPage(intent: BookIntent.GetNovelPage) {
        flowResult(intent, repository.getNovelPage(intent.pathword)) { value ->
            intent.copy(novelPage = value)
        }
    }
}

/** Debug-only trace; the tag is what the device harness filters on. */
private fun trace(message: String) {
    if (com.crow.mangax.BuildConfig.DEBUG) android.util.Log.d("CutmangaxChapter", message)
}

/**
 * Converts the envelope's `results` into [ComicChapterResp].
 *
 * The generic field arrives either as an already-parsed tree or, when the adapter
 * hands back the raw text, as a JSON string. Both are accepted, and a failure is
 * reported through the normal load-error path instead of leaving an empty list.
 */
private inline fun <reified T> Any?.toEntityOf(): T? =
    runCatching {
        when (this) {
            null -> null
            is String -> toTypeEntity<T>(this)
            else -> toTypeEntity<T>(this)
        }
    }.getOrNull()

private fun Any?.toComicChapterResp(): ComicChapterResp? = attemptChapterParse(this, "chapter")

private fun attemptChapterParse(
    source: Any?,
    label: String,
): ComicChapterResp? =
    try {
        // toTypeEntity drops explicit JSON nulls before decoding, so a null `prev` on
        // the first chapter falls back to the model default instead of failing.
        toTypeEntity<ComicChapterResp>(source)
    } catch (failure: Throwable) {
        trace("$label failed: ${failure.javaClass.simpleName}: ${failure.message?.take(220)}")
        null
    }

/** 无章节的分组无法提供目录，优先保留有效键以避免路径别名冲突。 */
internal fun resolveComicChapterGroup(
    groups: Map<String, Group>,
    requested: String,
): String {
    val hasRequest = requested.isNotBlank()
    var pathMatch: String? = null
    var best: String? = null
    var bestCount = 0
    for ((key, group) in groups) {
        val count = group.mCount
        if (count <= 0) continue
        // 与 UI 分组键保持一致：空白 map key 回退到路径，再回退到默认分组。
        val groupKey = key.ifBlank { group.mPathWord }.ifBlank { "default" }
        if (hasRequest && groupKey == requested) return requested
        if (hasRequest && key.isNotBlank() && group.mPathWord == requested && pathMatch == null) {
            pathMatch = key
        }
        if (count > bestCount) {
            best = groupKey
            bestCount = count
        }
    }
    return pathMatch ?: best ?: requested
}
