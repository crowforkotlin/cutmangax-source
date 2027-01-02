@file:Suppress("FunctionName", "NonAsciiCharacters")

package com.crow.module_book.ui.compose

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.ChapterUpdateIndex
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.ProvideDetailTextScale
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_book.R
import com.crow.module_book.model.BookEventTags.LOGIN_CHAPTER_HAS_BEEN_SETED
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.model.resp.novel_info.NovelInfoResult
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.crow.module_book.ui.viewmodel.DetailFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR
import com.crow.mangax.R as mangaR

/**
 * 轻小说详情页的 Compose Route：持有全部页面状态，把 NovelInfoFragment 的页面逻辑
 * 原样搬过来，渲染交给 [NovelInfoScreen]。
 *
 * 「阅读器已设置过章节」标记在 [BookEventTags]：服务端历史置位、离开页面时移除，
 * 与漫画详情 Route 共用同一常量，避免两套壳各存一份字面量。
 */
@Composable
fun NovelInfoRoute(
    pathword: String,
    name: String,
    /** 下载管理页进入时传 true：只读本地详情与卷 meta 缓存，不主动发起网络请求 */
    offlineOnly: Boolean = false,
    onCoverPreview: (imageUrl: String, name: String) -> Unit,
    onBack: () -> Unit,
    /** 点详情页 tag：把标签名与对应 pathword 交给宿主跳分类页 */
    onTagClick: (name: String, pathword: String) -> Unit = { _, _ -> },
    /** 打开独立的小说下载页（按卷勾选下载），不再就地下载第一卷 */
    onNavigateDownload: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by globalVm.mAccount.collectAsStateWithLifecycle()
    val accountName = account?.mUsername.orEmpty()
    val accountRevision = rememberShelfAccountRevision()
    val shelfUndo = remember(pathword, accountName, accountRevision) { ShelfUndoController(accountName) }

    // ---- 页面状态（与 Fragment 版字段一一对应）----
    var title by remember { mutableStateOf(name) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    var coverState by remember { mutableStateOf(BookCoverState()) }
    var metaState by remember { mutableStateOf(BookMetaState()) }
    var actionState by remember { mutableStateOf(BookActionState()) }
    var descState by remember { mutableStateOf(BookDescState()) }
    // 从阅读器返回本页会重建：用 rememberSaveable 记住正在读的那一卷/话，否则没有高亮
    var readChapter by rememberSaveable(pathword) { mutableStateOf<String?>(null) }
    var readVolumeId by rememberSaveable(pathword) { mutableStateOf<String?>(null) }
    // 从详情页返回/tab 切换都会重建本页：选中项必须可保存，否则总跳回第一卷
    var chapterTabSelected by rememberSaveable { mutableStateOf(0) }
    var pageSlideRevision by remember { mutableIntStateOf(0) }
    val locationAccount = MangaXPreferencesConfig.mCopyName
    val locationOwner =
        remember(pathword, locationAccount, accountRevision) {
            "$pathword\u0000$locationAccount\u0000$accountRevision"
        }
    val currentLocationOwner by androidx.compose.runtime.rememberUpdatedState(locationOwner)
    var savedLocationOwner by rememberSaveable { mutableStateOf(locationOwner) }
    var catalogReady by remember { mutableStateOf(false) }
    var cachedVolumeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 异步缓存读取与延时失败回调需要校验所属位置和请求版本，避免过期写入落到新页面
    val asyncRequestVersion = remember { intArrayOf(0) }
    // 卷缓存扫描单独递增版本，避免并发旧查询覆盖较新的结果
    val cachedVolumeRefreshVersion = remember { intArrayOf(0) }

    // 非 Compose 状态：普通 remember 字段
    val listState =
        androidx.compose.foundation.lazy
            .rememberLazyListState()
    var novelInfoPage by remember { mutableStateOf<NovelInfoResp?>(null) }
    var volumes by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    val directory by remember { derivedStateOf { NovelVolumeDirectory(volumes) } }
    val baseEvent = remember { BaseEvent.getSIngleInstance() }

    // 配置读取只在进入页面时取一次：Fragment 版同样是进页面时生效
    val chineseConvert = remember { mChineseConvert }
    val volumeJson =
        remember {
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        }

    fun isLocationCurrent(owner: String): Boolean =
        owner == currentLocationOwner &&
            locationAccount == MangaXPreferencesConfig.mCopyName &&
            accountRevision == MangaXPreferencesConfig.copyNameRevision()

    // 统一校验异步任务仍属于当前页面位置与最新请求版本
    fun isTaskCurrent(
        owner: String,
        version: Int,
        latest: IntArray,
    ): Boolean = isLocationCurrent(owner) && version == latest[0]

    fun refreshCachedVolumeIds() {
        val appContext = context.applicationContext
        val requestOwner = locationOwner
        cachedVolumeRefreshVersion[0] += 1
        val requestVersion = cachedVolumeRefreshVersion[0]
        scope.launch {
            val volumeIds =
                withContext(Dispatchers.IO) {
                    NovelDownloadStore.cachedVolumeIds(appContext, pathword, includeReadCache = true)
                }
            if (isTaskCurrent(requestOwner, requestVersion, cachedVolumeRefreshVersion)) {
                cachedVolumeIds = volumeIds
            }
        }
    }

    // ---- 渲染函数（Fragment 版私有方法等价；先声明后使用）----

    fun processChapterErrorResult(reason: String?) {
        errorText = reason?.takeIf { it.isNotBlank() } ?: context.getString(mangaR.string.mangax_loading_error)
        isError = true
    }

    fun processChapterFailureResult(invalidResp: String?) {
        if (isRefreshing) {
            // 正在刷新时错误层还不到显示时机，先只在 SnackBar 位置提示（Route 用 toast 代替）
            toast(invalidResp ?: context.getString(mangaR.string.mangax_unknow_error))
        } else {
            isRefreshing = false
            processChapterErrorResult(invalidResp ?: context.getString(mangaR.string.mangax_unknow_error))
        }
    }

    fun showNovelInfoPage(persistToDisk: Boolean = !offlineOnly) {
        val novelInfo = novelInfoPage?.mNovel ?: return
        // 在线加载或手动刷新成功时同步更新 book.json 与 info.json
        if (persistToDisk) {
            val appContext = context.applicationContext
            val serializedInfo =
                novelInfoPage?.let {
                    runCatching { volumeJson.encodeToString(NovelInfoResp.serializer(), it) }.getOrNull()
                }
            scope.launch(Dispatchers.IO) {
                NovelDownloadStore.writeBookInfo(appContext, pathword, novelInfo.mName, novelInfo.mCover)
                if (!serializedInfo.isNullOrBlank()) {
                    NovelDownloadStore.writeInfo(appContext, pathword, serializedInfo)
                }
            }
        }
        vm.observeReadingChapter(novelInfo.mUuid.orEmpty(), BookType.NOVEL)
        val cover = getImageUrlByProxy(novelInfo.mCover)
        coverState = BookCoverState(cover = cover)
        val status =
            when (novelInfo.mStatus.mValue) {
                Status.LOADING, Status.FINISH -> context.getString(R.string.BookComicStatus, novelInfo.mStatus.mDisplay)
                else -> ". . ."
            }
        if (chineseConvert) {
            val requestOwner = locationOwner
            val requestVersion = asyncRequestVersion[0]
            // 简繁转换时 chapter/status/title/desc/themes 必须同批转换，拆开写会出现部分文案未转
            scope.launch {
                if (!isTaskCurrent(requestOwner, requestVersion, asyncRequestVersion)) return@launch
                metaState =
                    metaState.copy(
                        authors =
                            normalizeBookAuthors(
                                novelInfo.mAuthor.map {
                                    BookAuthor(it.mName, it.mPathWord)
                                },
                            ).map { it.copy(name = MangaXChineseConverter.convert(it.name)) },
                        hot = context.getString(R.string.book_hot, formatHotValue(novelInfo.mPopular)),
                        update = context.getString(R.string.book_update, novelInfo.mDatetimeUpdated),
                        chapter =
                            MangaXChineseConverter.convert(
                                context.getString(R.string.book_new_chapter, novelInfo.mLastChapter.mName),
                            ),
                        status = MangaXChineseConverter.convert(status),
                    )
                title = MangaXChineseConverter.convert(novelInfo.mName)
                descState =
                    BookDescState(
                        desc = MangaXChineseConverter.convert(novelInfo.mBrief.removeWhiteSpace()),
                        themes = novelInfo.mTheme.map { MangaXChineseConverter.convert(it.mName) },
                    )
            }
        } else {
            metaState =
                metaState.copy(
                    authors = normalizeBookAuthors(novelInfo.mAuthor.map { BookAuthor(it.mName, it.mPathWord) }),
                    hot = context.getString(R.string.book_hot, formatHotValue(novelInfo.mPopular)),
                    update = context.getString(R.string.book_update, novelInfo.mDatetimeUpdated),
                    chapter = context.getString(R.string.book_new_chapter, novelInfo.mLastChapter.mName),
                    status = status,
                )
            title = novelInfo.mName
            descState =
                BookDescState(
                    desc = novelInfo.mBrief.removeWhiteSpace(),
                    themes = novelInfo.mTheme.map { it.mName },
                )
        }
    }

    fun showChapterPage(
        chapterResp: NovelChapterResp?,
        invalidResp: String?,
        isOfflineAssembled: Boolean = false,
    ) {
        if (chapterResp == null) {
            if (volumes.isNotEmpty()) {
                // 已有旧卷时保留当前目录与滚动位置，只提示本次刷新失败
                isRefreshing = false
                toast(invalidResp ?: context.getString(mangaR.string.mangax_unknow_error))
            } else {
                processChapterFailureResult(invalidResp)
            }
            return
        }
        isRefreshing = false
        isError = false
        volumes = chapterResp.mList
        catalogReady = true
        if (volumes.isEmpty()) listState.requestScrollToItem(0)
        chapterTabSelected = directory.selectedIndex(chapterTabSelected)
        // 离线组装的卷目录不录入；真实目录只保存当前作品的末页标题副本
        if (!isOfflineAssembled) {
            ChapterUpdateIndex.record(
                isComic = false,
                pathword = pathword,
                offset = chapterResp.mOffset,
                total = chapterResp.mTotal,
                items = chapterResp.mList,
                name = { volume -> volume.name.takeIf { volume.bookPathWord == pathword } },
            )
        }
        // 首次有效目录（含空目录）与每次成功刷新只在这里触发一次缓存卷扫描
        refreshCachedVolumeIds()
    }

    /**
     * 从本地磁盘缓存还原小说详情与已缓存卷目录（供 offlineOnly 入口与断网自动回退共用）。
     *
     * 优先读取在线时落盘的完整 `info.json`；老下载只有 `book.json` 时也用书名、封面与卷 meta 兜底。
     */
    suspend fun loadCachedInfo(
        silentOnEmpty: Boolean = false,
        forceReload: Boolean = false,
    ): Boolean {
        val requestOwner = locationOwner
        val requestVersion = asyncRequestVersion[0]
        val appContext = context.applicationContext
        val (cachedInfo, cachedChapters) =
            withContext(Dispatchers.IO) {
                val rawInfo = NovelDownloadStore.readInfo(appContext, pathword)
                val decodedInfo =
                    rawInfo?.let {
                        runCatching { volumeJson.decodeFromString(NovelInfoResp.serializer(), it) }.getOrNull()
                    }
                val bookInfo = NovelDownloadStore.readBookInfo(appContext, pathword)
                val volumesMeta =
                    NovelDownloadStore
                        .listBookVolumeMetas(appContext, pathword, includeReadCache = true)
                        .mapNotNull { raw ->
                            runCatching { volumeJson.decodeFromString(Volume.serializer(), raw) }.getOrNull()
                        }.sortedBy { it.sort }
                val mappedChapters =
                    volumesMeta.map { vol ->
                        NovelChapterResult(
                            bookId = vol.bookId,
                            bookPathWord = vol.bookPathWord.ifBlank { pathword },
                            count = vol.count,
                            id = vol.id,
                            index = vol.index,
                            name = vol.name,
                            next = vol.next.orEmpty(),
                            prev = "",
                            sort = vol.sort,
                        )
                    }
                val resolvedInfo =
                    decodedInfo ?: if (bookInfo != null || mappedChapters.isNotEmpty()) {
                        NovelInfoResp(
                            mNovel =
                                NovelInfoResult(
                                    mCover = bookInfo?.second.orEmpty(),
                                    mName = bookInfo?.first?.takeIf { it.isNotBlank() } ?: name,
                                    mPathWord = pathword,
                                ),
                        )
                    } else {
                        null
                    }
                resolvedInfo to mappedChapters
            }

        if (!isTaskCurrent(requestOwner, requestVersion, asyncRequestVersion)) {
            throw kotlinx.coroutines.CancellationException("Location changed")
        }
        if (cachedInfo == null) {
            isRefreshing = false
            if (!silentOnEmpty) {
                toast(context.getString(R.string.book_download_detail_unavailable))
            }
            return false
        }

        if (novelInfoPage == null || forceReload) {
            novelInfoPage = cachedInfo
            vm.applyCachedNovelInfo(cachedInfo)
            showNovelInfoPage(persistToDisk = false)
        }

        if (cachedChapters.isNotEmpty()) {
            showChapterPage(
                NovelChapterResp(
                    mList = cachedChapters,
                    mTotal = cachedChapters.size,
                    mLimit = cachedChapters.size,
                    mOffset = 0,
                ),
                null,
                isOfflineAssembled = true,
            )
            return true
        }

        isRefreshing = false
        if (!silentOnEmpty) {
            toast(context.getString(R.string.book_download_local_chapters_empty))
        }
        return false
    }

    fun shelfKey(): ShelfKey? =
        novelInfoPage
            ?.mNovel
            ?.takeIf { !offlineOnly && it.mPathWord == pathword }
            ?.mUuid
            ?.takeIf {
                it.isNotBlank() && accountName.isNotBlank() && accountName == MangaXPreferencesConfig.mCopyName &&
                    accountRevision == MangaXPreferencesConfig.copyNameRevision()
            }?.let { ShelfKey(accountName, it, accountRevision) }

    fun submitShelf(request: ShelfMutation) {
        vm.input(BookIntent.AddNovelToBookshelf(request.key.book, if (request.collect) 1 else 0, requestId = request.id))
    }

    fun syncShelf() {
        if (shelfUndo.beginSync()) vm.input(BookIntent.GetNovelBrowserHistory(pathword, shelfRevision = shelfUndo.historyRevision))
    }

    // ---- 交互回调 ----

    fun onRefresh() {
        if (isRefreshing) return
        // 离线入口同样允许下拉刷新尝试联网同步最新详情与卷目录；无网时自动回到本地缓存
        isError = false
        isRefreshing = true
        asyncRequestVersion[0] += 1
        if (shelfKey() != null) {
            if (shelfUndo.needsSync) {
                syncShelf()
            } else {
                vm.input(BookIntent.GetNovelBrowserHistory(pathword, shelfRevision = shelfUndo.historyRevision))
            }
        }
        vm.input(BookIntent.GetNovelInfoPage(pathword, locationScope = locationOwner))
    }

    fun onCoverClick() {
        val novelInfo = novelInfoPage?.mNovel ?: return
        // 预览页按「原图」开关自行处理代理/原图 URL：这里必须传原始地址，
        // 传已代理过的 URL 会让预览侧 getOriginalCover 二次替换失效（Fragment 版 :412 同样传原始值）
        onCoverPreview(novelInfo.mCover, novelInfo.mName)
    }

    fun onCollectClick() {
        if (offlineOnly) return
        // 未登录先给"请登录"，不要因为页面数据没到而静默返回、让人以为是加载失败
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.book_add_invalid))
            return
        }
        val key = shelfKey() ?: return
        if (shelfUndo.needsSync) {
            syncShelf()
            return
        }
        shelfUndo.begin(key, !actionState.isCollected)?.let { submitShelf(it) }
    }

    fun onCommentClick() {
        // 评论底部弹层有独立 BookViewModel 实例，共用详情 VM 时输出会互串；评论迁移在步骤 5 后半完成
        toast(context.getString(mangaR.string.mangax_loading_error))
    }

    fun onChapterTabSelected(index: Int) {
        if (index !in directory.labels.indices || index == chapterTabSelected) return
        chapterTabSelected = index
        pageSlideRevision++
    }

    // 阅读器以 RESULT_OK 返回当前卷 id 时，同步本页高亮与续读目标；切卷写库仍由阅读器负责
    val readerLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val volumeId =
                    result.data
                        ?.getStringExtra(NovelReaderActivity.EXTRA_VOLUME_ID)
                        ?.takeIf { it.isNotBlank() }
                if (volumeId != null) {
                    readVolumeId = volumeId
                    val volume = volumes.firstOrNull { it.id == volumeId }
                    if (volume != null) {
                        val chapterName = fixEncodingIfNeeded(volume.name)
                        readChapter = chapterName
                        actionState = actionState.copy(readChapter = chapterName)
                    }
                }
            }
        }

    fun openReader(chapter: NovelChapterResult) {
        val id = chapter.id?.takeIf { it.isNotBlank() } ?: return
        val novel = novelInfoPage?.mNovel
        val volumeIds = ArrayList<String>()
        val volumeNames = ArrayList<String>()
        // 按目录顺序传递卷 id 与卷名：过滤空 id 并按 id 去重，只带轻量元数据，不带任何正文
        volumes
            .filter { !it.id.isNullOrBlank() }
            .distinctBy { it.id }
            .forEach { volume ->
                volumeIds.add(volume.id.orEmpty())
                volumeNames.add(volume.name)
            }
        val intent =
            Intent(context, NovelReaderActivity::class.java).apply {
                putExtra(NovelReaderActivity.EXTRA_PATH_WORD, pathword)
                putExtra(
                    NovelReaderActivity.EXTRA_BOOK_NAME,
                    novel
                        ?.mName
                        ?.ifBlank { title }
                        .orEmpty()
                        .ifBlank { title },
                )
                putExtra(NovelReaderActivity.EXTRA_BOOK_UUID, novel?.mUuid.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, id)
                putExtra(NovelReaderActivity.EXTRA_VOLUME_NAME, chapter.name)
                putExtra(NovelReaderActivity.EXTRA_NEXT, chapter.next.takeIf { it.isNotBlank() })
                putExtra(NovelReaderActivity.EXTRA_PREV, chapter.prev.takeIf { it.isNotBlank() })
                putStringArrayListExtra(NovelReaderActivity.EXTRA_VOLUME_IDS, volumeIds)
                putStringArrayListExtra(NovelReaderActivity.EXTRA_VOLUME_NAMES, volumeNames)
                putExtra(NovelReaderActivity.EXTRA_OFFLINE_ONLY, offlineOnly)
            }
        readerLauncher.launch(intent)
    }

    fun startReading() {
        val volume = resolveNovelVolume(volumes, readVolumeId, readChapter)
        if (volume == null || volume.id.isNullOrBlank()) {
            val message = if (volumes.isEmpty()) mangaR.string.mangax_loading_error_need_refresh else R.string.book_resume_missing
            toast(context.getString(message))
            return
        }
        openReader(volume)
    }

    fun onReadNowClick() {
        startReading()
    }

    fun onDownloadClick() {
        onNavigateDownload()
    }

    // ---- 副作用 ----

    // 返回详情页时刷新本机已缓存卷集合（下载页/阅读器可能新增或删除缓存）
    val activity = context as? AppCompatActivity
    DisposableEffect(activity, locationOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                // 跳过注册时的首次同步回调与切号/切作品后的旧位置，避免与目录刷新重复读盘
                if (event == Lifecycle.Event.ON_RESUME &&
                    catalogReady &&
                    locationOwner == savedLocationOwner
                ) {
                    refreshCachedVolumeIds()
                }
            }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // 离开页面清掉服务端历史置的标记（对应 Fragment onStop）
    DisposableEffect(Unit) {
        onDispose { baseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED) }
    }

    // ---- 意图输出分发（对应 initObserver 的 onOutput）----
    LaunchedEffect(vm, shelfUndo, locationOwner) {
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetNovelInfoPage -> {
                    if (intent.pathword != pathword || !isLocationCurrent(intent.locationScope)) return@output
                    if (intent.novelInfo != null && intent.novelInfo !== vm.mNovelInfoPage) return@output
                    intent.mViewState
                        .doOnError { _, message ->
                            if (!isLocationCurrent(intent.locationScope)) return@doOnError
                            val reason = DetailFailure.display(message)
                            if (volumes.isNotEmpty()) {
                                isRefreshing = false
                                toast(reason)
                            } else {
                                val requestOwner = intent.locationScope
                                val requestVersion = asyncRequestVersion[0]
                                scope.launch {
                                    if (!isTaskCurrent(requestOwner, requestVersion, asyncRequestVersion)) {
                                        return@launch
                                    }
                                    val restored = loadCachedInfo(silentOnEmpty = true)
                                    isRefreshing = false
                                    if (restored) {
                                        toast(context.getString(UiR.string.base_ui_fallback, reason))
                                    } else {
                                        processChapterErrorResult(reason)
                                    }
                                }
                            }
                        }.doOnSuccess {
                            if (!isLocationCurrent(intent.locationScope)) return@doOnSuccess
                            asyncRequestVersion[0] += 1
                            novelInfoPage = intent.novelInfo
                            showNovelInfoPage(persistToDisk = true)
                            // 详情成功后链发章节请求（原 doOnBookPageIntent 语义）
                            vm.input(BookIntent.GetNovelChapter(intent.pathword, locationScope = locationOwner))
                        }
                }
                is BookIntent.GetNovelChapter -> {
                    if (intent.pathword != pathword || !isLocationCurrent(intent.locationScope)) return@output
                    if (intent.novelChapter != null && intent.novelChapter !== vm.mNovelChapterResp) return@output
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (!isLocationCurrent(intent.locationScope)) return@doOnError
                            // Fragment 版：finishRefreshAnimation 先跑；刷新中先盖一次错误层，
                            // 收起动画结束后（300ms）再无条件置一次，保证刷新收起后错误层可见
                            val wasRefreshing = isRefreshing
                            isRefreshing = false
                            val reason = intent.invalidResp
                            val requestOwner = intent.locationScope
                            val requestVersion = asyncRequestVersion[0]
                            scope.launch {
                                if (!isTaskCurrent(requestOwner, requestVersion, asyncRequestVersion)) {
                                    return@launch
                                }
                                if (volumes.isNotEmpty()) {
                                    if (wasRefreshing) {
                                        toast(reason ?: context.getString(mangaR.string.mangax_loading_error))
                                    }
                                    return@launch
                                }
                                if (offlineOnly) {
                                    val loaded = loadCachedInfo(silentOnEmpty = true, forceReload = true)
                                    if (loaded || volumes.isNotEmpty()) {
                                        if (wasRefreshing) toast(reason ?: context.getString(mangaR.string.mangax_loading_error))
                                    } else {
                                        processChapterErrorResult(reason)
                                    }
                                    return@launch
                                }
                                // 断网时若本地已有缓存卷，自动切回离线卷列表，不让错误层遮住可读书目
                                if (loadCachedInfo(silentOnEmpty = true)) return@launch
                                if (wasRefreshing) processChapterErrorResult(reason)
                                kotlinx.coroutines.delay(300L)
                                if (!isTaskCurrent(requestOwner, requestVersion, asyncRequestVersion)) {
                                    return@launch
                                }
                                if (volumes.isEmpty()) processChapterErrorResult(reason)
                            }
                        }.doOnSuccess {
                            if (!isLocationCurrent(intent.locationScope)) return@doOnSuccess
                            isRefreshing = false
                            showChapterPage(intent.novelChapter, intent.invalidResp)
                        }
                }
                is BookIntent.AddNovelToBookshelf ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (shelfUndo.finish(intent.requestId, shelfKey(), success = false, uncertain = true)) {
                                toast(context.getString(R.string.book_shelf_sync_required))
                                syncShelf()
                            }
                        }.doOnSuccess {
                            val response = intent.baseResultResp
                            val success = response?.mCode == 200
                            if (shelfUndo.finish(intent.requestId, shelfKey(), success, uncertain = response == null)) {
                                if (success) {
                                    actionState = actionState.copy(isCollected = intent.isCollect == 1)
                                    if (intent.isCollect == 1) successFeedback(context.getString(R.string.book_add_success))
                                } else {
                                    toast(
                                        response?.mMessage?.takeIf { it.isNotBlank() }
                                            ?: context.getString(mangaR.string.mangax_unknow_error),
                                    )
                                    if (response == null) syncShelf()
                                }
                            }
                        }

                is BookIntent.GetNovelBrowserHistory ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            if (intent.pathword == pathword) {
                                shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = false)
                                if (shelfUndo.needsSync && shelfUndo.acceptsHistory(intent.shelfRevision, shelfKey())) {
                                    toast(context.getString(mangaR.string.mangax_unknow_error))
                                }
                            }
                        }.doOnSuccess {
                            if (intent.pathword != pathword) return@doOnSuccess
                            shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = false)
                            if (!shelfUndo.acceptsHistory(intent.shelfRevision, shelfKey())) return@doOnSuccess
                            val browser =
                                intent.novelBrowser ?: run {
                                    shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = false)
                                    return@doOnSuccess
                                }
                            shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = true)
                            // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                            actionState =
                                if (browser.mCollect == null || browser.mCollect <= 0) {
                                    actionState.copy(isCollected = false)
                                } else {
                                    actionState.copy(isCollected = true)
                                }
                            // 本地有真实进度时服务端历史整体让位：按钮与列表高亮都不写，
                            // 否则会出现「按钮写本地那一章、列表高亮服务端旧章节」的错位。
                            if (actionState.readChapter != null) return@doOnSuccess
                            val browse = browser.mBrowse ?: return@doOnSuccess
                            val chapterName = fixEncodingIfNeeded(browse.chapterName)
                            baseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
                            readVolumeId = browse.chapterId?.takeIf { it.isNotBlank() }
                            readChapter = chapterName
                            actionState = actionState.copy(readChapter = chapterName)
                        }

                else -> {}
            }
        }
    }

    // 本地进度：按钮态与列表高亮都以它为准，服务端历史只在没有本地进度时兜底
    val chapterEntity by vm.mChapterEntity.collectAsStateWithLifecycle()
    LaunchedEffect(chapterEntity, novelInfoPage?.mNovel?.mUuid) {
        val chapter =
            chapterEntity?.takeIf {
                it.mAccount == MangaXPreferencesConfig.mCopyName && it.mBookUuid == novelInfoPage?.mNovel?.mUuid
            } ?: return@LaunchedEffect
        actionState = actionState.copy(readChapter = fixEncodingIfNeeded(chapter.mChapterName))
        // 刚读完的那一卷就是最新真相：列表高亮必须跟着走，
        // 否则会被"服务端历史已设置"标记挡住，表现为按钮写本地、高亮停在服务端旧卷
        readVolumeId = chapter.mChapterCurrentUuid.takeIf { it.isNotBlank() }
        readChapter = chapter.mChapterName
    }

    // ---- 首次进入（对应 onInitData）----
    LaunchedEffect(shelfUndo, novelInfoPage?.mNovel?.mUuid, offlineOnly) {
        if (!offlineOnly && shelfKey() != null) syncShelf()
    }
    LaunchedEffect(shelfUndo) {
        actionState = actionState.copy(isCollected = false)
    }
    LaunchedEffect(locationOwner) {
        if (savedLocationOwner != locationOwner) {
            savedLocationOwner = locationOwner
            chapterTabSelected = 0
            listState.requestScrollToItem(0)
            volumes = emptyList()
            novelInfoPage = null
            catalogReady = false
            cachedVolumeIds = emptySet()
            isRefreshing = false
            isError = false
            errorText = ""
            title = name
            coverState = BookCoverState()
            metaState = BookMetaState()
            actionState = BookActionState()
            descState = BookDescState()
            readChapter = null
            readVolumeId = null
        }
        asyncRequestVersion[0] += 1
        cachedVolumeRefreshVersion[0] += 1
        if (offlineOnly) {
            val loaded = loadCachedInfo(silentOnEmpty = true)
            if (!loaded) {
                processChapterErrorResult(context.getString(R.string.book_download_detail_unavailable))
            }
            return@LaunchedEffect
        }
        val cachedInfo = vm.cachedNovelInfo(pathword)
        if (cachedInfo == null) {
            // 详情成功后会加载目录，首次进入不再并发发出第二次目录请求。
            isRefreshing = true
            vm.input(BookIntent.GetNovelInfoPage(pathword, locationScope = locationOwner))
            return@LaunchedEffect
        }
        // 从下载页返回时本页会重建：详情与卷列表在 ViewModel 里还有缓存，
        // 直接用缓存重绘，不再发请求（否则会闪一次加载，卷列表也回到初始态）
        // showNovelInfoPage() 读的是本页的 novelInfoPage 状态，所以先把缓存赋回去再重绘
        cachedInfo.let {
            novelInfoPage = it
            showNovelInfoPage()
        }
        val cachedChapter = vm.mNovelChapterResp
        if (cachedChapter != null) {
            showChapterPage(cachedChapter, null)
        } else {
            vm.input(BookIntent.GetNovelChapter(pathword, locationScope = locationOwner))
        }
    }

    val selected = directory.selectedIndex(chapterTabSelected)
    val currentVolume =
        remember(volumes, readVolumeId, readChapter) {
            if (readVolumeId == null && readChapter == null) null else resolveNovelVolume(volumes, readVolumeId, readChapter)?.id
        }
    MangaXTheme {
        ShelfUndoContent(shelfUndo, { shelfKey() }, actionState.isCollected, { submitShelf(it) }) {
            ProvideDetailTextScale {
                NovelInfoScreen(
                    title = title,
                    initialLoading = (novelInfoPage == null || !catalogReady) && !isError,
                    isRefreshing = isRefreshing,
                    isError = isError,
                    errorText = errorText,
                    coverState = coverState,
                    metaState = metaState,
                    actionState = actionState,
                    descState = descState,
                    chapterTabLabels = directory.labels,
                    chapterTabSelected = selected,
                    pageSlideRevision = pageSlideRevision,
                    volumes = directory.entries(selected),
                    readVolumeId = currentVolume,
                    cachedVolumeIds = cachedVolumeIds,
                    listState = listState,
                    onBack = onBack,
                    onRefresh = { onRefresh() },
                    onRetry = { onRefresh() },
                    onCoverClick = { onCoverClick() },
                    onCollect = { onCollectClick() },
                    onDownload = { onDownloadClick() },
                    onComment = { onCommentClick() },
                    onReadNow = { onReadNowClick() },
                    onThemeClick = { themeName ->
                        // 分类接口要 pathword：按名字在作品主题表里查回来
                        val theme =
                            vm.mNovelInfoPage
                                ?.mNovel
                                ?.mTheme
                                ?.firstOrNull { it.mName == themeName }
                        onTagClick(themeName, theme?.mPathWord.orEmpty())
                    },
                    onChapterTabSelect = { onChapterTabSelected(it) },
                    onVolumeClick = ::openReader,
                )
            }
        }
    }
}

internal fun resolveNovelVolume(
    volumes: List<NovelChapterResult>,
    id: String?,
    name: String?,
): NovelChapterResult? =
    when {
        !id.isNullOrBlank() -> volumes.firstOrNull { it.id == id }
        !name.isNullOrBlank() -> volumes.singleOrNull { it.name == name }
        else -> volumes.firstOrNull()
    }

/** 目录分组只使用实际返回的卷，避免为不存在的卷显示空白标签。 */
internal class NovelVolumeDirectory(
    volumes: List<NovelChapterResult>,
) {
    private val groups = volumes.chunked(GROUP_SIZE)
    val labels =
        if (groups.size <
            2
        ) {
            emptyList()
        } else {
            groups.mapIndexed { i, list -> "${i * GROUP_SIZE + 1}-${i * GROUP_SIZE + list.size}" }
        }

    fun selectedIndex(index: Int): Int = index.coerceIn(0, groups.lastIndex.coerceAtLeast(0))

    fun entries(index: Int): List<NovelChapterResult> = groups.getOrNull(selectedIndex(index)).orEmpty()

    private companion object {
        const val GROUP_SIZE = 100
    }
}
