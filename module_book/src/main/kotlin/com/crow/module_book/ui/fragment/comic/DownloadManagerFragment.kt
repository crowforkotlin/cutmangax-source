package com.crow.module_book.ui.fragment.comic

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.updatePadding
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentComicDownloadItemBinding
import com.crow.module_book.databinding.BookFragmentDownloadManagerBinding

/**
 * Download manager: what is on disk, one row per chapter.
 *
 * The drawer entry used to toast `此功能尚未开发完成`. Chapters are written by
 * [ComicDownloadFragment], so this screen only reads the store: it lists every
 * stored chapter with its page count and offers deletion.
 */
class DownloadManagerFragment : BaseMviFragment<BookFragmentDownloadManagerBinding>() {

    private var mAdapter: Adapter? = null

    override fun getViewBinding(inflater: LayoutInflater) =
        BookFragmentDownloadManagerBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {
        immersionPadding(mBinding.root) { view, insets, _ ->
            view.updatePadding(top = insets.top, bottom = insets.bottom)
        }
        mAdapter = Adapter().also { mBinding.list.adapter = it }
        mBinding.list.layoutManager = LinearLayoutManager(requireContext())
    }

    override fun initListener() {
        mBinding.toolbar.navigateIconClickGap { navigateBack() }
    }

    override fun initData(savedInstanceState: Bundle?) {
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** Rebuilds the list from the store; the store is the single source of truth. */
    private fun refresh() {
        val rows = mutableListOf<Row>()
        ComicDownloadStore.listBooks(requireContext()).forEach { book ->
            val chapters = ComicDownloadStore.listChapters(requireContext(), book)
            chapters.forEach { chapter ->
                rows += Row(
                    mBookUuid = book,
                    mBookName = ComicDownloadStore.readBookName(requireContext(), book).orEmpty(),
                    mChapterUuid = chapter,
                    mChapterName = ComicDownloadStore.readChapterName(requireContext(), book, chapter).orEmpty(),
                    mPageCount = ComicDownloadStore.pageCount(requireContext(), book, chapter)
                )
            }
        }
        mBinding.empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        mAdapter?.submitList(rows)
    }

    private fun delete(row: Row) {
        ComicDownloadStore.delete(requireContext(), row.mBookUuid, row.mChapterUuid)
        mBinding.root.showSnackBar(getString(R.string.book_download_deleted, row.mChapterName))
        refresh()
    }

    data class Row(
        val mBookUuid: String,
        val mBookName: String,
        val mChapterUuid: String,
        val mChapterName: String,
        val mPageCount: Int
    )

    inner class Adapter : ListAdapter<Row, Adapter.VH>(DIFF) {

        inner class VH(val binding: BookFragmentComicDownloadItemBinding) :
            RecyclerView.ViewHolder(binding.root) {
            init {
                binding.checkbox.isEnabled = false
                binding.checkbox.isClickable = false
                binding.root.setClickListener { delete(currentList[absoluteAdapterPosition]) }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(BookFragmentComicDownloadItemBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            ))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = getItem(position)
            val binding = holder.binding
            binding.name.text = if (row.mBookName.isBlank()) row.mChapterName
            else "${row.mBookName} · ${row.mChapterName}"
            binding.time.text = getString(R.string.book_download_pages, row.mPageCount)
            binding.checkbox.isChecked = true
        }
    }

    private companion object {
        val DIFF = object : DiffUtil.ItemCallback<Row>() {
            override fun areItemsTheSame(old: Row, new: Row) =
                old.mBookUuid == new.mBookUuid && old.mChapterUuid == new.mChapterUuid

            override fun areContentsTheSame(old: Row, new: Row) = old == new
        }
    }
}
