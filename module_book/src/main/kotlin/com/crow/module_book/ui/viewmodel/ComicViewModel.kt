package com.crow.module_book.ui.viewmodel

import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.crow.module_book.ui.helper.ReadingSync
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.app
import com.crow.base.kotlin.BaseNotNullVar
import com.crow.base.tools.extensions.baseMMKV
import com.crow.base.tools.extensions.toTypeEntity
import kotlinx.coroutines.flow.flowOf
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.base.tools.extensions.toJsonElement
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.R
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.entity.comic.reader.ReaderInfo
import com.crow.module_book.model.entity.comic.reader.ReaderUiState
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.comic_page.Content
import com.crow.module_book.model.resp.comic_page.Chapter
import com.crow.module_book.model.resp.comic_page.Comic
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.module_book.model.resp.comic_comment.ComicCommentListResult
import com.crow.module_book.model.source.ComicCommentDataSource
import com.crow.module_book.network.BookRepository
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories
import com.crow.module_book.ui.viewmodel.comic.ComicChapterLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Date
import kotlin.coroutines.resume

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_book.ui.viewmodel
 * @Time: 2023/6/28 22:06
 * @Author: CrowForKotlin
 * @Description: ComicViewModel
 * @formatter:on
 **************************/
class ComicViewModel(val repository: BookRepository) : BaseMviViewModel<BookIntent>() {

    companion object {
        const val CHAPTER_PRELOADED_INDEX = 3

        // 单个 IO 执行队列按提交顺序写入。退出阅读器时最后一笔不随 ViewModel 取消。
        private val progressIO = Dispatchers.IO.limitedParallelism(1)
        private val progressScope = CoroutineScope(SupervisorJob() + progressIO)

        /** Marker message for the locally-served page envelope. */
        const val LOCAL_SOURCE = "local"
    }

    /**
     * 漫画信息
     *
     * 2024-01-28 00:25:53 周日 上午
     * @author crowforkotlin
     */
    var mComicInfo: ComicActivityInfo by BaseNotNullVar(false)
    val mPathword: String get() = mComicInfo.mPathword
    val mComicUuid: String get() = mComicInfo.mComicUuid
    val mCurrentChapterUuid: String get() = mComicInfo.mChapterCurrentUuid
    var mChapterPrevUuid: String? = null
    var mChapterNextUuid: String? = null
    var mLoadingJob: Job? = null


    private var mIsNext: Boolean = false

    private val mChapterLoader = ComicChapterLoader()
    @Volatile private var cachedCatalog: Map<String, ComicDownloadStore.LocalChapter>? = null

    /**
     * UI State For InfoBar
     *
     * 2023-09-02 22:03:53 周六 下午
     */
    private val _uiState = MutableStateFlow<ReaderUiState?>(null)
    val uiState : StateFlow<ReaderUiState?> get() = _uiState

    /**
     * 当接收到Comic时 UnitPage粘性状态回馈给视图，用于更新页面
     *
     * 2024-02-14 20:33:09 周三 下午
     * @author crowforkotlin
     */
    data class AdjacentChapterError(
        val isNext: Boolean,
        val uuid: String,
        val seq: Long = System.nanoTime(),
    )

    private val _mUnitPages = MutableStateFlow<Int?>(null)
    val mUnitPages: StateFlow<Int?> get() = _mUnitPages
    private val _mChapterPages = MutableStateFlow<List<Pair<Int, ReaderContent>>>(emptyList())
    val mChapterPages: StateFlow<List<Pair<Int, ReaderContent>>> get() = _mChapterPages
    private val _mAdjacentError = MutableStateFlow<AdjacentChapterError?>(null)
    val mAdjacentError: StateFlow<AdjacentChapterError?> get() = _mAdjacentError
    private val _mInitialLoadError = MutableStateFlow(false)
    val mInitialLoadError: StateFlow<Boolean> get() = _mInitialLoadError
    val mChapterPageList: List<Pair<Int, ReaderContent>> get() = mChapterLoader._mChapterPageList
    val mChapterPageMapper: Map<Int, ReaderContent> get() = mChapterLoader._mChapterPageMapper
    var mCurrentChapterPageKey: Int = 0
    val readerAccount = MangaXPreferencesConfig.mCopyName


    var mReaderComic: MangaXMineReaderComicEntity? = null
        private set

    var mComicCommentFlowPage : Flow<PagingData<ComicCommentListResult>>? = null

    /**
     * 通过检查意图的类型并执行相应的代码来处理意图
     *
     * 2023-06-28 22:08:41 周三 下午
     */
    override fun dispatcher(intent: BookIntent) {
        when(intent) {
            is BookIntent.GetComicPage -> { viewModelScope.launch { getComicPage(intent, intent.isNext.takeIf { intent.isReloadEnable }) } }
            is BookIntent.GetComicComment -> getComment(intent)
            is BookIntent.SubmitComment -> submitComment(intent)
        }
    }

    private fun submitComment(intent: BookIntent.SubmitComment) {
        flowResult(intent, repository.submitComment(mCurrentChapterUuid, intent.content)) { value -> intent.copy(resp = value) }
    }

    private fun getComment(intent: BookIntent.GetComicComment) {
        mComicCommentFlowPage = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                ComicCommentDataSource { position, pagesize ->
                    flowResult(repository.getComicComment(mCurrentChapterUuid, position, pagesize), intent) { value -> intent.copy(commentResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    /**
     * 获取漫画页
     *
     * 2023-06-28 22:17:41 周三 下午
     */
    private suspend fun getComicPage(intent: BookIntent.GetComicPage, isNext: Boolean? = null) {
        // A downloaded chapter is read from disk: the pages are already there, and a
        // downloaded chapter is exactly the case where the network may be gone.
        //
        // The local payload is re-encoded as the same envelope the API returns and fed
        // through the identical success path below, rather than emitting the intent a
        // second time: `input()` would re-enter this function and loop.
        val offline = withContext(Dispatchers.IO) { buildOfflineComicPage(intent) }
        if (offline == null && mComicInfo.offlineOnly) {
            if (isNext == null) _mInitialLoadError.value = true
            else _mAdjacentError.value = AdjacentChapterError(isNext, intent.uuid)
            return
        }
        val source = if (offline != null) {
            val tree = offline.toJsonElement()
            flowOf(MangaXResultResp(mCode = 200, mMessage = LOCAL_SOURCE, mResults = tree))
        } else {
            repository.getComicPage(intent.pathword, intent.uuid)
        }

        return suspendCancellableCoroutine { continuation ->
            viewModelScope.launch {
                runCatching {
                    flowResult(source, intent) { value ->
                        if (value.mCode == 210 && value.mMessage != LOCAL_SOURCE) {
                            toast("\\d+".toRegex().find(value.mMessage)?.value?.let { app.getString(com.crow.module_book.R.string.book_request_time_limit, it) } ?: value.mMessage)
                            if (isNext != null) {
                                _mAdjacentError.value = AdjacentChapterError(isNext = isNext, uuid = intent.uuid)
                            } else if (_mChapterPages.value.isEmpty()) {
                                _mInitialLoadError.value = true
                            }
                            intent.copy(comicpage = null)
                        } else {
                            intent.copy(comicpage = (toTypeEntity<ComicPageResp>(value.mResults) ?: error(app.getString(R.string.mangax_loading_error))).apply {
                                val reader = mChapterLoader.obtainReaderContent(isNext, this)
                                if (isNext == null && value.mCode == 200) syncReadProgressToServer(intent.pathword, intent.uuid)
                                mChapterPrevUuid = mChapterLoader.mLoadPrevUuid
                                mChapterNextUuid = mChapterLoader.mLoadNextUuid
                                _mChapterPages.value = mChapterLoader._mChapterPageList.toList()
                                if (isNext == null) {
                                    _mInitialLoadError.value = false
                                } else if (_mAdjacentError.value?.isNext == isNext) {
                                    _mAdjacentError.value = null
                                }
                                val firstChapterId = reader.mPages.first().mChapterID
                                if (intent.isReloadEnable) {
                                    mCurrentChapterPageKey = firstChapterId
                                    _mUnitPages.value = firstChapterId
                                } else {
                                    if (mCurrentChapterPageKey == 0 && _mChapterPages.value.size == 1) {
                                        mCurrentChapterPageKey = firstChapterId
                                    }
                                    _mUnitPages.value = null
                                }
                                return@apply
                            })
                        }
                    }
                }
                    .onFailure {
                        if (isNext != null) {
                            _mAdjacentError.value = AdjacentChapterError(isNext = isNext, uuid = intent.uuid)
                        } else if (_mChapterPages.value.isEmpty()) {
                            _mInitialLoadError.value = true
                        }
                        continuation.resume(Unit)
                    }
                    .onSuccess { continuation.resume(Unit) }
            }
        }
    }


    /**
     * Builds the reader payload for a chapter that is already on disk.
     *
     * The download screen stores every page as `file://`-able path plus a manifest
     * that records the order, so this only rebuilds the same [ComicPageResp] shape
     * the API returns: chapter identity from the manifest and one [Content] per page.
     * Returns null when the chapter is not fully downloaded.
     */
    private fun buildOfflineComicPage(intent: BookIntent.GetComicPage): ComicPageResp? {
        val context = app
        val bookUuid = mComicInfo.mComicUuid.ifBlank { intent.pathword }

        val paths = ComicDownloadStore.localPagePaths(context, bookUuid, intent.uuid)
        if (paths.isEmpty()) return null

        val catalog = cachedCatalog ?: ComicDownloadStore.localCatalog(context, bookUuid, mComicInfo.offlineOnly)
            .associateBy { it.id }.also { cachedCatalog = it }
        val local = catalog[intent.uuid] ?: return null
        val chapterName = local.name
        val contents = paths.map { Content(mImageUrl = it) }.toMutableList()
        val chapter = Chapter(
            mUuid = intent.uuid,
            mName = chapterName,
            mComicPathWord = intent.pathword,
            mCount = contents.size,
            mContents = contents,
            mWords = MutableList(contents.size) { it },
            mIndex = local.index ?: 0,
            mPrev = local.previous.ifBlank {
                if (!mComicInfo.offlineOnly && intent.uuid == mCurrentChapterUuid) mComicInfo.mChapterPrevUuid else ""
            },
            mNext = local.next.ifBlank {
                if (!mComicInfo.offlineOnly && intent.uuid == mCurrentChapterUuid) mComicInfo.mChapterNextUuid else ""
            }
        )
        return ComicPageResp(
            mChapter = chapter,
            mComic = Comic(
                mUuid = bookUuid,
                mName = mComicInfo.mTitle,
                mPathWord = intent.pathword
            )
        )
    }

    /**
     * 计算章节、页数累计和 的 百分比
     *
     * 2023-09-02 21:49:09 周六 下午
     */
    fun computePercent(pageIndex: Int, totalPage: Int, info: ReaderInfo): Float {
        val ppc = 1f / info.mChapterCount
        return ppc * info.mChapterIndex + ppc * (pageIndex / totalPage.toFloat())
    }

    /**
     * 更新UiState同时设置当前章节的KEY ID，当阅读模式切换时能起到作用
     *
     * 2024-03-10 22:48:44 周日 下午
     * @author crowforkotlin
     */
    fun updateUiState(readerUiState: ReaderUiState) {
        mCurrentChapterPageKey = readerUiState.mChapterID
        _uiState.value = readerUiState
    }

    /**
     * 处理Comic滚动
     *
     * 2024-02-06 20:29:30 周二 下午
     * @author crowforkotlin
     */
    fun onScroll(dy: Int, position: Int, fraction: Int) {
        if (dy < 0 && position - 2 < CHAPTER_PRELOADED_INDEX) {
            loadPrevNextChapter(isNext = false)
        }
        else if (dy > 0 && position + 2 > mChapterLoader.mPageTotalSize + mChapterPageList.size * fraction - CHAPTER_PRELOADED_INDEX) {
            loadPrevNextChapter(isNext = true)
        }
    }

    /**
     * Compose 画布接近边界时触发上一章/下一章预加载；短章节场景（页数少于预加载窗口）直接按边界下标判定。
     */
    fun onCanvasPositionChanged(isForward: Boolean, itemIndex: Int, totalItems: Int) {
        if (totalItems <= 0) return
        if (!isForward && itemIndex <= CHAPTER_PRELOADED_INDEX) {
            loadPrevNextChapter(isNext = false)
        } else if (isForward && itemIndex >= (totalItems - 1 - CHAPTER_PRELOADED_INDEX).coerceAtLeast(0)) {
            loadPrevNextChapter(isNext = true)
        }
    }

    fun retryInitialChapter() {
        _mInitialLoadError.value = false
        input(BookIntent.GetComicPage(mPathword, mCurrentChapterUuid))
    }

    fun retryAdjacentChapter(uuid: String, isNext: Boolean) {
        if (uuid.isBlank()) return
        if (_mAdjacentError.value?.isNext == isNext) {
            _mAdjacentError.value = null
        }
        loadPrevNextChapter(isNext = isNext, explicitUuid = uuid)
    }

    fun consumeStandardTarget(id: Int) {
        _mUnitPages.compareAndSet(id, null)
    }

    fun loadStandardChapter(uuid: String, isNext: Boolean) {
        if (uuid.isBlank()) return
        // 如果该章已经在内存中，直接切换指针，避免重复网络请求
        val cached = mChapterLoader._mChapterPageList.firstOrNull { it.second.mChapterInfo.mChapterUuid == uuid }
        if (cached != null) {
            mCurrentChapterPageKey = cached.first
            _mUnitPages.value = cached.first
            return
        }
        input(BookIntent.GetComicPage(mPathword, uuid, isNext = isNext, isReloadEnable = true))
    }

    /**
     * 加载上一章或者下一章
     *
     * 2024-03-10 22:48:06 周日 下午
     * @author crowforkotlin
     */
    private fun loadPrevNextChapter(isNext: Boolean, explicitUuid: String? = null) {
        val prevJob = mLoadingJob
        if (prevJob?.isActive == true) return
        mLoadingJob = launchJob {
            prevJob?.join()
            if (isActive) {
                mIsNext = isNext
                val uuid = explicitUuid ?: if (isNext) {
                    mChapterNextUuid
                } else {
                    mChapterPrevUuid
                }
                if (uuid.isNullOrBlank()) return@launchJob
                // 该章已加载在当前缓存列表中时不再重复拉取
                if (mChapterLoader._mChapterPageList.any { it.second.mChapterInfo.mChapterUuid == uuid }) {
                    return@launchJob
                }
                getComicPage(BookIntent.GetComicPage(mPathword, uuid, isNext, null), isNext)
            }
        }
    }

    /**
     * 初始化漫画阅读信息、用于初始化工作，可恢复已阅读位置
     *
     * 2024-03-10 22:44:32 周日 下午
     * @author crowforkotlin
     */
    fun initComicReader(complete: (MangaXMineReaderComicEntity?) -> Unit) {
        val book = mComicUuid
        val chapter = mCurrentChapterUuid
        viewModelScope.launch {
            val saved = withContext(progressIO) {
                try {
                    appMangaXDatabase.mComicDao.getComic(readerAccount, book, chapter)
                } catch (_: android.database.SQLException) {
                    null
                }
            }
            mReaderComic = saved
            complete(saved)
        }
    }

    private var pendingPosition: MangaXMineReaderComicEntity? = null
    private var scheduledSave: Job? = null

    // 在主线程快照章节与页码，避免切章之后 IO 协程读到另一个 UUID。
    fun updatePos(position: Int, offset: Int, chapterID: Int) {
        val now = Date()
        val last = mReaderComic
        if (last != null && last.mChapterUUID == mCurrentChapterUuid &&
            last.mChapterPagePosition == position && last.mChapterPagePositionOffset == offset) return
        val snapshot = MangaXMineReaderComicEntity(
            mAccount = readerAccount,
            mComicUUID = mComicUuid,
            mChapterUUID = mCurrentChapterUuid,
            mChapterId = chapterID,
            mChapterPagePosition = position,
            mChapterPagePositionOffset = offset,
            mCreatedAt = last?.mCreatedAt ?: now,
            mUpdatedAt = now,
        )
        mReaderComic = snapshot
        pendingPosition = snapshot
        if (last?.mChapterUUID != snapshot.mChapterUUID) {
            flushPosition()
        } else if (scheduledSave?.isActive != true) {
            scheduledSave = viewModelScope.launch {
                delay(400)
                scheduledSave = null
                flushPosition()
            }
        }
    }

    fun flushPosition() {
        scheduledSave?.cancel()
        scheduledSave = null
        val snapshot = pendingPosition ?: return
        pendingPosition = null
        progressScope.launch {
            try {
                appMangaXDatabase.mComicDao.upSertReaderComic(snapshot)
            } catch (error: android.database.SQLException) {
                android.util.Log.w("ComicReader", "Cannot save reading position", error)
            }
        }
    }

    override fun onCleared() {
        flushPosition()
        super.onCleared()
    }

    fun getChapterPagePos() = mReaderComic?.mChapterPagePosition ?: 1
    fun getPosOffset() = mReaderComic?.mChapterPagePositionOffset ?: 1

    /**
     * 尝试更新当前漫画信息如果uuid不同则更新到数据库
     *
     * 2024-03-10 22:40:11 周日 下午
     * @author crowforkotlin
     */
    inline fun tryUpdateReaderComicInfo(position: Int, offset: Int, chapterID: Int, readerInfo: ReaderInfo, update: (ComicActivityInfo) -> Unit) {
        if (readerInfo.mChapterUuid != mCurrentChapterUuid) {
            syncReadProgressToServer(mPathword, readerInfo.mChapterUuid.orEmpty())
            mComicInfo = mComicInfo.copy(
                mChapterCurrentUuid = readerInfo.mChapterUuid.orEmpty(),
                mChapterNextUuid = readerInfo.mNextUUID.orEmpty(),
                mChapterPrevUuid = readerInfo.mPrevUUID.orEmpty(),
                mSubTitle = readerInfo.mChapterName.orEmpty()
            )
            update(mComicInfo)
            updatePos(position, offset, chapterID)
        } else {
            updatePos(position, offset, chapterID)
        }
    }

    /**
     * 登录态将当前阅读章节同步到服务端（失败静默忽略，不影响本地离线或正常阅读）。
     */
    fun syncReadProgressToServer(pathword: String, chapterUuid: String) {
        if (readerAccount != MangaXPreferencesConfig.mCopyName) return
        ReadingSync.submit(repository, pathword, chapterUuid, novel = false)
    }
}