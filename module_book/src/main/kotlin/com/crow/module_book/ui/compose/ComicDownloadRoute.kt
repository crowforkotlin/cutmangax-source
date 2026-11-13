@file:Suppress("FunctionName")

package com.crow.module_book.ui.compose

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.startActivity
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ChapterDownloadState
import com.crow.mangax.tools.download.ChapterDownloadTask
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.DownloadTasks
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.animation.rememberTabTransition
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import org.koin.androidx.compose.koinViewModel
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_book.R
import kotlin.math.roundToInt

/**
 * 下载选章页的路由串与拼装工具。
 *
 * [PATTERN] 只用于建图，必须带 `{占位}` 段：只声明 navArgument 而不给占位段，
 * Navigation 建图时直接抛 IllegalArgumentException（启动即崩），所以拼真值一律走 [build]。
 */
object ComicDownloadRouteNav {

    const val BASE = "download/comic"

    const val PATTERN = "$BASE/{download}/{bookUuid}/{bookName}/{pathword}"

    /** 占位段名，建图时按同一份常量声明 navArgument，避免两处各写一个字面量 */
    const val ARG_DOWNLOAD = "download"
    const val ARG_BOOK_UUID = "bookUuid"
    const val ARG_BOOK_NAME = "bookName"
    const val ARG_PATH_WORD = "pathword"

    /**
     * 拼出下载选章页的目的地。
     *
     * [Download] 里带着整张分组表，拆不成几个标量参数；编成 JSON 再逐段 URL 编码。
     * 书名可能含 `/`、空格或中文，不编码会把一段拆成多段，路径段数与占位段数对不上，
     * Navigation 解码后 `bookName` 只剩前半截。
     */
    fun build(download: Download, bookUuid: String, bookName: String, pathword: String): String {
        val encodedDownload = Uri.encode(toJson(download))
        return "$BASE/$encodedDownload/${Uri.encode(bookUuid)}/${Uri.encode(bookName)}/${Uri.encode(pathword)}"
    }
}

/**
 * 下载选章页的 Compose Route。
 *
 * 列出当前分组的所有章节，每话一个勾选框，选中后交给 [ComicDownloader] 逐话下载；
 * 磁盘上已经下完的话会标记成已下载并跳过，再次进入就等于续传。
 *
 * 章节列表由本页面绘制（选择态与下载进度都挂在条目上），顶栏、分组 Tab、页码范围 Tab
 * 由 [ComicDownloadScreen] 绘制。返回、分组切换、全选、下载四个入口都在这里接成状态变更，
 * 导航只靠 [onBack] 上抛，Route 内不碰 NavController。
 */
@Composable
fun ComicDownloadRoute(
    downloadJson: String,
    bookUuid: String,
    bookName: String,
    pathword: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: BookViewModel = koinViewModel()
    val appContext = context.applicationContext

    // 路径段已由 Navigation 解码过一次，这里只解 JSON。解不出来说明参数损坏
    // （旧链接、手改的 route、序列化不兼容），退回上一页比留一个空白页面更接近事实。
    val download = remember(downloadJson) { downloadJson.toTypeEntity<Download>() }

    var groups by remember { mutableStateOf<List<ComicGroupTab>>(emptyList()) }
    var groupIndex by remember { mutableStateOf(0) }
    // 页码范围：0 表示第一段（每段 100 话），切分组时回到第一段
    var pageIndex by remember(groupIndex) { mutableIntStateOf(0) }
    var chapterTabs by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedAll by remember { mutableStateOf(false) }
    var chapterItems by remember { mutableStateOf<List<ChapterItem>>(emptyList()) }

    // OkHttp 客户端在构造时建立，不该跟着每次重组重建
    val downloader = remember { ComicDownloader(appContext) }
    // 详情序列化忽略未知字段：服务端加字段时不该让这次落盘失败
    val bookInfoJson = remember { kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true } }

    fun markState(uuid: String, state: ChapterDownloadState?) {
        val complete = state?.isComplete == true
        chapterItems = chapterItems.map { item ->
            if (item.chapter.uuid == uuid) {
                item.copy(
                    progress = state,
                    existing = complete,
                    // 下完的话不再算"选中"：留着会让下一轮"下载所选"重复处理同一话
                    selected = !complete && item.selected,
                )
            } else {
                item
            }
        }
    }

    fun selectAllInList(selected: Boolean) {
        // 已下载的条目保持不可选，否则"全选"会把磁盘上已有的话再拉一遍
        chapterItems = chapterItems.map { item -> if (item.existing) item else item.copy(selected = selected) }
    }

    /** 打开已缓存的一话：漫画阅读器支持 offline，直接从本地缓存读 */
    fun openChapter(item: ChapterItem) {
        val uuid = item.chapter.uuid.orEmpty()
        if (uuid.isEmpty()) return
        runCatching {
            context.startActivity<ComicActivity> {
                putExtra(
                    ComicActivity.INFO,
                    toJson(
                        ComicActivityInfo(
                            mTitle = bookName.ifBlank { item.chapter.name },
                            mSubTitle = item.chapter.name,
                            mPathword = pathword,
                            mComicUuid = bookUuid,
                            mChapterCurrentUuid = uuid,
                            mChapterNextUuid = "",
                            mChapterPrevUuid = "",
                        )
                    ),
                )
            }
        }.onFailure {
            toast("打开失败：${it.javaClass.simpleName} ${it.message?.take(40)}")
        }
    }

    /** 删除已下载的一话：只在「已缓存」视图里由删除按钮触发 */
    fun deleteChapter(item: ChapterItem) {
        val uuid = item.chapter.uuid.orEmpty()
        if (uuid.isEmpty()) return
        ComicDownloadStore.delete(appContext, bookUuid, uuid)
        chapterItems = chapterItems.map {
            if (it == item) it.copy(existing = false, progress = null, selected = false) else it
        }
        toast(context.getString(R.string.book_download_removed))
    }

    fun toggleItem(item: ChapterItem) {
        if (item.existing) return
        chapterItems = chapterItems.map { if (it == item) it.copy(selected = !it.selected) else it }
    }

    suspend fun downloadChapter(item: ChapterItem): ChapterDownloadState? {
        val chapter = item.chapter
        val uuid = chapter.uuid.orEmpty()
        val resp = runCatching { vm.getPageOnce(pathword, uuid).toDataNullable() }.getOrNull()
        if (resp == null || resp.mCode != 200) {
            val message = resp?.mMessage?.takeIf { it.isNotBlank() }
                ?: context.getString(mangaR.string.mangax_loading_error)
            // 失败也当一次进度上报：条目上要显示原因，不然只看到数字停在 0
            return ChapterDownloadState(uuid, chapter.name, 0, 0, message.take(60))
        }

        val tree = ModelTreeCoercer.complete(resp.mResults)
        val page = toTypeEntity<ComicPageResp>(tree) ?: toTypeEntity<ComicPageResp>(resp.mResults)
            ?: return ChapterDownloadState(uuid, chapter.name, 0, 0, "本章解析失败")

        val urls = page.mChapter.mContents.map { it.mImageUrl }.filter { it.isNotBlank() }
        if (urls.size <= 5 && MangaXPreferencesConfig.mCopyToken.isBlank()) {
            toast("未登录：只能下载试读图，登录后可下载完整内容")
        }
        return downloader.download(
            ChapterDownloadTask(bookUuid, pathword, bookName, uuid, chapter.name, urls)
        ) { state -> markState(uuid, state) }
    }

    /**
     * 把详情写进作品缓存目录。
     *
     * 失败不影响下载：详情只是让离线进详情页时有内容可显示，拿不到就保持空值。
     */
    suspend fun cacheComicInfo() {
        if (bookUuid.isBlank()) return
        runCatching {
            val resp = vm.getComicInfoOnce(pathword).toDataNullable() ?: return
            if (resp.mCode != 200) return
            ComicDownloadStore.writeInfo(
                appContext,
                bookUuid,
                bookInfoJson.encodeToString(ComicInfoResp.serializer(), resp.mResults),
            )
        }
    }

    fun startDownload() {
        val selected = chapterItems.filter { it.selected && !it.existing }
        if (selected.isEmpty()) {
            toast(context.getString(R.string.book_download_none_selected))
            return
        }

        // 放进进程级域并在主线程跑：离开下载页后任务继续，toast / 进度写回也安全
        DownloadTasks.scope.launch(Dispatchers.Main) {
            // 开始下载就先给一次反馈：批量下载要拉几十张图，只在结束时提示的话
            // 中间没有任何回应，用户会以为点击没生效而反复点。
            toast(context.getString(R.string.book_download_started_count))

            // 先把详情落盘：离线进详情页要展示作者、状态、简介、最新话，
            // 这些字段只来自网络接口，这里不存一份，离线时只能显示空值。
            cacheComicInfo()

            var done = 0
            for (item in selected) {
                val state = downloadChapter(item)
                if (state?.isComplete == true) done++
                markState(item.chapter.uuid.orEmpty(), state)
            }
            toast(
                if (done == selected.size) context.getString(R.string.book_download_done)
                else context.getString(R.string.book_download_partial, done, selected.size)
            )
            selectAllInList(false)
            selectedAll = false
        }
    }

    // 已取回的分组章节与页码范围：切回已看过的分组直接复用，不再请求。
    // 页码范围必须跟着分组一起缓存 —— 每个分组的章节总数不同，
    // 只缓存条目会让「默认（2 段）→ 单行本（1 段）→ 回到默认」显示成 1 段
    val groupCache = remember { mutableMapOf<String, List<ChapterItem>>() }
    val groupTabsCache = remember { mutableMapOf<String, List<String>>() }

    fun loadGroup(groupPathWord: String) {
        // 切分组要把全选状态一起复位，否则新分组会被当成已全选
        selectedAll = false
        groupCache[groupPathWord]?.let { cached ->
            chapterItems = cached
            chapterTabs = groupTabsCache[groupPathWord].orEmpty()
            return
        }

        scope.launch {
            val chapters = runCatching {
                val resp = vm.getChapterOnce(pathword, groupPathWord).toDataNullable()
                if (resp == null || resp.mCode != 200) {
                    toast(
                        resp?.mMessage?.takeIf { it.isNotBlank() }
                            ?: context.getString(mangaR.string.mangax_loading_error)
                    )
                    return@launch
                }
                val tree = ModelTreeCoercer.complete(resp.mResults)
                toTypeEntity<ComicChapterResp>(tree) ?: toTypeEntity<ComicChapterResp>(resp.mResults)
            }.getOrNull() ?: return@launch

            val mapped = chapters.mList.map { chapter ->
                val uuid = chapter.uuid.orEmpty()
                val existing = ComicDownloadStore.isDownloaded(appContext, bookUuid, uuid)
                ChapterItem(
                    chapter = chapter,
                    selected = false,
                    existing = existing,
                    // 已下完的直接按满进度显示，列表上就是"已下载"，不再走进度文案
                    progress = if (existing) ChapterDownloadState(uuid, chapter.name, chapter.size, chapter.size) else null,
                )
            }

            chapterItems = mapped
            groupCache[groupPathWord] = mapped

            // 每个分组的章节总数不同：按本次回包的总数重建页码范围，并按分组缓存。
            // 不足 100 话时生成的列表为空，界面上就不会出现没有内容的分段
            // 末尾追加「已缓存」：与小说下载页一样，只有这个视图里才给删除按钮
            val tabs = List((chapters.mTotal + 99) / 100) { index ->
                if (index == 0) "1-100" else "${index * 100 + 1}-${index * 100 + 100}"
            } + context.getString(R.string.book_download_cached)
            chapterTabs = tabs
            groupTabsCache[groupPathWord] = tabs
        }
    }

    // 参数只解一次：download 为空时直接退回，不显示空白页面
    LaunchedEffect(download) {
        val info = download
        if (info == null) {
            onBack()
            return@LaunchedEffect
        }
        groups = info.mGroups.values.map { group -> ComicGroupTab(pathWord = group.mPathWord, name = group.mName) }
        loadGroup("default")
    }

    MangaXTheme {
        ComicDownloadScreen(
            groups = groups,
            groupIndex = groupIndex,
            chapterTabs = chapterTabs,
            pageIndex = pageIndex,
            onPageSelect = { pageIndex = it },
            selectAll = selectedAll,
            onBack = onBack,
            onGroupSelect = { index ->
                groups.getOrNull(index)?.let { group ->
                    groupIndex = index
                    loadGroup(group.pathWord.ifEmpty { "default" })
                }
            },
            onToggleSelectAll = {
                selectedAll = !selectedAll
                selectAllInList(selectedAll)
            },
            onDownload = { startDownload() },
            list = {
                // 分组 / 分段切换时整块章节滑入淡入：动画值由外层持有、所有行共用，
                // 列表本身不重建，所以既有动画又不会丢状态
                val transition = rememberTabTransition(groupIndex * 100 + pageIndex)
                // 最后一个标签是「已缓存」：显示本组已下载的章节（跨分段），此时才给删除按钮
                val cachedView = pageIndex >= chapterTabs.size - 1
                val visibleItems = if (cachedView) {
                    chapterItems.filter { it.existing }
                } else {
                    chapterItems.drop(pageIndex * PAGE_SIZE).take(PAGE_SIZE)
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
                ) {
                    items(visibleItems) { item ->
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(transition.offsetX.roundToInt(), 0) }
                                .alpha(transition.opacity),
                        ) {
                            ChapterRow(
                                item = item,
                                showDelete = cachedView,
                                onToggle = { toggleItem(item) },
                                onDelete = { deleteChapter(item) },
                                onOpen = { openChapter(item) },
                            )
                        }
                    }
                }
            },
        )
    }
}

/** 一行章节：书名 + 状态文字 + 勾选框；已下载的章节不可选 */
@Composable
private fun ChapterRow(
    item: ChapterItem,
    showDelete: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    // 繁简转换是 native 调用，只能放进协程；转换失败时 convert 会退回原文，不需要额外兜底
    var name by remember(item.chapter.name) { mutableStateOf(item.chapter.name) }
    LaunchedEffect(item.chapter.name) {
        name = if (mChineseConvert) MangaXChineseConverter.convert(item.chapter.name) else item.chapter.name
    }
    val progress = item.progress
    val state = when {
        item.existing -> DownloadItemState.Downloaded
        progress != null -> DownloadItemState.Downloading(
            fraction = if (progress.mTotalPages > 0) {
                (progress.mSavedPages.toFloat() / progress.mTotalPages).coerceIn(0f, 1f)
            } else {
                null
            },
        )

        item.selected -> DownloadItemState.Selected
        else -> DownloadItemState.Idle
    }
    DownloadItemRow(
        title = name,
        subtitle = when {
            item.existing -> stringResource(R.string.book_download_ready)
            progress != null && progress.mTotalPages > 0 -> "${progress.mSavedPages}/${progress.mTotalPages}"
            else -> item.chapter.datetimeCreated.orEmpty()
        },
        state = state,
        showDelete = showDelete,
        onToggle = onToggle,
        onOpen = onOpen,
        onDelete = onDelete,
    )
}
/**
 * 一行章节的数据。
 *
 * @param selected 用户勾选状态
 * @param existing 磁盘上已经有这一话：不可再选，重进页面时等于续传
 * @param progress 下载进度；为 null 表示还没开始
 */
private data class ChapterItem(
    val chapter: ComicChapterResult,
    val selected: Boolean,
    val existing: Boolean = false,
    val progress: ChapterDownloadState? = null,
)

/** 每个页码范围包含的章节数（与详情页分段一致） */
private const val PAGE_SIZE = 100
