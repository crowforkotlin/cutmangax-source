package com.crow.module_book.ui.fragment.comic

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toDataNullable
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.network.okhttp.ModelTreeCoercer
import com.crow.mangax.tools.download.ChapterDownloadState
import com.crow.mangax.tools.download.ChapterDownloadTask
import com.crow.module_book.model.resp.ComicInfoResp
import kotlinx.serialization.encodeToString
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentComicDownloadBinding
import com.crow.module_book.databinding.BookFragmentComicDownloadItemBinding
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.model.resp.comic_info.Group
import com.crow.module_book.model.resp.comic_page.Chapter
import com.crow.module_book.ui.viewmodel.BookViewModel
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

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
 */
class ComicDownloadFragment : BaseMviFragment<BookFragmentComicDownloadBinding>() {

    /** The MVI graph's view model already holds an injected [ComicService]; reuse it. */
    private val mBookVm by viewModel<BookViewModel>()

    private var mDownload: Download? = null
    private var mAdapter: ChapterAdapter? = null
    private var mDownloader: ComicDownloader? = null
    private var mBookUuid: String = ""
    private var mBookName: String = ""

    /** 详情序列化用的 Json；忽略未知字段，服务端加字段时不至于写失败。 */
    private val bookInfoJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var mChapterPathWord: String = ""
    private var mSelectAll = false

    override fun getViewBinding(inflater: LayoutInflater) =
        BookFragmentComicDownloadBinding.inflate(inflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { mDownload = toTypeEntity<Download>(arguments?.getString(MangaXStrings.VALUE)) }
            .onFailure { navigateBack() }
    }

    override fun initView(savedInstanceState: Bundle?) {
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom)
        }

        mDownloader = ComicDownloader(requireContext())
        mAdapter = ChapterAdapter().also { mBinding.list.adapter = it }
        mBinding.list.layoutManager = LinearLayoutManager(requireContext())

        val download = mDownload ?: return
        mBookUuid = arguments?.getString(KEY_BOOK_UUID).orEmpty()
        mBookName = arguments?.getString(KEY_BOOK_NAME).orEmpty()
        mChapterPathWord = arguments?.getString(KEY_PATH_WORD).orEmpty()

        initGroups(download.mGroups)
        loadGroup("default")
    }

    override fun initListener() {
        mBinding.toolbar.navigateIconClickGap { navigateBack() }
        mBinding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_bookmark -> {
                    toggleSelectAll()
                    true
                }

                R.id.action_download -> {
                    startDownload()
                    true
                }

                else -> false
            }
        }
    }

    private fun initGroups(groups: Map<String, Group>) {
        mBinding.groups.apply {
            if (tabCount != 0) removeAllTabs()
            groups.entries.forEach { entry ->
                addTab(
                    newTab().apply {
                        tag = entry.value.mPathWord
                        lifecycleScope.tryConvert(entry.value.mName, ::setText)
                    }
                )
            }
            if (tabCount > 0) animateFadeIn()
            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    loadGroup(tab.tag?.toString() ?: "default")
                }

                override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            })
        }
    }

    /** Fetches one group's chapters and fills the list. */
    private fun loadGroup(group: String) {
        mSelectAll = false
        mBinding.toolbar.menu.findItem(R.id.action_bookmark)?.title =
            getString(R.string.book_select_all_bold)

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
            mAdapter?.submitList(items)

            mBinding.chapters.apply {
                if (tabCount == 0) {
                    repeat((chapters.mTotal + 99) / 100) {
                        addTab(newTab().apply {
                            text = if (it == 0) "1-100" else "${it * 100 + 1}-${it * 100 + 100}"
                        })
                    }
                    if (tabCount > 0) animateFadeIn()
                }
            }
        }
    }

    private fun toggleSelectAll() {
        mSelectAll = !mSelectAll
        mBinding.toolbar.menu.findItem(R.id.action_bookmark)?.title = if (mSelectAll) {
            getString(R.string.book_select_none_bold)
        } else {
            getString(R.string.book_select_all_bold)
        }
        mAdapter?.selectAll(mSelectAll)
    }

    /** Downloads every selected chapter, one after another. */
    private fun startDownload() {
        val adapter = mAdapter ?: return
        val selected = adapter.selectedItems()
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
                adapter.markState(item.mChapter.uuid.orEmpty(), state)
            }
            toast(
                if (done == selected.size) getString(R.string.book_download_done)
                else getString(R.string.book_download_partial, done, selected.size)
            )
            adapter.selectAll(false)
            mSelectAll = false
            mBinding.toolbar.menu.findItem(R.id.action_bookmark)?.title =
                getString(R.string.book_select_all_bold)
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
            mAdapter?.markState(uuid, state)
        }
    }

    /** One row: the chapter plus its selection and download state. */
    data class ChapterItem(
        val mChapter: ComicChapterResult,
        val mSelected: Boolean,
        val mExisting: Boolean = false,
        val mProgress: ChapterDownloadState? = null
    )

    inner class ChapterAdapter :
        ListAdapter<ChapterItem, ChapterAdapter.VH>(DIFF) {

        inner class VH(val binding: BookFragmentComicDownloadItemBinding) :
            RecyclerView.ViewHolder(binding.root) {
            init {
                binding.root.setClickListener {
                    val position = absoluteAdapterPosition
                    if (position == RecyclerView.NO_POSITION) return@setClickListener
                    val item = getItem(position)
                    if (item.mExisting) return@setClickListener
                    val updated = currentList.toMutableList()
                    updated[position] = item.copy(mSelected = !item.mSelected)
                    submitList(updated)
                }
                binding.checkbox.setOnClickListener {
                    val position = absoluteAdapterPosition
                    if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                    val item = getItem(position)
                    if (item.mExisting) return@setOnClickListener
                    val updated = currentList.toMutableList()
                    updated[position] = item.copy(mSelected = binding.checkbox.isChecked)
                    submitList(updated)
                }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(BookFragmentComicDownloadItemBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            ))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = getItem(position)
            val binding = holder.binding
            lifecycleScope.tryConvert(item.mChapter.name, binding.name::setText)
            binding.checkbox.isEnabled = !item.mExisting
            binding.checkbox.isChecked = item.mSelected

            val progress = item.mProgress
            binding.time.text = when {
                item.mExisting -> getString(R.string.book_download_ready)
                progress != null && progress.mTotalPages > 0 ->
                    "${progress.mSavedPages}/${progress.mTotalPages}"

                else -> item.mChapter.datetimeCreated.orEmpty()
            }
        }

        fun selectedItems(): List<ChapterItem> =
            currentList.filter { it.mSelected && !it.mExisting }

        fun selectAll(selected: Boolean) {
            submitList(currentList.map { item ->
                if (item.mExisting) item else item.copy(mSelected = selected)
            })
        }

        fun markState(chapterUuid: String, state: ChapterDownloadState?) {
            if (state == null) return
            val updated = currentList.map { item ->
                if (item.mChapter.uuid == chapterUuid) {
                    item.copy(
                        mProgress = state,
                        mExisting = state.isComplete,
                        mSelected = !state.isComplete && item.mSelected
                    )
                } else item
            }
            submitList(updated)
        }
    }

    private companion object {
        const val KEY_BOOK_UUID = "book_uuid"
        const val KEY_BOOK_NAME = "book_name"
        const val KEY_PATH_WORD = "path_word"

        val DIFF = object : DiffUtil.ItemCallback<ChapterItem>() {
            override fun areItemsTheSame(old: ChapterItem, new: ChapterItem) =
                old.mChapter.uuid == new.mChapter.uuid

            override fun areContentsTheSame(old: ChapterItem, new: ChapterItem) = old == new
        }
    }
}
