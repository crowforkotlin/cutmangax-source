package com.crow.module_bookshelf.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_bookshelf.databinding.BookshelfFragmentRvBinding
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import kotlinx.coroutines.launch

class BookshelfRvAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private val onClick: (MangaAdapterBean) -> Unit
) : PagingDataAdapter<MangaAdapterBean, BookshelfRvAdapter.BSViewHolder>(DiffCallback()) {

    /**
     * DiffCallback
     *
     * 2023-10-22 01:28:53 周日 上午
     * @author crowforkotlin
     */
    class DiffCallback: DiffUtil.ItemCallback<MangaAdapterBean>() {
        override fun areItemsTheSame(oldItem: MangaAdapterBean, newItem: MangaAdapterBean): Boolean {
            return oldItem.mUuid == newItem.mUuid
        }

        override fun areContentsTheSame(oldItem: MangaAdapterBean, newItem: MangaAdapterBean): Boolean {
            return oldItem == newItem
        }
    }

    /**
     * Bookshelf ViewHolder
     *
     * 2023-10-22 01:29:27 周日 上午
     * @author crowforkotlin
     */
    inner class BSViewHolder(binding: BookshelfFragmentRvBinding) : MangaXCoilViewHolder<BookshelfFragmentRvBinding>(binding) {

        init {
            initComponent(binding.loading, binding.loadingText, binding.image)
            binding.image.layoutParams.height = appComicCardHeight
            binding.image.setClickListener { onClick(getItem(absoluteAdapterPosition) ?: return@setClickListener) }
        }

        fun onBind(item: MangaAdapterBean) {
            if (MangaXPreferencesConfig.mCopyToken.isNotEmpty()) {
                binding.imageNew.isInvisible = (item.mLastBrowerName == item.mLastChapterName)
            } else {
                binding.imageNew.isGone = true
            }
            loadCoverImage(item.mCover.orEmpty())
            mLifecycleScope.launch { binding.name.text = if (mChineseConvert) MangaXChineseConverter.convert(item.mName.orEmpty()) else item.mName.orEmpty() }
            binding.time.text = item.mDatetimeUpdated
        }
    }

    /**
     * onCreateVH
     *
     * 2023-10-22 01:29:37 周日 上午
     * @author crowforkotlin
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = BSViewHolder(BookshelfFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent,false))

    /**
     * onBindVH
     *
     * 2023-10-22 01:29:46 周日 上午
     * @author crowforkotlin
     */
    override fun onBindViewHolder(vh: BSViewHolder, position: Int) { vh.onBind(getItem(position) ?: return) }
}