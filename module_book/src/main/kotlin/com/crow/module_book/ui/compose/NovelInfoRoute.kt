@file:Suppress("FunctionName", "NonAsciiCharacters")

package com.crow.module_book.ui.compose

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.R as mangaR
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
import com.crow.module_book.model.BookEventTags.LOGIN_CHAPTER_HAS_BEEN_SETED
import com.crow.module_book.model.BookEventTags.HIDDEN_CHANED
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.novel_catelogue.Volume
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import org.koin.androidx.compose.koinViewModel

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
    onCoverPreview: (imageUrl: String, name: String) -> Unit,
    onBack: () -> Unit,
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
    var readChapter by remember { mutableStateOf<String?>(null) }
    var chapterTabLabels by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var chapterTabSelected by remember { mutableStateOf(0) }

    // 非 Compose 状态：普通 remember 字段
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var isTabAlreadyAdded by rememberSaveable { mutableStateOf(false) }
    var novelInfoPage by remember { mutableStateOf<NovelInfoResp?>(null) }
    var volumes by remember { mutableStateOf<List<NovelChapterResult>>(emptyList()) }
    val baseEvent = remember { BaseEvent.getSIngleInstance() }

    // 配置读取只在进入页面时取一次：Fragment 版同样是进页面时生效
    val chineseConvert = remember { mChineseConvert }
    val detailFontScale = remember {
        MangaXPreferencesConfig.mFontScaleDetail.coerceIn(MangaXUiScale.MIN, MangaXUiScale.MAX)
    }
    val volumeJson = remember {
        kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    // ---- 渲染函数（Fragment 版私有方法等价；先声明后使用）----

    fun processChapterErrorResult(reason: String?) {
        if (!reason.isNullOrBlank()) errorText = reason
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

    fun showNovelInfoPage() {
        val novelInfo = novelInfoPage?.mNovel ?: return
        // 访问详情时也补齐旧下载的作品信息，不重新下载卷正文。
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            NovelDownloadStore.writeBookInfo(appContext, pathword, novelInfo.mName, novelInfo.mCover)
        }
        vm.findReadedBookChapterOnDB(novelInfo.mUuid.orEmpty(), BookType.NOVEL)
        val cover = getImageUrlByProxy(novelInfo.mCover)
        coverState = BookCoverState(cover = cover)
        val status = when (novelInfo.mStatus.mValue) {
            Status.LOADING, Status.FINISH -> context.getString(R.string.BookComicStatus, novelInfo.mStatus.mDisplay)
            else -> ". . ."
        }
        if (chineseConvert) {
            // 简繁转换时 chapter/status/title/desc/themes 必须同批转换，拆开写会出现部分文案未转
            scope.launch {
                metaState = metaState.copy(
                    author = context.getString(R.string.book_author, novelInfo.mAuthor.joinToString { it.mName }),
                    hot = context.getString(R.string.book_hot, formatHotValue(novelInfo.mPopular)),
                    update = context.getString(R.string.book_update, novelInfo.mDatetimeUpdated),
                    chapter = MangaXChineseConverter.convert(context.getString(R.string.book_new_chapter, novelInfo.mLastChapter.mName)),
                    status = MangaXChineseConverter.convert(status),
                )
                title = MangaXChineseConverter.convert(novelInfo.mName)
                descState = BookDescState(
                    desc = MangaXChineseConverter.convert(novelInfo.mBrief.removeWhiteSpace()),
                    themes = novelInfo.mTheme.map { MangaXChineseConverter.convert(it.mName) },
                )
            }
        } else {
            metaState = metaState.copy(
                author = context.getString(R.string.book_author, novelInfo.mAuthor.joinToString { it.mName }),
                hot = context.getString(R.string.book_hot, formatHotValue(novelInfo.mPopular)),
                update = context.getString(R.string.book_update, novelInfo.mDatetimeUpdated),
                chapter = context.getString(R.string.book_new_chapter, novelInfo.mLastChapter.mName),
                status = status,
            )
            title = novelInfo.mName
            descState = BookDescState(
                desc = novelInfo.mBrief.removeWhiteSpace(),
                themes = novelInfo.mTheme.map { it.mName },
            )
        }
    }

    fun addBookChapterSlector(total: Int?, isChangeGroup: Boolean?) {
        // 切分组时重置已加标记与标签（小说无分组，isChangeGroup 恒 null，逻辑保留以对齐基类变体）
        if (isChangeGroup == true) {
            isTabAlreadyAdded = false
            chapterTabLabels = emptyList()
        }
        // 分段个数向上取整；total 为 null 时隐藏分段选择器（Fragment 版 animateFadeOutGone 在 Route 省略）
        val tabItemCount = ((total?.plus(99)) ?: return) / 100
        if (!isTabAlreadyAdded) {
            if (tabItemCount > 1) {
                chapterTabLabels = List(tabItemCount) { index ->
                    if (index == 0) "1-100" else "${index * 100 + 1}-${index * 100 + 100}"
                }
                chapterTabSelected = 0
            }
            isTabAlreadyAdded = true
        }
    }

    fun showChapterPage(chapterResp: NovelChapterResp?, invalidResp: String?) {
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

    // ---- 交互回调 ----

    fun onRefresh() {
        isRefreshing = true
        if (novelInfoPage == null) vm.input(BookIntent.GetNovelInfoPage(pathword))
        vm.input(BookIntent.GetNovelChapter(pathword))
    }

    fun onRetry() {
        isError = false
        isRefreshing = true
        onRefresh()
    }

    fun onCoverClick() {
        val novelInfo = novelInfoPage?.mNovel ?: return
        // 预览页按「原图」开关自行处理代理/原图 URL：这里必须传原始地址，
        // 传已代理过的 URL 会让预览侧 getOriginalCover 二次替换失效（Fragment 版 :412 同样传原始值）
        onCoverPreview(novelInfo.mCover, novelInfo.mName)
    }

    fun onCollectClick() {
        if (novelInfoPage == null) return
        if (MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.book_add_invalid))
            return
        }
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
     */
    fun downloadCurrentVolume() {
        val volumeId = volumes.firstOrNull()?.id.orEmpty()
        if (volumeId.isBlank()) {
            toast(context.getString(mangaR.string.mangax_loading_error_need_refresh))
            return
        }

        if (NovelDownloadStore.isDownloaded(context, pathword, volumeId)) {
            // 已缓存时再点视为删除，避免重复下载占空间。
            NovelDownloadStore.delete(context, pathword, volumeId)
            toast(context.getString(R.string.book_download_removed))
            return
        }

        toast(context.getString(R.string.book_download_started))
        scope.launch {
            val catalogue = runCatching { vm.getCatalogueOnce(pathword, volumeId).toDataNullable() }.getOrNull()
            val volume = catalogue?.mResults?.volume
            val address = volume?.txtAddr.orEmpty()
            if (volume == null || address.isBlank()) {
                toast(context.getString(mangaR.string.mangax_loading_error))
                return@launch
            }
            // 正文在 CDN 上，用与阅读器相同的取文本通道，编码回退逻辑一致。
            val (text, reason) = withContext(Dispatchers.IO) {
                ComicDownloader(context.applicationContext).fetchTextResult(address)
            }
            if (text.isNullOrEmpty()) {
                toast(context.getString(mangaR.string.mangax_loading_error))
                return@launch
            }
            val book = novelInfoPage?.mNovel
            val saved = withContext(Dispatchers.IO) {
                if (book != null) NovelDownloadStore.writeBookInfo(context.applicationContext, pathword, book.mName, book.mCover)
                NovelDownloadStore.save(
                    context = context.applicationContext,
                    pathword = pathword,
                    volumeId = volumeId,
                    text = text,
                    meta = volumeJson.encodeToString(Volume.serializer(), volume)
                )
            }
            toast(context.getString(if (saved) R.string.book_download_success else mangaR.string.mangax_unknow_error))
        }
    }

    /**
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
                mBookUuid = bookUuid,
                mBookName = novel.mName,
                mChapterType = BookType.NOVEL,
                mChapterName = chapter.name,
                mChapterCurrentUuid = chapter.id.orEmpty(),
                // 卷列表里的 next/prev 是相邻卷 id；首卷/末卷是空串，落库按 null 存
                mChapterNextUuid = chapter.next.takeIf { it.isNotBlank() },
                mChapterPrevUuid = chapter.prev.takeIf { it.isNotBlank() },
            )
        )
    }

    /**
     * 打开阅读器。
     *
     * 打开前先把「读到哪一章」写进本机章表：小说阅读器不发 UPDATE_CHAPTER 事件
     * （只有漫画阅读器发），而历史页的小说 Tab 读的正是这张表，不登记的话本地段永远是空的。
     */
    fun openReader(chapter: NovelChapterResult, chapterIndex: Int) {
        recordReadingProgress(chapter)
        context.startActivity(
            Intent(context, NovelReaderActivity::class.java).apply {
                putExtra(NovelReaderActivity.EXTRA_PATH_WORD, pathword)
                putExtra(NovelReaderActivity.EXTRA_BOOK_NAME, novelInfoPage?.mNovel?.mName.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, chapter.id.orEmpty())
                putExtra(NovelReaderActivity.EXTRA_CHAPTER_INDEX, chapterIndex)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    /** 从第一卷第一章开始阅读。章节列表就是卷列表，每项自带卷 id；阅读器再用该 id 去取本卷正文。 */
    fun startReading() {
        val volume = volumes.firstOrNull()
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
        FlowBus.with<MangaXChapterEntity>(MangaXEvent.UPDATE_CHAPTER)
            .register(scope) { vm.updateBookChapterOnDB(it) }
        onDispose { }
    }

    // 离开页面清掉服务端历史置的标记（对应 Fragment onStop）
    DisposableEffect(Unit) {
        onDispose { baseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED) }
    }

    // ---- 意图输出分发（对应 initObserver 的 onOutput）----
    LaunchedEffect(vm) {
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetNovelInfoPage -> intent.mViewState
                    // 详情失败：Fragment 版只 toast，不盖错误层（用户仍能看到章节失败提示）
                    .doOnError { _, _ -> toast(context.getString(mangaR.string.mangax_loading_error)) }
                    .doOnSuccess {
                        novelInfoPage = intent.novelInfo
                        showNovelInfoPage()
                        // 详情成功后链发章节请求（原 doOnBookPageIntent 语义）
                        vm.input(BookIntent.GetNovelChapter(intent.pathword))
                    }

                is BookIntent.GetNovelChapter -> intent.mViewState
                    .doOnError { _, _ ->
                        // Fragment 版：finishRefreshAnimation 先跑；刷新中先盖一次错误层，
                        // 收起动画结束后（300ms）再无条件置一次，保证刷新收起后错误层可见
                        val wasRefreshing = isRefreshing
                        isRefreshing = false
                        val reason = intent.invalidResp
                        if (wasRefreshing) processChapterErrorResult(reason)
                        scope.launch {
                            kotlinx.coroutines.delay(300L)
                            processChapterErrorResult(reason)
                        }
                    }
                    .doOnSuccess {
                        isRefreshing = false
                        showChapterPage(intent.novelChapter, intent.invalidResp)
                    }

                is BookIntent.AddNovelToBookshelf -> intent.mViewState
                    .doOnLoading { isRefreshing = true }
                    .doOnError { _, _ ->
                        isRefreshing = false
                        toast(context.getString(mangaR.string.mangax_unknow_error))
                    }
                    .doOnSuccess {
                        isRefreshing = false
                        if (intent.isCollect == 1) {
                            toast(context.getString(R.string.book_add_success))
                            actionState = actionState.copy(isCollected = true)
                        } else {
                            toast(context.getString(R.string.book_remove_success))
                            actionState = actionState.copy(isCollected = false)
                        }
                    }

                is BookIntent.GetNovelBrowserHistory -> intent.mViewState
                    .doOnSuccess {
                        val browser = intent.novelBrowser ?: return@doOnSuccess
                        // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏。
                        actionState = if (browser.mCollect == null || browser.mCollect <= 0) {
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

    // 本地进度：mChapterEntity 非 null 时无条件覆盖按钮态 readChapter。
    // 列表高亮仍尊重「已经设置过」标记与隐藏标记（与 Fragment initObserver 逻辑一致）。
    val chapterEntity by vm.mChapterEntity.collectAsState()
    LaunchedEffect(chapterEntity) {
        val chapter = chapterEntity ?: return@LaunchedEffect
        val fixed = fixEncodingIfNeeded(chapter.mChapterName)
        actionState = actionState.copy(readChapter = fixed)
        if (baseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) == null &&
            baseEvent.getBoolean(HIDDEN_CHANED) != true
        ) {
            readChapter = chapter.mChapterName
        }
    }

    // ---- 首次进入（对应 onInitData）----
    // 小说版浏览历史只在进入页面时查一次（Fragment 无 onResume 补查；漫画版才有）
    LaunchedEffect(pathword) {
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
            vm.input(BookIntent.GetNovelBrowserHistory(pathword))
        }
        if (vm.mNovelInfoPage == null) vm.input(BookIntent.GetNovelInfoPage(pathword))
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
            listState = listState,
            onBack = onBack,
            onRefresh = { onRefresh() },
            onRetry = { onRetry() },
            onCoverClick = { onCoverClick() },
            onCollect = { onCollectClick() },
            onDownload = { onDownloadClick() },
            onComment = { onCommentClick() },
            onReadNow = { onReadNowClick() },
            onChapterTabSelect = { onChapterTabSelected(it) },
            onVolumeClick = { volume -> openReader(volume, volume.index) },
        )
    }
}
