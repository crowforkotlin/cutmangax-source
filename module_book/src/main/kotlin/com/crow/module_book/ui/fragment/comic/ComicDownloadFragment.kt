package com.crow.module_book.ui.fragment.comic

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ChapterDownloadState
import com.crow.mangax.tools.download.ChapterDownloadTask
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentComicDownloadItemBinding
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.ui.compose.ComicDownloadScreen
import com.crow.module_book.ui.compose.ComicGroupTab
import com.crow.module_book.ui.viewmodel.BookViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.base.R as baseR
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import androidx.compose.ui.res.stringResource

/**
 * Chapter download screen.
 *
 * Lists one group's chapters with a checkbox each and saves the selected ones
 * through [ComicDownloader]. Chapters already complete on disk are marked and
 * skipped, so entering the screen again resumes instead of re-downloading.
 *
 * The page list is requested through [com.crow.module_book.network.ComicService]
 * directly rather than through the view model: this screen is not part of the MVI
 * graph, and the chapter/page reads are one-shot.
 *
 * 没有继承 BaseMviFragment：那个基类要求 ViewBinding，而本页根视图是 ComposeView。
 * 顶栏（返回 / 全选 / 下载）、分组 Tab、页码范围 Tab 由 [ComicDownloadScreen] 绘制；
 * 章节列表仍是 RecyclerView + ListAdapter —— 选择态与下载进度都挂在条目上，
 * 由适配器直接更新，不经过 Compose 状态。
 */
class ComicDownloadFragment : Fragment() {

    /** The MVI graph's view model already holds an injected [ComicService]; reuse it. */
    private val mBookVm by viewModel<BookViewModel>()

    private var mDownload: Download? = null
    private var mDownloader: ComicDownloader? = null
    private var mBookUuid: String = ""
    private var mBookName: String = ""

    /** 详情序列化用的 Json；忽略未知字段，服务端加字段时不至于写失败。 */
    private val bookInfoJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var mChapterPathWord: String = ""

    /** 分组 Tab；由详情页传进来的 [Download.mGroups] 决定 */
    private var mGroups by mutableStateOf<List<ComicGroupTab>>(emptyList())
    private var mGroupIndex by mutableStateOf(0)

    /** 页码范围 Tab 的文案；只有第一次拿到章节时生成一次 */
    private var mChapterTabs by mutableStateOf<List<String>>(emptyList())

    private var mSelectAll by mutableStateOf(false)

    /**
     * 章节适配器。
     *
     * 提前建好而不是放进 AndroidView 的 factory：请求可能在第一次布局前就返回，
     * 那时还没有 RecyclerView 可以挂载；ListAdapter 会先存着数据，挂载后自己显示。
     */
    /** 当前分组的章节行，由 Compose 直接渲染 */
    private var mItems by mutableStateOf<List<ChapterItem>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { mDownload = toTypeEntity<Download>(arguments?.getString(MangaXStrings.VALUE)) }
            .onFailure { navigateBack() }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    ComicDownloadScreen(
                        groups = mGroups,
                        groupIndex = mGroupIndex,
                        chapterTabs = mChapterTabs,
                        selectAll = mSelectAll,
                        onBack = { back() },
                        onGroupSelect = { selectGroup(it) },
                        onToggleSelectAll = { toggleSelectAll() },
                        onDownload = { startDownload() },
                        list = { ChapterList() },
                    )
                }
            }
        }
    }

    /** 章节列表：单列 LazyColumn，条目左右各留 10dp，与旧布局的 margin 一致。 */
    @Composable
    private fun ChapterList() {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
        ) {
            items(mItems) { item ->
                ChapterRow(
                    item = item,
                    onToggle = { toggleItem(item) },
                )
            }
        }
    }

    /** 一行章节：书名 + 状态文字 + 勾选框；已下载的章节不可选。 */
    @Composable
    private fun ChapterRow(item: ChapterItem, onToggle: () -> Unit) {
        var name by remember(item.mChapter.name) { mutableStateOf(item.mChapter.name) }
        LaunchedEffect(item.mChapter.name) {
            name = if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(item.mChapter.name)
            } else {
                item.mChapter.name
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !item.mExisting) { onToggle() }
                .padding(vertical = dimensionResource(baseR.dimen.base_dp10)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val progress = item.mProgress
                Text(
                    text = when {
                        item.mExisting -> stringResource(R.string.book_download_ready)
                        progress != null && progress.mTotalPages > 0 ->
                            "${progress.mSavedPages}/${progress.mTotalPages}"
                        else -> item.mChapter.datetimeCreated.orEmpty()
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Checkbox(
                checked = item.mSelected,
                onCheckedChange = { onToggle() },
                enabled = !item.mExisting,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 整页让出状态栏与导航栏：顶栏与列表都不该被系统栏盖住
        immersionPadding(view)

        mDownloader = ComicDownloader(requireContext())

        val download = mDownload ?: return
        mBookUuid = arguments?.getString(KEY_BOOK_UUID).orEmpty()
        mBookName = arguments?.getString(KEY_BOOK_NAME).orEmpty()
        mChapterPathWord = arguments?.getString(KEY_PATH_WORD).orEmpty()

        initGroups(download.mGroups)
        loadGroup("default")
    }

    private fun back() {
        navigateBack()
    }

    private fun initGroups(groups: Map<String, Group>) {
        mGroups = groups.entries.map { entry ->
            ComicGroupTab(pathWord = entry.value.mPathWord, name = entry.value.mName)
        }
    }

    /** 选中分组：切分组要把全选状态一起复位，否则新分组会被当成已全选。 */
    private fun selectGroup(index: Int) {
        val group = mGroups.getOrNull(index) ?: return
        mGroupIndex = index
        loadGroup(group.pathWord.ifEmpty { "default" })
    }

    /** Fetches one group's chapters and fills the list. */
    private fun loadGroup(group: String) {
        mSelectAll = false

        viewLifecycleOwner.lifecycleScope.launch {
            val chapters = runCatching {
                val resp = mBookVm.getChapterOnce(mChapterPathWord, group).toDataNullable()
                if (resp == null || resp.mCode != 200) {
                    toast(
                        resp?.mMessage?.takeIf { it.isNotBlank() }
                            ?: getString(com.crow.mangax.R.string.mangax_loading_error)
                    )
                    return@launch
                }
                val tree = ModelTreeCoercer.complete(resp.mResults)
                toTypeEntity<ComicChapterResp>(tree) ?: toTypeEntity<ComicChapterResp>(resp.mResults)
            }.getOrNull() ?: return@launch

            val items = chapters.mList.map { chapter ->
                val uuid = chapter.uuid.orEmpty()
                ChapterItem(
                    mChapter = chapter,
                    mSelected = false,
                    mExisting = ComicDownloadStore.isDownloaded(requireContext(), mBookUuid, uuid),
                    mProgress = if (ComicDownloadStore.isDownloaded(requireContext(), mBookUuid, uuid)) {
                        ChapterDownloadState(uuid, chapter.name, chapter.size, chapter.size)
                    } else null
                )
            }
            mItems = items

            // 页码范围只生成一次：切分组时章节总数不变，重复生成会把选中位置冲掉
            if (mChapterTabs.isEmpty()) {
                mChapterTabs = List((chapters.mTotal + 99) / 100) { index ->
                    if (index == 0) "1-100" else "${index * 100 + 1}-${index * 100 + 100}"
                }
            }
        }
    }

    private fun toggleSelectAll() {
        mSelectAll = !mSelectAll
        selectAll(mSelectAll)
    }

    /** Downloads every selected chapter, one after another. */
    private fun startDownload() {
        val selected = selectedItems()
        if (selected.isEmpty()) {
            toast(getString(R.string.book_download_none_selected))
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            // 开始下载就先给一次反馈：批量下载要拉几十张图，只在结束时提示的话
            // 中间没有任何回应，用户会以为点击没生效而反复点。
            toast(getString(R.string.book_download_started_count))

            // 先把详情存进缓存目录：离线进详情页要展示作者、状态、简介、最新话这些字段，
            // 它们只来自网络接口，不在这里存一份的话离线只能显示空值。
            cacheComicInfo()

            var done = 0
            for (item in selected) {
                val state = downloadChapter(item.mChapter)
                if (state?.isComplete == true) done++
                markState(item.mChapter.uuid.orEmpty(), state)
            }
            toast(
                if (done == selected.size) getString(R.string.book_download_done)
                else getString(R.string.book_download_partial, done, selected.size)
            )
            selectAll(false)
            mSelectAll = false
        }
    }

    /**
     * 把详情信息写进作品缓存目录。
     *
     * 失败不影响下载：详情只是为了让离线页面有内容可显示，拿不到就保持空值。
     */
    private suspend fun cacheComicInfo() {
        if (mBookUuid.isBlank()) return
        runCatching {
            val resp = mBookVm.getComicInfoOnce(mChapterPathWord).toDataNullable() ?: return
            if (resp.mCode != 200) return
            val info = resp.mResults ?: return
            ComicDownloadStore.writeInfo(
                requireContext(),
                mBookUuid,
                bookInfoJson.encodeToString(ComicInfoResp.serializer(), info)
            )
        }
    }

    /** Reads one chapter's page URLs and hands them to the downloader. */
    private suspend fun downloadChapter(chapter: ComicChapterResult): ChapterDownloadState? {
        val uuid = chapter.uuid.orEmpty()
        val resp = runCatching { mBookVm.getPageOnce(mChapterPathWord, uuid).toDataNullable() }
            .getOrNull()

        if (resp == null || resp.mCode != 200) {
            val message = resp?.mMessage?.takeIf { it.isNotBlank() } ?: getString(
                com.crow.mangax.R.string.mangax_loading_error
            )
            return ChapterDownloadState(uuid, chapter.name, 0, 0, message.take(60))
        }

        val tree = ModelTreeCoercer.complete(resp.mResults)
        val page = toTypeEntity<ComicPageResp>(tree) ?: toTypeEntity<ComicPageResp>(resp.mResults)
            ?: return ChapterDownloadState(uuid, chapter.name, 0, 0, "本章解析失败")

        val urls = page.mChapter.mContents.map { it.mImageUrl }.filter { it.isNotBlank() }
        return mDownloader?.download(
            ChapterDownloadTask(mBookUuid, mChapterPathWord, mBookName, uuid, chapter.name, urls)
        ) { state ->
            markState(uuid, state)
        }
    }

    /** One row: the chapter plus its selection and download state. */
    data class ChapterItem(
        val mChapter: ComicChapterResult,
        val mSelected: Boolean,
        val mExisting: Boolean = false,
        val mProgress: ChapterDownloadState? = null
    )

    /** 当前选中且尚未下载过的章节 */
    private fun selectedItems(): List<ChapterItem> =
        mItems.filter { it.mSelected && !it.mExisting }

    /** 全选 / 全不选：已下载的条目保持不可选 */
    private fun selectAll(selected: Boolean) {
        mItems = mItems.map { if (it.mExisting) it else it.copy(mSelected = selected) }
    }

    /** 更新某一章的下载进度；完成时同步标记为已下载并取消选中 */
    private fun markState(uuid: String, state: ChapterDownloadState?) {
        val complete = state?.isComplete == true
        mItems = mItems.map { item ->
            if (item.mChapter.uuid == uuid) {
                item.copy(
                    mProgress = state,
                    mExisting = complete,
                    mSelected = !complete && item.mSelected,
                )
            } else item
        }
    }

    /** 切换某一章的选中状态；已下载的不响应 */
    private fun toggleItem(item: ChapterItem) {
        if (item.mExisting) return
        mItems = mItems.map { if (it == item) it.copy(mSelected = !it.mSelected) else it }
    }

    private companion object {
        const val KEY_BOOK_UUID = "book_uuid"
        const val KEY_BOOK_NAME = "book_name"
        const val KEY_PATH_WORD = "path_word"
    }
}
