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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.MangaXUiScale
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.model.BookEventTags.HIDDEN_CHANED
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

    // ---- 页面状态（与 Fragment 版字段一一对应）----
    var title by remember { mutableStateOf(name) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    var coverState by remember { mutableStateOf(BookCoverState()) }
    var metaState by remember { mutableStateOf(BookMetaState()) }
    var actionState by remember { mutableStateOf(BookActionState()) }
    var descState by remember { mutableStateOf(BookDescState()) }
    var volumeItems by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    // 从阅读器返回本页会重建：用 rememberSaveable 记住正在读的那一卷/话，否则没有高亮
    var readChapter by rememberSaveable { mutableStateOf<String?>(null) }
    var chapterTabLabels by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    // 从详情页返回/tab 切换都会重建本页：选中项必须可保存，否则总跳回第一卷
    var chapterTabSelected by rememberSaveable { mutableStateOf(0) }
    var cachedVolumeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 本次页面会话内最近一次从阅读器返回的卷 id：仅存内存，供「继续阅读」优先按 id 续读
    var sessionVolumeId by remember { mutableStateOf<String?>(null) }

    // 非 Compose 状态：普通 remember 字段
    val listState =
        androidx.compose.foundation.lazy
            .rememberLazyListState()
    var isTabAlreadyAdded by rememberSaveable { mutableStateOf(false) }
    var novelInfoPage by remember { mutableStateOf<NovelInfoResp?>(null) }
    var volumes by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    val baseEvent = remember { BaseEvent.getSIngleInstance() }

    // 配置读取只在进入页面时取一次：Fragment 版同样是进页面时生效
    val chineseConvert = remember { mChineseConvert }
    val detailFontScale =
        remember {
            MangaXPreferencesConfig.mFontScaleDetail.coerceIn(MangaXUiScale.MIN, MangaXUiScale.MAX)
        }
    val volumeJson =
        remember {
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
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
        vm.findReadedBookChapterOnDB(novelInfo.mUuid.orEmpty(), BookType.NOVEL)
        val cover = getImageUrlByProxy(novelInfo.mCover)
        coverState = BookCoverState(cover = cover)
        val status =
            when (novelInfo.mStatus.mValue) {
                Status.LOADING, Status.FINISH -> context.getString(R.string.BookComicStatus, novelInfo.mStatus.mDisplay)
                else -> ". . ."
            }
        if (chineseConvert) {
            // 简繁转换时 chapter/status/title/desc/themes 必须同批转换，拆开写会出现部分文案未转
            scope.launch {
                metaState =
                    metaState.copy(
                        author = context.getString(R.string.book_author, novelInfo.mAuthor.joinToString { it.mName }),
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
                    author = context.getString(R.string.book_author, novelInfo.mAuthor.joinToString { it.mName }),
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

    fun addBookChapterSlector(
        total: Int?,
        isChangeGroup: Boolean?,
    ) {
        // 切分组时重置已加标记与标签（小说无分组，isChangeGroup 恒 null，逻辑保留以对齐基类变体）
        if (isChangeGroup == true) {
            isTabAlreadyAdded = false
            chapterTabLabels = emptyList()
        }
        // 分段个数向上取整；total 为 null 时隐藏分段选择器（Fragment 版 animateFadeOutGone 在 Route 省略）
        val tabItemCount = ((total?.plus(99)) ?: return) / 100
        if (!isTabAlreadyAdded) {
            if (tabItemCount > 1) {
                chapterTabLabels =
                    List(tabItemCount) { index ->
                        if (index == 0) "1-100" else "${index * 100 + 1}-${index * 100 + 100}"
                    }
                chapterTabSelected = 0
            }
            isTabAlreadyAdded = true
        }
    }

    fun showChapterPage(
        chapterResp: NovelChapterResp?,
        invalidResp: String?,
    ) {
        if (chapterResp == null) {
            processChapterFailureResult(invalidResp)
            return
        }
        isRefreshing = false
        isError = false
        // 记录下来供「开始阅读」「下载」使用：首项即第一卷。
        volumes = chapterResp.mList
        // Fragment 版在协程里直赋，Route 直接赋值等价
        volumeItems = chapterResp.mList
        addBookChapterSlector(chapterResp.mTotal, null)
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
            )
            return true
        }

        isRefreshing = false
        if (!silentOnEmpty) {
            toast(context.getString(R.string.book_download_local_chapters_empty))
        }
        return false
    }

    // ---- 交互回调 ----

    fun onRefresh() {
        if (isRefreshing) return
        // 离线入口同样允许下拉刷新尝试联网同步最新详情与卷目录；无网时自动回到本地缓存
        isError = false
        isRefreshing = true
        isTabAlreadyAdded = false
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
            vm.input(BookIntent.GetNovelBrowserHistory(pathword))
        }
        vm.input(BookIntent.GetNovelInfoPage(pathword))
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
        if (novelInfoPage == null) return
        val uuid = vm.mUuid ?: return
        vm.input(BookIntent.AddNovelToBookshelf(uuid, if (actionState.isCollected) 0 else 1))
    }

    fun onCommentClick() {
        // 评论底部弹层有独立 BookViewModel 实例，共用详情 VM 时输出会互串；评论迁移在步骤 5 后半完成
        toast(context.getString(mangaR.string.mangax_loading_error))
    }

    fun onChapterTabSelected(index: Int) {
        // 小说章节没有分段跳转语义：Fragment 版 onChapterTabSelected 只切标签，不重发请求。
        // 该回调在 Route 层是展示态同步，保持与 Fragment 等价。
        chapterTabSelected = index
    }

    /**
     * 下载第一卷整卷正文到本地，供离线阅读。
     *
     * 下载粒度是卷：服务端一个卷就是一个正文文件，阅读器按每章行区间切片，
     * 所以整卷存下来即可覆盖该卷所有章节。正文地址只在章节目录（`/volume/{id}`）里，
     * 点击时按需取一次，不在进入页面时预取。

     * 登记本机阅读记录（章级）。
     *
     * 小说接口里一章就是一个卷：`/volumes` 的列表项既是目录行也是阅读器定位正文的单位，
     * 卷内章节没有独立 uuid，所以 uuid 列记卷 id。
     */
    fun recordReadingProgress(chapter: NovelChapterResult) {
        val novel = novelInfoPage?.mNovel ?: return
        val bookUuid = novel.mUuid.orEmpty()
        // 没有作品 uuid 的行历史页没法跟服务端记录对齐（历史页按它去重），写进去只是脏数据
        if (bookUuid.isBlank()) return
        vm.updateBookChapterOnDB(
            MangaXChapterEntity(
                mAccount = MangaXPreferencesConfig.mCopyName,
                mBookUuid = bookUuid,
                mPathWord = pathword.takeIf { it.isNotBlank() },
                mBookName = novel.mName,
                mChapterType = BookType.NOVEL,
                mChapterName = chapter.name,
                mChapterCurrentUuid = chapter.id.orEmpty(),
                // 卷列表里的 next/prev 是相邻卷 id；首卷/末卷是空串，落库按 null 存
                mChapterNextUuid = chapter.next.takeIf { it.isNotBlank() },
                mChapterPrevUuid = chapter.prev.takeIf { it.isNotBlank() },
            ),
        )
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
                    sessionVolumeId = volumeId
                    val volume = volumes.firstOrNull { it.id == volumeId }
                    if (volume != null) {
                        val chapterName = fixEncodingIfNeeded(volume.name)
                        readChapter = chapterName
                        actionState = actionState.copy(readChapter = chapterName)
                    }
                }
            }
        }

    /**
     * 打开阅读器。
     *
     * 打开前先把「读到哪一章」写进本机章表：小说阅读器不发 UPDATE_CHAPTER 事件
     * （只有漫画阅读器发），而历史页的小说 Tab 读的正是这张表，不登记的话本地段永远是空的。
     */
    fun openReader(
        chapter: NovelChapterResult,
        chapterIndex: Int,
    ) {
        recordReadingProgress(chapter)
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
                    novelInfoPage
                        ?.mNovel
                        ?.mName
                        ?.ifBlank { title }
                        .orEmpty()
                        .ifBlank { title },
                )
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, chapter.id.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_CHAPTER_INDEX, chapterIndex)
                putStringArrayListExtra("novel_volume_ids", volumeIds)
                putStringArrayListExtra("novel_volume_names", volumeNames)
                putExtra("novel_offline_only", offlineOnly)
                putExtra("novel_book_uuid", novelInfoPage?.mNovel?.mUuid.orEmpty())
                // 通过 ActivityResult 启动，不能加 NEW_TASK，否则返回结果无法回传到本页
            }
        readerLauncher.launch(intent)
    }

    /** 接着上次读到的那一卷开始：优先按本次会话卷 id，其次按卷名，找不到才回到第一卷。 */
    fun startReading() {
        // 本次会话已有阅读器返回的卷 id 时优先按 id 续读，否则再按卷名匹配，最后回到第一卷
        val resumeById = sessionVolumeId?.let { id -> volumes.firstOrNull { it.id == id } }
        val resumeByName = readChapter?.let { name -> volumes.firstOrNull { it.name == name } }
        val volume = resumeById ?: resumeByName ?: volumes.firstOrNull()
        if (volume == null || volume.id.isNullOrBlank()) {
            toast(context.getString(mangaR.string.mangax_loading_error_need_refresh))
            return
        }
        openReader(volume, 0)
    }

    fun onReadNowClick() {
        startReading()
    }

    fun onDownloadClick() {
        onNavigateDownload()
    }

    // ---- 副作用 ----

    // 阅读器每翻到新的一话就经 FlowBus 整行 upsert 进数据库（对应 Fragment init 块）。
    // scope 版 register 内部自带 launch 且不返回句柄，离开页面不用也不能手动 cancel。
    DisposableEffect(vm) {
        FlowBus
            .with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER)
            .register(scope) { vm.updateBookChapterOnDB(it) }
        onDispose { }
    }

    fun refreshCachedVolumeIds() {
        val appContext = context.applicationContext
        scope.launch {
            cachedVolumeIds =
                withContext(Dispatchers.IO) {
                    NovelDownloadStore.cachedVolumeIds(appContext, pathword, includeReadCache = true)
                }
        }
    }

    LaunchedEffect(pathword, volumeItems) {
        refreshCachedVolumeIds()
    }

    // 返回详情页时刷新本机已缓存卷集合（下载页/阅读器可能新增或删除缓存）
    val activity = context as? AppCompatActivity
    DisposableEffect(activity) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) refreshCachedVolumeIds()
            }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // 离开页面清掉服务端历史置的标记（对应 Fragment onStop）
    DisposableEffect(Unit) {
        onDispose { baseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED) }
    }

    // ---- 意图输出分发（对应 initObserver 的 onOutput）----
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetNovelInfoPage ->
                    intent.mViewState
                        .doOnError { _, message ->
                            val reason = DetailFailure.display(message)
                            if (volumes.isNotEmpty()) {
                                isRefreshing = false
                                toast(reason)
                            } else {
                                scope.launch {
                                    val restored = loadCachedInfo(silentOnEmpty = true)
                                    isRefreshing = false
                                    if (restored) {
                                        refreshCachedVolumeIds()
                                        toast(context.getString(UiR.string.base_ui_fallback, reason))
                                    } else {
                                        processChapterErrorResult(reason)
                                    }
                                }
                            }
                        }.doOnSuccess {
                            novelInfoPage = intent.novelInfo
                            showNovelInfoPage(persistToDisk = true)
                            // 详情成功后链发章节请求（原 doOnBookPageIntent 语义）
                            vm.input(BookIntent.GetNovelChapter(intent.pathword))
                        }

                is BookIntent.GetNovelChapter ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            // Fragment 版：finishRefreshAnimation 先跑；刷新中先盖一次错误层，
                            // 收起动画结束后（300ms）再无条件置一次，保证刷新收起后错误层可见
                            val wasRefreshing = isRefreshing
                            isRefreshing = false
                            val reason = intent.invalidResp
                            scope.launch {
                                if (offlineOnly) {
                                    val loaded = loadCachedInfo(silentOnEmpty = true, forceReload = true)
                                    refreshCachedVolumeIds()
                                    if (loaded || volumes.isNotEmpty()) {
                                        if (wasRefreshing) toast(reason ?: context.getString(mangaR.string.mangax_loading_error))
                                    } else {
                                        processChapterErrorResult(reason)
                                    }
                                    return@launch
                                }
                                // 断网时若本地已有缓存卷，自动切回离线卷列表，不让错误层遮住可读书目
                                if (volumes.isEmpty() && loadCachedInfo(silentOnEmpty = true)) {
                                    refreshCachedVolumeIds()
                                    return@launch
                                }
                                if (volumes.isNotEmpty()) {
                                    if (wasRefreshing) {
                                        toast(reason ?: context.getString(mangaR.string.mangax_loading_error))
                                    }
                                    return@launch
                                }
                                if (wasRefreshing) processChapterErrorResult(reason)
                                kotlinx.coroutines.delay(300L)
                                if (volumes.isEmpty()) processChapterErrorResult(reason)
                            }
                        }.doOnSuccess {
                            isRefreshing = false
                            showChapterPage(intent.novelChapter, intent.invalidResp)
                            refreshCachedVolumeIds()
                        }

                is BookIntent.AddNovelToBookshelf ->
                    intent.mViewState
                        .doOnError { _, _ ->
                            toast(context.getString(mangaR.string.mangax_unknow_error))
                        }.doOnSuccess {
                            if (intent.isCollect == 1) {
                                toast(context.getString(R.string.book_add_success))
                                actionState = actionState.copy(isCollected = true)
                            } else {
                                toast(context.getString(R.string.book_remove_success))
                                actionState = actionState.copy(isCollected = false)
                            }
                        }

                is BookIntent.GetNovelBrowserHistory ->
                    intent.mViewState
                        .doOnSuccess {
                            val browser = intent.novelBrowser ?: return@doOnSuccess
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
                            val chapterName = fixEncodingIfNeeded(browser.mBrowse?.chapterName ?: return@doOnSuccess)
                            baseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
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
        readChapter = chapter.mChapterName
    }

    // ---- 首次进入（对应 onInitData）----
    // 小说版浏览历史只在进入页面时查一次（Fragment 无 onResume 补查；漫画版才有）
    LaunchedEffect(pathword) {
        if (offlineOnly) {
            if (!loadCachedInfo(silentOnEmpty = true)) {
                processChapterErrorResult(context.getString(R.string.book_download_detail_unavailable))
            }
            return@LaunchedEffect
        }
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
            vm.input(BookIntent.GetNovelBrowserHistory(pathword))
        }
        if (vm.mNovelInfoPage == null) {
            // 详情成功后会加载目录，首次进入不再并发发出第二次目录请求。
            isRefreshing = true
            vm.input(BookIntent.GetNovelInfoPage(pathword))
            return@LaunchedEffect
        }
        // 从下载页返回时本页会重建：详情与卷列表在 ViewModel 里还有缓存，
        // 直接用缓存重绘，不再发请求（否则会闪一次加载，卷列表也回到初始态）
        // showNovelInfoPage() 读的是本页的 novelInfoPage 状态，所以先把缓存赋回去再重绘
        vm.mNovelInfoPage?.let {
            novelInfoPage = it
            showNovelInfoPage()
        }
        val cachedChapter = vm.mNovelChapterResp
        if (cachedChapter != null) {
            showChapterPage(cachedChapter, null)
        } else {
            vm.input(BookIntent.GetNovelChapter(pathword))
        }
    }

    MangaXTheme {
        NovelInfoScreen(
            title = title,
            isRefreshing = isRefreshing,
            isError = isError,
            errorText = errorText,
            coverState = coverState,
            metaState = metaState,
            actionState = actionState,
            descState = descState,
            fontScale = detailFontScale,
            chapterTabLabels = chapterTabLabels,
            chapterTabSelected = chapterTabSelected,
            volumes = volumeItems,
            readChapter = readChapter,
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
            onVolumeClick = { volume ->
                // 卷内章节索引从 0 开始：传 volume.index 会变成「第 n 卷打开第 n 章」
                openReader(volume, 0)
            },
        )
    }
}
