@file:Suppress("FunctionName", "NonAsciiCharacters")

package com.crow.module_book.ui.compose

import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.removeWhiteSpace
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.BaseViewModelStore
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.ChapterUpdateIndex
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.DetailKind
import com.crow.mangax.ui.compose.ProvideDetailTextScale
import com.crow.mangax.ui.compose.rememberDetailDisplayState
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_book.R
import com.crow.module_book.model.BookEventTags.LOGIN_CHAPTER_HAS_BEEN_SETED
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.intent.BookIntent
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.model.resp.comic_info.ComicInfoResult
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.model.resp.comic_info.Status
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.crow.module_book.ui.viewmodel.DetailFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as UiR
import com.crow.mangax.R as mangaR

/**
 * 漫画详情页的 Compose Route：持有全部页面状态，把 ComicInfoFragment + BookInfoFragment
 * 的页面逻辑原样搬过来，渲染交给 [ComicInfoScreen]。
 *
 * 「阅读器已设置过章节」标记在 [BookEventTags]：阅读器错误分支置位、详情页离开时移除，
 * View 侧 Fragment 与本 Route 共用同一常量，避免两套壳各存一份字面量。
 *
 * 评论弹层用独立的 BookViewModel 实例（key 区分）：与详情页共用时两条 output 流会互串结果。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicInfoRoute(
    pathword: String,
    name: String,
    offlineOnly: Boolean = false,
    onNavigateDownload: (download: Download, bookUuid: String, bookName: String, pathword: String) -> Unit,
    onCoverPreview: (imageUrl: String, name: String) -> Unit,
    onBack: () -> Unit,
    /** 点详情页 tag：把标签名与对应 pathword 交给宿主跳分类页 */
    onTagClick: (name: String, pathword: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val activity = context as? AppCompatActivity
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()
    val globalVm: MangaXViewModel = koinViewModel(viewModelStoreOwner = BaseViewModelStore)
    val account by globalVm.mAccount.collectAsStateWithLifecycle()
    val accountName = account?.mUsername.orEmpty()
    val accountRevision = rememberShelfAccountRevision()
    val shelfUndo = remember(pathword, accountName, accountRevision) { ShelfUndoController(accountName) }
    // 评论弹层用独立的 ViewModel 实例：与详情页那份共用时，两条 output 流会互相收到对方的意图结果
    val commentVm: BookViewModel = koinViewModel(key = "comic-comment")

    // ---- 评论弹层状态（对应旧 BookInfoCommentBottomFragment 的字段）----
    var isCommentOpen by remember { mutableStateOf(false) }
    var commentTotal by remember { mutableStateOf(0) }
    var commentRefreshing by remember { mutableStateOf(true) }
    var commentInput by remember { mutableStateOf("") }
    var commentSubmitEnabled by remember { mutableStateOf(true) }

    // ---- 页面状态（与 Fragment 版字段一一对应）----
    var title by remember { mutableStateOf(name) }
    var isRefreshing by remember { mutableStateOf(false) }
    var chapterRefreshPending by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    var coverState by remember { mutableStateOf(BookCoverState()) }
    var metaState by remember { mutableStateOf(BookMetaState()) }
    // showComment 只对漫画页开：小说页没有评论入口（服务端已关闭），BookActionRow 据此决定画不画评论按钮
    var actionState by remember { mutableStateOf(BookActionState(showComment = true)) }
    var descState by remember { mutableStateOf(BookDescState()) }
    var usingLocalCatalog by remember(pathword) { mutableStateOf(offlineOnly) }
    var chapterItems by remember { mutableStateOf<List<ComicChapterResult>>(emptyList()) }
    // 从阅读器返回本页会重建：用 rememberSaveable 记住正在读的那一卷/话，否则没有高亮
    var readChapter by rememberSaveable { mutableStateOf<String?>(null) }
    // 标签文案与 path 也要跨返回保存：否则重建后 labels 为空，标签行整行不渲染，
    // 而恢复出来的选中下标就成了孤儿（表现为「返回后标签消失」）
    var moreTabLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    // 一级标签与分段都要跨返回保存：从下载页回来时列表仍是当时那个分组的数据，
    // 标签若回到 0 就会出现「内容是单行本、高亮在默认」的错位
    var moreTabSelected by rememberSaveable { mutableStateOf(0) }
    var selectedGroupPath by rememberSaveable { mutableStateOf<String?>(null) }
    val locationAccount = MangaXPreferencesConfig.mCopyName
    val locationOwner =
        remember(pathword, locationAccount, accountRevision) {
            "$pathword\u0000$locationAccount\u0000$accountRevision"
        }
    // 供异步回调核对当前归属，切换后旧结果不得回写页面状态
    val currentLocationOwner = rememberUpdatedState(locationOwner)
    var savedLocationOwner by rememberSaveable { mutableStateOf(locationOwner) }
    var restoringPage by remember { mutableStateOf<Int?>(null) }
    var awaitingLocation by remember { mutableStateOf(true) }
    var pageSlideRevision by remember { mutableStateOf(0) }
    var pendingTabChange by remember { mutableStateOf(false) }
    var displayedGroup by remember { mutableStateOf<String?>(null) }
    var displayedPage by remember { mutableStateOf(0) }
    var labelGeneration by remember { mutableStateOf(0) }
    var chapterTabLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    var chapterTabSelected by rememberSaveable { mutableStateOf(0) }
    var cachedChapterIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cachedChapterResumeRevision by remember { mutableStateOf(0) }
    // 排序与布局偏好由共享显示状态统一持久化，页面只观察当前值并在切换时更新对应项
    val displayState = rememberDetailDisplayState(DetailKind.COMIC)
    val chapterDescending = displayState.descending
    // 来源顺序保持不变，仅按当前方向派生一次展示列表，避免重复反转
    val displayChapters =
        remember(chapterItems, chapterDescending) {
            chapterDisplayOrder(chapterItems, chapterDescending)
        }

    // 非 Compose 状态：普通 remember 字段
    val listState =
        androidx.compose.foundation.lazy
            .rememberLazyListState()
    // 这些「已填充」标记也要跨返回保存：否则重建时会把标签再填一遍，顺带把选中项重置成 0
    var isMoreTabAlreadyAdded by remember { mutableStateOf(false) }
    var isTabAlreadyAdded by remember { mutableStateOf(false) }
    var comicInfoPage by remember { mutableStateOf<ComicInfoResp?>(null) }
    // 展示顺序只派生一次：优先有效实键默认组，其次按分组键解析出的默认组，其余保持原顺序
    val orderedGroups by remember(vm) {
        derivedStateOf {
            val entries =
                comicInfoPage
                    ?.mGroups
                    .orEmpty()
                    .entries
                    .toMutableList()
            val defaultGroup = vm.defaultChapterGroup()
            val primaryIndex =
                entries
                    .indexOfFirst { it.value.mCount > 0 && it.key == defaultGroup }
                    .takeIf { it >= 0 }
                    ?: entries.indexOfFirst {
                        it.value.mCount > 0 && chapterGroupKey(it) == defaultGroup
                    }
            if (primaryIndex > 0) {
                val primary = entries.removeAt(primaryIndex)
                entries.add(0, primary)
            }
            entries
        }
    }
    var moreTabGroupKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    val baseEvent = remember { BaseEvent.getSIngleInstance() }

    // 配置读取只在进入页面时取一次：Fragment 版同样是进页面时生效
    val chineseConvert = remember { mChineseConvert }
    val bookInfoJson =
        remember {
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        }

    // ---- 渲染函数（Fragment 版私有方法等价；先声明后使用，Compose 内的 LaunchedEffect 会引用它们）----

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

    // 分组标签填充必须先于 showComicInfoPage 声明：Kotlin 局部函数不能前向引用
    fun resolveLocation(): ChapterLocation =
        restoreChapterLocation(
            orderedGroups.map {
                chapterGroupKey(it) to it.value.mCount
            },
            selectedGroupPath,
            chapterTabSelected,
        )

    fun addBookMoreSelector() {
        // 只在第一次填充：后续切分组时标签保留已添加的
        if (comicInfoPage?.mGroups == null || isMoreTabAlreadyAdded) return
        val ordered = orderedGroups
        moreTabGroupKeys = ordered.map(::chapterGroupKey)
        moreTabLabels = ordered.map { it.value.mName }
        moreTabSelected = 0
        isMoreTabAlreadyAdded = true
        val generation = ++labelGeneration
        // 分组名可能是繁体：原 tryConvert 是 LifecycleScope 扩展 Route 用不了，直接一次批量转
        if (chineseConvert) {
            scope.launch {
                val labels = ordered.map { MangaXChineseConverter.convert(it.value.mName) }
                if (generation == labelGeneration) {
                    moreTabLabels = labels
                }
            }
        }
    }

    fun showComicInfoPage() {
        val comicInfo = comicInfoPage?.mComic ?: return
        vm.observeReadingChapter(comicInfo.mUuid.orEmpty(), BookType.COMIC)
        coverState = BookCoverState(cover = getImageUrlByProxy(comicInfo.mCover))
        // 状态文案先取好，简繁分支里都用到
        val status =
            when (comicInfo.mStatus.mValue) {
                Status.LOADING, Status.FINISH -> context.getString(R.string.BookComicStatus, comicInfo.mStatus.mDisplay)
                else -> ". . ."
            }
        if (chineseConvert) {
            // 简繁转换时 chapter/status/title/desc/themes 必须同批转换，拆开写会出现部分文案未转
            scope.launch {
                metaState =
                    metaState.copy(
                        authors =
                            normalizeBookAuthors(
                                comicInfo.mAuthor.map {
                                    BookAuthor(it.mName, it.mPathWord)
                                },
                            ).map { it.copy(name = MangaXChineseConverter.convert(it.name)) },
                        hot = context.getString(R.string.book_hot, formatHotValue(comicInfo.mPopular)),
                        update = context.getString(R.string.book_update, comicInfo.mDatetimeUpdated),
                        chapter =
                            MangaXChineseConverter.convert(
                                context.getString(R.string.book_new_chapter, comicInfo.mLastChapter.mName),
                            ),
                        status = MangaXChineseConverter.convert(status),
                    )
                title = MangaXChineseConverter.convert(comicInfo.mName)
                descState =
                    BookDescState(
                        desc = MangaXChineseConverter.convert(comicInfo.mBrief.removeWhiteSpace()),
                        themes = comicInfo.mTheme.map { MangaXChineseConverter.convert(it.mName) },
                    )
            }
        } else {
            metaState =
                metaState.copy(
                    authors = normalizeBookAuthors(comicInfo.mAuthor.map { BookAuthor(it.mName, it.mPathWord) }),
                    hot = context.getString(R.string.book_hot, formatHotValue(comicInfo.mPopular)),
                    update = context.getString(R.string.book_update, comicInfo.mDatetimeUpdated),
                    chapter = context.getString(R.string.book_new_chapter, comicInfo.mLastChapter.mName),
                    status = status,
                )
            title = comicInfo.mName
            descState =
                BookDescState(
                    desc = comicInfo.mBrief.removeWhiteSpace(),
                    themes = comicInfo.mTheme.map { it.mName },
                )
        }
        if (usingLocalCatalog) {
            moreTabLabels = emptyList()
            chapterTabLabels = emptyList()
            isMoreTabAlreadyAdded = false
            isTabAlreadyAdded = false
        } else {
            addBookMoreSelector()
        }
    }

    fun addBookChapterSlector(
        total: Int?,
        isChangeGroup: Boolean?,
    ) {
        // 切分组时重置已加标记与标签
        if (isChangeGroup == true) {
            isTabAlreadyAdded = false
            chapterTabLabels = emptyList()
        }
        // 分段个数向上取整；total 为 null 时隐藏分段选择器
        val tabItemCount = chapterPageCount(total ?: return)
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

    fun restoreDisplayedSelection(force: Boolean = false) {
        if (!pendingTabChange && !force) return
        selectedGroupPath = displayedGroup
        moreTabSelected = moreTabGroupKeys.indexOf(displayedGroup).coerceAtLeast(0)
        chapterTabSelected = displayedPage
        pendingTabChange = false
    }

    fun showChapterPage(
        chapterResp: ComicChapterResp?,
        invalidResp: String?,
        isChangeGroup: Boolean?,
    ) {
        if (chapterResp != null && usingLocalCatalog) {
            usingLocalCatalog = false
            addBookMoreSelector()
        }
        if (chapterResp == null) {
            awaitingLocation = false
            restoringPage = null
            restoreDisplayedSelection(force = chapterItems.isNotEmpty())
            if (chapterItems.isEmpty()) {
                isRefreshing = false
                processChapterFailureResult(invalidResp)
            } else {
                isRefreshing = false
                toast(invalidResp ?: context.getString(mangaR.string.mangax_unknow_error))
            }
            return
        }
        val requestedPage = restoringPage
        val pageCount = chapterPageCount(chapterResp.mTotal)
        if (requestedPage != null &&
            needsFirstChapterPage(requestedPage, chapterResp.mTotal, chapterResp.mList.isEmpty())
        ) {
            // 目录缩短后先请求首段，成功后再切换分段与滚动；失败时保留当前可见目录及位置。
            restoringPage = 0
            pendingTabChange = true
            vm.input(
                BookIntent.GetComicChapter(
                    pathword,
                    selectedGroupPath?.takeIf { it.isNotBlank() } ?: "default",
                    0,
                ),
            )
            return
        }
        if (requestedPage != null && chapterResp.mList.isEmpty()) {
            listState.requestScrollToItem(0)
        }
        isRefreshing = false
        isError = false
        addBookChapterSlector(chapterResp.mTotal, isChangeGroup)
        restoringPage?.let {
            chapterTabSelected = it.takeIf { page -> page in 0 until pageCount } ?: 0
            restoringPage = null
        }
        awaitingLocation = false
        if (pendingTabChange) {
            pageSlideRevision =
                detailPageRevisionAfterCommit(
                    pageSlideRevision,
                    displayedGroup?.let { DetailChapterPageKey(it, moreTabGroupKeys.indexOf(it).coerceAtLeast(0), displayedPage) },
                    selectedGroupPath?.let { DetailChapterPageKey(it, moreTabSelected, chapterTabSelected) },
                    success = true,
                    requested = true,
                )
            pendingTabChange = false
        }
        displayedGroup = selectedGroupPath
        displayedPage = chapterTabSelected
        // 保留章节来源顺序，展示方向由页面派生状态统一处理，避免多次反转
        chapterItems = chapterResp.mList
        // 仅主分组真实目录写入共享索引，并按作品身份与默认组过滤章节
        if (moreTabSelected == 0) {
            val currentComicId = comicInfoPage?.mComic?.mUuid?.takeIf { it.isNotBlank() }
            // 标签已按展示顺序保存有效组键，优先取组路径词比对，缺失时回退有效键或默认组。
            val defaultGroupKey = moreTabGroupKeys.firstOrNull()?.takeIf { it.isNotBlank() }
            val defaultGroup =
                defaultGroupKey
                    ?.let { comicInfoPage?.mGroups?.get(it)?.mPathWord }
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultGroupKey
                    ?: "default"
            ChapterUpdateIndex.record(
                isComic = true,
                pathword = pathword,
                offset = chapterResp.mOffset,
                total = chapterResp.mTotal,
                items = chapterResp.mList,
            ) { chapter ->
                val comicPathWord = chapter.comicPathWord.orEmpty().ifBlank { null }
                val comicId = chapter.comicId.orEmpty().ifBlank { null }
                val pathWordMatches = comicPathWord == pathword
                val comicIdMatches = comicId != null && comicId == currentComicId
                val conflict =
                    (comicPathWord != null && !pathWordMatches) ||
                        (comicId != null && currentComicId != null && !comicIdMatches)
                val groupPathWord = chapter.groupPathWord.orEmpty().ifBlank { "default" }
                val matched = pathWordMatches || comicIdMatches
                if (matched && !conflict && groupPathWord == defaultGroup) chapter.name else null
            }
        }
    }

    fun shelfKey(): ShelfKey? =
        comicInfoPage
            ?.mComic
            ?.takeIf { !offlineOnly && it.mPathWord == pathword }
            ?.mUuid
            ?.takeIf {
                it.isNotBlank() && accountName.isNotBlank() && accountName == MangaXPreferencesConfig.mCopyName &&
                    accountRevision == MangaXPreferencesConfig.copyNameRevision()
            }?.let { ShelfKey(accountName, it, accountRevision) }

    fun submitShelf(request: ShelfMutation) {
        vm.input(BookIntent.AddComicToBookshelf(request.key.book, if (request.collect) 1 else 0, requestId = request.id))
    }

    fun syncShelf() {
        if (shelfUndo.beginSync()) vm.input(BookIntent.GetComicBrowserHistory(pathword, shelfRevision = shelfUndo.historyRevision))
    }

    // ---- 交互回调 ----

    fun resetChapterTabs() {
        labelGeneration++
        isMoreTabAlreadyAdded = false
        isTabAlreadyAdded = false
        moreTabSelected = 0
        chapterTabSelected = 0
        moreTabLabels = emptyList()
        chapterTabLabels = emptyList()
        moreTabGroupKeys = emptyList()
    }

    fun loadRestoredChapter() {
        val location = resolveLocation()
        if (selectedGroupPath != null &&
            (location.group != selectedGroupPath || location.page != chapterTabSelected)
        ) {
            listState.requestScrollToItem(0)
        }
        resetChapterTabs()
        showComicInfoPage()
        moreTabSelected = location.groupIndex
        selectedGroupPath = location.group
        chapterTabSelected = location.page
        restoringPage = location.page
        val cached = vm.cachedChapter(pathword, location.group, location.page)
        if (cached != null) {
            showChapterPage(cached, null, false)
        } else {
            // 保留列表的恢复位置，目录到达后再挂载列表。
            awaitingLocation = true
            isRefreshing = true
            vm.input(BookIntent.GetComicChapter(pathword, location.group, location.page))
        }
    }

    fun onRefresh() {
        if (isRefreshing) return
        // 刷新以当前展示的目录为准，取消尚未完成的切页。
        restoreDisplayedSelection()
        // 离线入口同样允许下拉刷新尝试联网拉取最新详情与目录；失败再回到本地缓存
        isError = false
        isRefreshing = true
        chapterRefreshPending = true
        vm.cancelChapterRequest()
        if (shelfKey() != null) {
            if (shelfUndo.needsSync) {
                syncShelf()
            } else {
                vm.input(BookIntent.GetComicBrowserHistory(pathword, shelfRevision = shelfUndo.historyRevision))
            }
        }
        vm.input(BookIntent.GetComicInfoPage(pathword))
    }

    fun onCoverClick() {
        val comicInfo = comicInfoPage?.mComic ?: return
        // 预览页按「原图」开关自行处理代理/原图 URL：这里必须传原始地址，
        // 传已代理过的 URL 会让预览侧 getOriginalCover 二次替换失效（Fragment 版 :497 同样传原始值）
        onCoverPreview(comicInfo.mCover, comicInfo.mName)
    }

    fun onCollectClick() {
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

    /** 评论对象的 uuid：详情回来之前 vm.mUuid 还是空的，退回已加载的详情实体 */
    fun commentUuid(): String? = vm.mUuid ?: comicInfoPage?.mComic?.mUuid

    /** 发送评论：校验规则与旧弹层一致（未登录 / 空内容 / 超过 200 字） */
    fun submitComment() {
        val uuid = commentUuid() ?: return
        val text = commentInput
        when {
            MangaXPreferencesConfig.mCopyToken.isEmpty() ->
                toast(context.getString(mangaR.string.mangax_token_error_relogin))
            text.isBlank() -> toast(context.getString(R.string.book_comment_edit_not_empty))
            text.length > 200 -> toast(context.getString(R.string.book_comment_edit_length_invalid))
            else -> commentVm.input(BookIntent.SubmitComicTotalComment(uuid, text))
        }
    }

    fun onCommentClick() {
        val uuid = commentUuid()
        if (uuid.isNullOrEmpty()) {
            toast(context.getString(mangaR.string.mangax_loading_error))
            return
        }
        isCommentOpen = true
        // 分页流已就绪时直接复用，不重复置亮刷新状态，避免再次打开弹层时刷新圈常驻
        if (commentVm.mComicCommentFlowPage == null) {
            commentRefreshing = true
            commentVm.input(BookIntent.GetComicTotalComment(uuid))
        } else {
            commentRefreshing = false
        }
    }

    /** 下拉刷新：先丢掉旧的 Pager 再重发，等价旧实现 refreshComments() */
    fun refreshComments() {
        val uuid = commentUuid() ?: return
        commentRefreshing = true
        commentVm.mComicCommentFlowPage = null
        commentVm.input(BookIntent.GetComicTotalComment(uuid))
    }

    /** 阅读跳转：Bundle 与转场逐行对齐 Fragment 版 startComicActivity（须在调用者之前声明：局部函数不能前向引用） */
    fun startComicActivity(
        chapterName: String,
        comicPathWord: String,
        comicUuid: String,
        chapterUuid: String,
        prev: String?,
        next: String?,
    ) {
        context.startActivity<ComicActivity> {
            putExtra(
                ComicActivity.INFO,
                toJson(
                    ComicActivityInfo(
                        mTitle = title.ifBlank { name },
                        mSubTitle = chapterName,
                        mPathword = comicPathWord,
                        mComicUuid = comicUuid,
                        offlineOnly = usingLocalCatalog,
                        mChapterCurrentUuid = chapterUuid,
                        mChapterNextUuid = next.orEmpty(),
                        mChapterPrevUuid = prev.orEmpty(),
                    ),
                ),
            )
        }
        // SDK 34+ 用新转场 API，旧版本用 overridePendingTransition（Fragment 版同款判断）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity?.overrideActivityTransition(
                AppCompatActivity.OVERRIDE_TRANSITION_CLOSE,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )
        } else {
            @Suppress("DEPRECATION")
            activity?.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        // 登录态下阅读器返回时直接高亮刚点的那一话
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
            readChapter = chapterName
        }
        baseEvent.setBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED, true)
    }

    fun onReadNowClick() {
        if (chapterItems.isEmpty() || comicInfoPage == null) return
        val chapter =
            vm.mChapterEntity.value?.takeIf {
                it.mAccount == MangaXPreferencesConfig.mCopyName && it.mBookUuid == comicInfoPage?.mComic?.mUuid
            }
        if (usingLocalCatalog) {
            val item = chapterItems.firstOrNull { it.uuid == chapter?.mChapterCurrentUuid } ?: chapterItems.first()
            startComicActivity(item.name, item.comicPathWord, item.comicId.orEmpty(), item.uuid.orEmpty(), item.prev, item.next)
            return
        }
        if (chapter == null) {
            val comic = chapterItems.first()
            val browser = vm.mComicBrowser
            if (browser == null) {
                startComicActivity(
                    comic.name.orEmpty(),
                    comic.comicPathWord.orEmpty(),
                    comic.comicId.orEmpty(),
                    comic.uuid.orEmpty(),
                    comic.prev,
                    comic.next,
                )
            } else {
                startComicActivity(
                    browser.chapterName.orEmpty(),
                    browser.pathWord.orEmpty(),
                    browser.comicId.orEmpty(),
                    browser.chapterId.orEmpty(),
                    null,
                    null,
                )
            }
        } else {
            val pathwordOfComic = comicInfoPage?.mComic?.mPathWord ?: return
            startComicActivity(
                chapter.mChapterName,
                pathwordOfComic,
                chapter.mBookUuid,
                chapter.mChapterCurrentUuid,
                chapter.mChapterPrevUuid,
                chapter.mChapterNextUuid,
            )
        }
    }

    fun onDownloadClick() {
        // 下载页自取分页数据，这里只交作品身份 + 分组列表 + 分段数量
        val groups = comicInfoPage?.mGroups
        val comic = comicInfoPage?.mComic
        if (groups.isNullOrEmpty() || comic == null) {
            toast(context.getString(mangaR.string.mangax_loading_error_need_refresh))
            return
        }
        onNavigateDownload(
            Download(groups, chapterTabLabels.size),
            comic.mUuid.orEmpty(),
            comic.mName.orEmpty(),
            comic.mPathWord.orEmpty(),
        )
    }

    fun onMoreTabSelected(index: Int) {
        if (chapterRefreshPending || !isMoreTabAlreadyAdded || index == moreTabSelected) return
        val group = moreTabGroupKeys.getOrNull(index) ?: return
        restoringPage = null
        moreTabSelected = index
        selectedGroupPath = group
        chapterTabSelected = 0
        pendingTabChange = true
        val cached = vm.cachedChapter(pathword, group, 0)
        if (cached != null) {
            isRefreshing = false
            showChapterPage(cached, null, true)
        } else {
            vm.input(BookIntent.GetComicChapter(pathword, group, 0, true))
        }
    }

    fun onChapterTabSelected(index: Int) {
        if (chapterRefreshPending || !isTabAlreadyAdded || index !in chapterTabLabels.indices || index == chapterTabSelected) return
        if (pendingTabChange && selectedGroupPath != displayedGroup) return
        restoringPage = null
        chapterTabSelected = index
        pendingTabChange = true
        val group = moreTabGroupKeys.getOrNull(moreTabSelected).orEmpty()
        val cached = vm.cachedChapter(pathword, group, index)
        if (cached != null) {
            isRefreshing = false
            showChapterPage(cached, null, false)
        } else {
            vm.input(BookIntent.GetComicChapter(pathword, group, index))
        }
    }

    fun onChapterClick(chapter: ComicChapterResult) {
        startComicActivity(
            chapter.name.orEmpty(),
            chapter.comicPathWord.orEmpty(),
            chapter.comicId.orEmpty(),
            chapter.uuid.orEmpty(),
            chapter.prev,
            chapter.next,
        )
    }

    /** 离线详情：只读本地缓存，不发网络请求（Fragment 版 loadCachedInfo 逐行等价） */
    fun loadCachedInfo(failure: String? = null) {
        val requestOwner = locationOwner
        if (requestOwner != currentLocationOwner.value) return
        isRefreshing = true
        scope.launch {
            val cached =
                withContext(Dispatchers.IO) {
                    val uuid = ComicDownloadStore.bookUuidByPathWord(context, pathword) ?: return@withContext null
                    val downloaded =
                        ComicDownloadStore
                            .localCatalog(context, uuid, offlineOnly = true)
                            .mapIndexed { position, chapter ->
                                ComicChapterResult(
                                    comicId = uuid,
                                    comicPathWord = pathword,
                                    uuid = chapter.id,
                                    name = chapter.name,
                                    index = chapter.index ?: position,
                                    size = chapter.size,
                                    groupPathWord = chapter.group,
                                    prev = chapter.previous,
                                    next = chapter.next,
                                )
                            }
                    // comic.json 缺失、损坏、缺少 comic 或身份不符时回退到本地可确认的身份，不阻断已下载章节
                    val cachedInfo =
                        ComicDownloadStore.readInfo(context, uuid)?.let { json ->
                            runCatching { bookInfoJson.decodeFromString(ComicInfoResp.serializer(), json) }.getOrNull()
                        }
                    val info =
                        resolveOfflineComicInfo(
                            cached = cachedInfo,
                            bookUuid = uuid,
                            pathWord = pathword,
                            bookName = ComicDownloadStore.readBookName(context, uuid),
                        )
                    info to downloaded
                }
            // 归属已切换时旧缓存结果直接丢弃，避免回填到新页面
            if (requestOwner != currentLocationOwner.value) return@launch
            isRefreshing = false
            if (cached == null) {
                processChapterErrorResult(failure ?: context.getString(R.string.book_download_detail_unavailable))
                return@launch
            }
            val (info, downloaded) = cached
            if (downloaded.isEmpty()) {
                processChapterErrorResult(failure ?: context.getString(R.string.book_download_local_chapters_empty))
                return@launch
            }
            if (failure != null) toast(context.getString(UiR.string.base_ui_fallback, failure))
            isError = false
            usingLocalCatalog = true
            vm.applyCachedComicInfo(info)
            comicInfoPage = info
            // 离线目录同样保留来源顺序，展示层再按当前排序方向派生
            chapterItems = downloaded
            awaitingLocation = false
            showComicInfoPage()
        }
    }

    // ---- 副作用 ----

    // 离开页面清掉阅读器置的标记（对应 Fragment onStop）
    DisposableEffect(Unit) {
        onDispose { baseEvent.remove(LOGIN_CHAPTER_HAS_BEEN_SETED) }
    }

    // ---- 意图输出分发（对应 initObserver 的 onOutput）----
    LaunchedEffect(vm, shelfUndo) {
        vm.output { intent ->
            when (intent) {
                is BookIntent.GetComicInfoPage -> {
                    if (intent.pathword != pathword) return@output
                    intent.mViewState
                        .doOnError { _, message ->
                            chapterRefreshPending = false
                            awaitingLocation = false
                            restoringPage = null
                            // 刷新或待切分组失败时回到当前可见目录，避免旧列表被当成新选中分组。
                            restoreDisplayedSelection(
                                force = pendingTabChange || chapterItems.isNotEmpty(),
                            )
                            val reason = DetailFailure.display(message)
                            if (chapterItems.isNotEmpty()) {
                                isRefreshing = false
                                toast(reason)
                            } else {
                                loadCachedInfo(reason)
                            }
                        }.doOnSuccess {
                            val info = intent.comicInfo
                            if (info !== vm.mComicInfoPage) return@doOnSuccess
                            comicInfoPage = info
                            if (!chapterRefreshPending) {
                                loadRestoredChapter()
                            } else {
                                showComicInfoPage()
                            }
                            // 本机存在离线下载时顺便更新磁盘 comic.json，保证离线看到的封面/最新话也是最新
                            val uuid = info?.mComic?.mUuid
                            if (!uuid.isNullOrBlank()) {
                                val appContext = context.applicationContext
                                val json = bookInfoJson
                                DownloadQueue.writeMetadata(DownloadKind.COMIC, uuid) {
                                    try {
                                        if (ComicDownloadStore.downloadedCount(appContext, uuid) > 0) {
                                            ComicDownloadStore.writeInfo(
                                                appContext,
                                                uuid,
                                                json.encodeToString(ComicInfoResp.serializer(), info),
                                                createIfMissing = false,
                                            )
                                        }
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        // 详情更新失败时保留原有离线数据。
                                    }
                                }
                            }
                            // 详情成功后链发章节请求（原 doOnBookPageIntent 语义）
                            if (chapterRefreshPending) {
                                val location = resolveLocation()
                                val group = location.group.takeIf { it.isNotBlank() } ?: "default"
                                vm.input(BookIntent.GetComicChapter(intent.pathword, group, location.page))
                            }
                        }
                }

                is BookIntent.GetComicChapter -> {
                    if (!vm.isCurrentChapter(intent)) return@output
                    intent.mViewState
                        .doOnError { _, _ ->
                            val wasChapterRefresh = chapterRefreshPending
                            chapterRefreshPending = false
                            awaitingLocation = false
                            restoringPage = null
                            // 失败回退到可见目录时一并恢复选中分组与分段，保持原章节与滚动位置。
                            restoreDisplayedSelection(force = wasChapterRefresh || chapterItems.isNotEmpty())
                            // Fragment 版：finishRefreshAnimation 先跑；刷新中先盖一次错误层，
                            // 收起动画结束后（300ms）再无条件置一次，保证刷新收起后错误层可见
                            val wasRefreshing = isRefreshing
                            isRefreshing = false
                            val reason = intent.invalidResp
                            val requestOwner = locationOwner
                            if (chapterItems.isNotEmpty()) {
                                if (wasRefreshing) toast(reason ?: context.getString(mangaR.string.mangax_loading_error))
                            } else if (offlineOnly) {
                                loadCachedInfo(reason ?: context.getString(mangaR.string.mangax_loading_error))
                            } else {
                                if (wasRefreshing) processChapterErrorResult(reason)
                                scope.launch {
                                    delay(300L)
                                    if (requestOwner == currentLocationOwner.value &&
                                        !isRefreshing &&
                                        chapterItems.isEmpty()
                                    ) {
                                        processChapterErrorResult(reason)
                                    }
                                }
                            }
                        }.doOnSuccess {
                            val response = intent.comicChapter
                            if (chapterRefreshPending && response != null &&
                                needsFirstChapterPage(intent.pos, response.mTotal, response.mList.isEmpty())
                            ) {
                                val group = intent.mGroupPathword.takeIf { it.isNotBlank() } ?: "default"
                                vm.input(BookIntent.GetComicChapter(pathword, group, 0))
                                return@doOnSuccess
                            }
                            if (chapterRefreshPending && intent.comicChapter == null) {
                                restoreDisplayedSelection(force = true)
                            }
                            if (chapterRefreshPending && intent.comicChapter != null) {
                                vm.commitChapterRefresh(intent)
                                val previousGroup = selectedGroupPath
                                val previousPage = chapterTabSelected
                                val location = resolveLocation()
                                resetChapterTabs()
                                addBookMoreSelector()
                                selectedGroupPath =
                                    intent.mGroupPathword.takeIf { it.isNotBlank() } ?: "default"
                                moreTabSelected = location.groupIndex
                                chapterTabSelected = intent.pos.coerceAtLeast(0)
                                if (previousGroup != selectedGroupPath || previousPage != chapterTabSelected) {
                                    listState.requestScrollToItem(0)
                                }
                                restoringPage = chapterTabSelected
                            }
                            chapterRefreshPending = false
                            isRefreshing = false
                            showChapterPage(intent.comicChapter, intent.invalidResp, intent.isChangeGroup)
                        }
                }

                is BookIntent.AddComicToBookshelf ->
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

                is BookIntent.GetComicBrowserHistory ->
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
                                intent.comicBrowser ?: run {
                                    shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = false)
                                    return@doOnSuccess
                                }
                            shelfUndo.endSync(intent.shelfRevision, shelfKey(), success = true)
                            // collect 为 null 或 0 都表示未收藏；只有给出收藏 id 才算已收藏
                            actionState =
                                if (browser.mCollectId == null || browser.mCollectId <= 0) {
                                    actionState.copy(isCollected = false)
                                } else {
                                    actionState.copy(isCollected = true)
                                }
                            // 服务端历史只补"本地没有记录"的情况，不能盖掉本地真实进度
                            if (actionState.readChapter != null) return@doOnSuccess
                            val chapterName = fixEncodingIfNeeded(browser.mBrowse?.chapterName ?: return@doOnSuccess)
                            readChapter = chapterName
                            actionState = actionState.copy(readChapter = chapterName)
                        }

                else -> {}
            }
        }
    }

    // 评论弹层自己的意图输出：因为用的是独立 VM，必须单独订阅一份
    LaunchedEffect(commentVm) {
        commentVm.output { intent ->
            when (intent) {
                is BookIntent.GetComicTotalComment ->
                    intent.mViewState
                        .doOnError { _, _ -> commentRefreshing = false }
                        .doOnSuccess {
                            commentRefreshing = false
                            commentTotal = intent.resp?.mTotal ?: 0
                        }

                is BookIntent.SubmitComicTotalComment ->
                    intent.mViewState
                        .doOnLoading { commentSubmitEnabled = false }
                        .doOnError { _, _ ->
                            commentSubmitEnabled = true
                            commentRefreshing = false
                            toast(context.getString(mangaR.string.mangax_loading_error))
                        }.doOnSuccess {
                            commentSubmitEnabled = true
                            commentRefreshing = false
                            if (intent.resp?.mCode == 200) {
                                commentInput = ""
                                toast(context.getString(R.string.book_comment_success))
                                refreshComments()
                            } else {
                                // 服务端会返回具体原因（如字数/频率限制），优先原样提示并保留用户输入
                                toast(
                                    intent.resp?.mMessage?.takeIf { it.isNotBlank() }
                                        ?: context.getString(mangaR.string.mangax_unknow_error),
                                )
                            }
                        }

                else -> {}
            }
        }
    }

    // 本地进度：mChapterEntity 非 null 时无条件覆盖按钮态 readChapter。
    // 列表高亮仍尊重「已经设置过」标记（阅读器出错分支置位；本地进度优先后服务端历史不再置位）。
    val chapterEntity by vm.mChapterEntity.collectAsStateWithLifecycle()
    LaunchedEffect(chapterEntity, comicInfoPage?.mComic?.mUuid) {
        val chapter =
            chapterEntity?.takeIf {
                it.mAccount == MangaXPreferencesConfig.mCopyName && it.mBookUuid == comicInfoPage?.mComic?.mUuid
            } ?: return@LaunchedEffect
        val fixed = fixEncodingIfNeeded(chapter.mChapterName)
        actionState = actionState.copy(readChapter = fixed)
        if (baseEvent.getBoolean(LOGIN_CHAPTER_HAS_BEEN_SETED) != null) return@LaunchedEffect
        readChapter = fixed
    }

    val catalogUuid =
        comicInfoPage
            ?.mComic
            ?.takeIf { it.mPathWord == pathword }
            ?.mUuid
            ?.takeIf { it.isNotBlank() }
    // 单一可取消副作用读取当前作品的下载章节集合：仅首次有效目录与真实 ON_RESUME 更新，切组切段不重扫
    LaunchedEffect(catalogUuid, locationOwner, cachedChapterResumeRevision) {
        if (catalogUuid == null) return@LaunchedEffect
        val appContext = context.applicationContext
        val downloaded =
            withContext(Dispatchers.IO) {
                ComicDownloadStore.downloadedChapters(appContext, catalogUuid).toSet()
            }
        // 快速切换会取消旧副作用；写入前再次核对归属与作品，避免旧结果落到新页面
        if (currentLocationOwner.value == locationOwner &&
            comicInfoPage
                ?.mComic
                ?.takeIf { it.mPathWord == pathword }
                ?.mUuid == catalogUuid
        ) {
            cachedChapterIds = downloaded
        }
    }

    // onResume 等价：从下载页/阅读器返回时同步刷新本地已缓存章节标识；离线入口不查阅读历史。
    // lifecycle-runtime-compose 依赖无保证（module_book 依赖清单无此条目），改手写 LifecycleEventObserver
    DisposableEffect(activity, shelfUndo, locationOwner) {
        var initialResume = true
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    if (initialResume) {
                        initialResume = false
                        return@LifecycleEventObserver
                    }
                    // 仅后续真实 ON_RESUME 触发下载章节重扫；首次有效目录由上面的副作用负责
                    cachedChapterResumeRevision++
                    if (!offlineOnly && shelfKey() != null) {
                        if (shelfUndo.needsSync) {
                            syncShelf()
                        } else {
                            vm.input(BookIntent.GetComicBrowserHistory(pathword, shelfRevision = shelfUndo.historyRevision))
                        }
                    }
                }
            }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // ---- 首次进入（对应 onInitData）----
    LaunchedEffect(shelfUndo, comicInfoPage?.mComic?.mUuid, offlineOnly) {
        if (!offlineOnly && shelfKey() != null) syncShelf()
    }
    LaunchedEffect(shelfUndo) {
        actionState = actionState.copy(isCollected = false)
    }
    LaunchedEffect(locationOwner) {
        if (savedLocationOwner != locationOwner) {
            savedLocationOwner = locationOwner
            selectedGroupPath = null
            resetChapterTabs()
            // 可见目录已清空，同步丢弃旧目录的待切换与恢复定位，避免失败时回退到过期选择。
            pendingTabChange = false
            displayedGroup = null
            displayedPage = 0
            restoringPage = null
            isRefreshing = false
            chapterRefreshPending = false
            isError = false
            errorText = ""
            usingLocalCatalog = offlineOnly
            cachedChapterIds = emptySet()
            readChapter = null
            actionState = actionState.copy(readChapter = null)
            listState.requestScrollToItem(0)
            chapterItems = emptyList()
            comicInfoPage = null
            awaitingLocation = true
        }
        if (offlineOnly) {
            loadCachedInfo()
            return@LaunchedEffect
        }
        // 从下载页 / 阅读器返回时，这个目的地会被重新组合：VM 还活着就说明数据已在内存里，
        // 直接用它重建页面，不再请求一次（否则返回一次就刷新一次）
        val cachedInfo = vm.cachedComicInfo(pathword)
        if (cachedInfo != null) {
            comicInfoPage = cachedInfo
            loadRestoredChapter()
            return@LaunchedEffect
        }
        isRefreshing = true
        vm.input(BookIntent.GetComicInfoPage(pathword))
    }

    MangaXTheme {
        ShelfUndoContent(shelfUndo, { shelfKey() }, actionState.isCollected, { submitShelf(it) }) {
            ProvideDetailTextScale {
                ComicInfoScreen(
                    title = title,
                    initialLoading = (comicInfoPage == null || awaitingLocation) && !isError,
                    isRefreshing = isRefreshing,
                    isError = isError,
                    errorText = errorText,
                    coverState = coverState,
                    metaState = metaState,
                    actionState = actionState,
                    descState = descState,
                    moreTabLabels = moreTabLabels,
                    moreTabSelected = moreTabSelected,
                    chapterTabLabels = chapterTabLabels,
                    chapterTabSelected = chapterTabSelected,
                    chapters = displayChapters,
                    readChapter = readChapter,
                    cachedChapterIds = cachedChapterIds,
                    pageKey =
                        displayedGroup?.let {
                            DetailChapterPageKey(it, moreTabGroupKeys.indexOf(it).coerceAtLeast(0), displayedPage)
                        },
                    pageSlideRevision = pageSlideRevision,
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
                        // 分类接口要的是 pathword，这里按名字在作品的主题表里查回来
                        val theme =
                            vm.mComicInfoPage
                                ?.mComic
                                ?.mTheme
                                ?.firstOrNull { it.mName == themeName }
                        onTagClick(themeName, theme?.mPathWord.orEmpty())
                    },
                    onMoreTabSelect = { onMoreTabSelected(it) },
                    onChapterTabSelect = { onChapterTabSelected(it) },
                    onChapterClick = { onChapterClick(it) },
                    chapterDescending = chapterDescending,
                    chapterGrid = displayState.grid,
                    onChapterSortToggle = { displayState.toggleSort() },
                    onChapterGridToggle = { displayState.toggleGrid() },
                )
            }
        }
    }

    if (isCommentOpen) {
        MangaXBottomSheet(
            onDismiss = { isCommentOpen = false },
            size = BottomSheetSize.Full,
        ) {
            val pager = commentVm.mComicCommentFlowPage
            if (pager == null) {
                // 分页流还没建好：先占位，意图结果回来后重组自然切到列表
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val comments = pager.collectAsLazyPagingItems()
                CommentSheet(
                    title = context.getString(R.string.book_comment_comic_title_count, commentTotal),
                    subtitle = name,
                    isRefreshing = commentRefreshing,
                    comments = comments,
                    input = commentInput,
                    submitEnabled = commentSubmitEnabled,
                    onInputChange = { commentInput = it },
                    onSubmit = { submitComment() },
                    onClose = { isCommentOpen = false },
                    onRefresh = { refreshComments() },
                )
            }
        }
    }
}

/** 仅派生章节展示顺序，不修改来源列表；方向切换始终基于同一来源计算，避免二次反转。 */
internal fun <T> chapterDisplayOrder(
    source: List<T>,
    descending: Boolean,
): List<T> = if (descending) source.asReversed() else source

/**
 * 解析离线详情元数据。
 *
 * 仅当缓存中的漫画 uuid 与 pathword 都和本地作品一致时保留原详情；
 * 否则用本地目录确认的 uuid、pathword 与书名重建最小详情，供详情页与阅读器继续使用。
 */
internal fun resolveOfflineComicInfo(
    cached: ComicInfoResp?,
    bookUuid: String,
    pathWord: String,
    bookName: String?,
): ComicInfoResp {
    val comic = cached?.mComic
    if (comic != null && comic.mUuid == bookUuid && comic.mPathWord == pathWord) {
        return cached
    }
    return ComicInfoResp(
        mComic =
            ComicInfoResult(
                mName = bookName?.takeIf { it.isNotBlank() } ?: pathWord,
                mPathWord = pathWord,
                mUuid = bookUuid,
            ),
    )
}
