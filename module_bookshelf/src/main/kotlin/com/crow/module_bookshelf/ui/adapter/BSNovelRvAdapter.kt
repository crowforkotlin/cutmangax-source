package com.crow.module_bookshelf.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_bookshelf.databinding.BookshelfFragmentRvBinding
import com.crow.module_bookshelf.model.resp.bookshelf_novel.BookshelfNovelResults

class BSNovelRvAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private val onClick: (BookshelfNovelResults) -> Unit
) : PagingDataAdapter<BookshelfNovelResults, BSNovelRvAdapter.BSViewHolder>(DiffCallback()) {

    /**
     * DiffCallback
     *
     * 2023-10-22 01:34:54 周日 上午
     * @author crowforkotlin
     */
    class DiffCallback: DiffUtil.ItemCallback<BookshelfNovelResults>() {
        override fun areItemsTheSame(oldItem: BookshelfNovelResults, newItem: BookshelfNovelResults): Boolean {
            return oldItem.mUuid == newItem.mUuid
        }

        override fun areContentsTheSame(oldItem: BookshelfNovelResults, newItem: BookshelfNovelResults): Boolean {
            return oldItem == newItem
        }
    }

    /**
     * Bookshelf Novel ViewHolder
     *
     * 2023-10-22 01:35:08 周日 上午
     * @author crowforkotlin
     */
    inner class BSViewHolder(binding: BookshelfFragmentRvBinding) : MangaXCoilViewHolder<BookshelfFragmentRvBinding>(binding) {

        init {
            initComponent(binding.loading, binding.loadingText, binding.image)
            binding.image.layoutParams.height = appComicCardHeight
            binding.image.setClickListener { onClick(getItem(absoluteAdapterPosition) ?: return@setClickListener) }
        }
        
        fun onBind(item: BookshelfNovelResults) {
            val novel = item.mNovel ?: return
            binding.time.text = novel.mDatetimeUpdated.orEmpty()
            mLifecycleScope.tryConvert(novel.mName.orEmpty(), binding.name::setText)
            loadCoverImage(novel.mCover.orEmpty())
        }
    }

    /**
     * onCreateVH
     *
     * 2023-10-22 01:35:24 周日 上午
     * @author crowforkotlin
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = BSViewHolder(BookshelfFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent,false))

    /**
     * onBindVH
     *
     * 2023-10-22 01:35:34 周日 上午
     * @author crowforkotlin
     */
    override fun onBindViewHolder(vh: BSViewHolder, position: Int) { vh.onBind(getItem(position) ?: return) }
}