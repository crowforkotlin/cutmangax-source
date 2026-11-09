package com.crow.module_book.ui.fragment.comic

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isGone
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import com.crow.base.application.app
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentDownloadCardBinding
import com.crow.module_book.databinding.BookFragmentDownloadManagerBinding

/**
 * 下载管理：磁盘上已经存了什么。
 *
 * 版式与书架一致：顶部两个 Tab 切换类型，下方 3 列网格卡片。
 * - 漫画：一话一张卡片，封面取该话已下载的第一张图，由 [ComicDownloadFragment] 写入磁盘；
 * - 小说：一卷一张卡片，没有可复用的封面资源，用占位图标代替。
 *
 * 分栏而不是混排，是因为两者字段与删除粒度都不同：漫画按话删，小说按卷删。
 * 两个 Store 各自是唯一数据来源，本页只读，删除时交给对应 Store。
 */
class DownloadManagerFragment : BaseMviFragment<BookFragmentDownloadManagerBinding>() {

    private var mAdapter: Adapter? = null

    /** 当前分栏；与 TabLayout 的 position 对应。 */
    private var mTab: Tab = Tab.COMIC

    private enum class Tab { COMIC, NOVEL }

    override fun getViewBinding(inflater: LayoutInflater) =
        BookFragmentDownloadManagerBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom)
        }
        mAdapter = Adapter().also { mBinding.list.adapter = it }
        mBinding.list.layoutManager = GridLayoutManager(requireContext(), 3)

        mBinding.tabs.addTab(mBinding.tabs.newTab().setText(R.string.book_download_tab_comic))
        mBinding.tabs.addTab(mBinding.tabs.newTab().setText(R.string.book_download_tab_novel))
    }

    override fun initListener() {
        mBinding.toolbar.navigateIconClickGap { navigateBack() }
        mBinding.tabs.addOnTabSelectedListener(object :
            com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                mTab = if (tab.position == 0) Tab.COMIC else Tab.NOVEL
                refresh()
            }

            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit
        })
    }

    override fun initData(savedInstanceState: Bundle?) {
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** 从两个 Store 读当前分栏的条目；Store 是唯一数据来源。 */
    private fun refresh() {
        val rows = when (mTab) {
            Tab.COMIC -> comicRows()
            Tab.NOVEL -> novelRows()
        }
        mBinding.empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        mAdapter?.submitList(rows)
    }

    /**
     * 漫画按作品聚合：一部作品一张卡片。
     *
     * 一话一张卡片会把同一部作品摊成多张，书架上只有一张卡片，两个页面看起来是两个不同的东西。
     * 卡片上显示已下载话数，点进去在详情页里看具体是哪几话。
     */
    private fun comicRows(): List<Row> {
        return ComicDownloadStore.listBooks(requireContext()).mapNotNull { book ->
            val chapters = ComicDownloadStore.listChapters(requireContext(), book)
            if (chapters.isEmpty()) return@mapNotNull null
            Row(
                mKey = book,
                mTitle = ComicDownloadStore.readBookName(requireContext(), book).orEmpty()
                    .ifBlank { book },
                mSubtitle = getString(R.string.book_download_chapter_count, chapters.size),
                // 取第一话已落盘的第一张图当封面；没有图片时留空，由占位图标兜底。
                mDetail = chapters.firstOrNull()
                    ?.let { chapter ->
                        getString(
                            R.string.book_download_pages,
                            ComicDownloadStore.pageCount(requireContext(), book, chapter)
                        )
                    }
                    .orEmpty(),
                // 封面用作品封面（详情接口的 cover），与首页、书架看到的是同一张。
                mCover = ComicDownloadStore.readCover(requireContext(), book),
                mPathWord = ComicDownloadStore.readPathWord(requireContext(), book).orEmpty()
            )
        }
    }

    private fun novelRows(): List<Row> =
        NovelDownloadStore.listVolumes(requireContext()).map { volume ->
            Row(
                mKey = "${volume.mPathword}/${volume.mVolumeId}",
                mTitle = volume.mVolumeName,
                mSubtitle = getString(R.string.book_download_volume_chapters, volume.mChapterCount),
                mDetail = android.text.format.Formatter
                    .formatShortFileSize(requireContext(), volume.mBytes),
                // 小说正文没有图片，用应用图标占位，保持卡片尺寸一致。
                mCover = null,
                mPathWord = volume.mPathword
            )
        }

    /**
     * 打开详情页，与首页、书架点卡片一致。
     *
     * 漫画详情是导航图里的目的地，用 Activity 的控制器跳；小说详情是独立 Activity，
     * 按类名启动（module_book 不依赖 module_discover 里的调用方，只能用类名字符串）。
     */
    private fun openDetail(row: Row) {
        if (row.mPathWord.isBlank()) {
            toast(getString(R.string.book_download_detail_unavailable))
            return
        }
        when (mTab) {
            Tab.COMIC -> requireActivity().navigate(
                resId = com.crow.mangax.R.id.appComicInfoFragment,
                args = androidx.core.os.bundleOf(
                    MangaXStrings.PATH_WORD to row.mPathWord,
                    MangaXStrings.NAME to row.mTitle,
                    // 让详情页跳过详情、章节、阅读历史三次请求，只展示本地已有内容。
                    MangaXStrings.OFFLINE_ONLY to true
                )
            )

            Tab.NOVEL -> startActivity(
                android.content.Intent().apply {
                    setClassName(requireContext(), NOVEL_ACTIVITY)
                    putExtra(MangaXStrings.PATH_WORD, row.mPathWord)
                    putExtra(MangaXStrings.NAME, row.mTitle)
                }
            )
        }
    }

    /**
     * 删除一张卡片对应的全部缓存。
     *
     * 漫画卡片按作品聚合，所以删除的是该作品已下载的所有话；小说删除的是那一卷。
     */
    private fun delete(row: Row) {
        when (mTab) {
            Tab.COMIC -> {
                // mKey 是 bookUuid，逐话删；Store 里没有整本删除的接口。
                ComicDownloadStore.listChapters(requireContext(), row.mKey)
                    .forEach { chapter -> ComicDownloadStore.delete(requireContext(), row.mKey, chapter) }
            }

            Tab.NOVEL -> {
                val parts = row.mKey.split("/")
                if (parts.size < 2) return
                NovelDownloadStore.delete(requireContext(), parts[0], parts[1])
            }
        }
        toast(getString(R.string.book_download_deleted, row.mTitle))
        refresh()
    }

    /**
     * 一张卡片的数据。
     *
     * @param mKey 删除时定位存储用的键：漫画 `bookUuid/chapterUuid`，小说 `pathword/volumeId`。
     * @param mCover 封面文件；为 null 时显示占位图标。
     */
    data class Row(
        val mKey: String,
        val mTitle: String,
        val mSubtitle: String,
        val mDetail: String,
        /** 封面 URL，取自详情缓存；为 null 时显示默认图标。 */
        val mCover: String?,
        val mPathWord: String,
    )

    inner class Adapter : ListAdapter<Row, Adapter.VH>(DIFF) {

        inner class VH(val binding: BookFragmentDownloadCardBinding) :
            RecyclerView.ViewHolder(binding.root) {
            init {
                // 点击进入详情页，与首页/书架一致；删除改成长按，避免误删。
                binding.root.setClickListener {
                    val position = absoluteAdapterPosition
                    if (position != RecyclerView.NO_POSITION) openDetail(currentList[position])
                }
                binding.root.setOnLongClickListener {
                    val position = absoluteAdapterPosition
                    if (position != RecyclerView.NO_POSITION) delete(currentList[position])
                    true
                }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(BookFragmentDownloadCardBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            ))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = getItem(position)
            val binding = holder.binding
            binding.name.text = row.mTitle
            // 只显示作品名。
            // 名称下方那行文字（已下载话数、张数）已从布局移除，这里不再绑定。
            app.imageLoader.enqueue(
                ImageRequest.Builder(binding.image.context)
                    .data(row.mCover?.let { getImageUrlByProxy(it) } ?: com.crow.mangax.R.drawable.base_icon_app)
                    .target(binding.image)
                    .build()
            )
        }
    }

    private companion object {
        /** 轻小说详情是独立 Activity，按类名启动可避免 module_book 反向依赖。 */
        const val NOVEL_ACTIVITY = "com.crow.module_book.ui.activity.NovelActivity"

        val DIFF = object : DiffUtil.ItemCallback<Row>() {
            override fun areItemsTheSame(old: Row, new: Row) = old.mKey == new.mKey
            override fun areContentsTheSame(old: Row, new: Row) = old == new
        }
    }
}
