package com.crow.module_discover.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.appDp10
import com.crow.mangax.ui.adapter.MangaXColorAdapter
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_discover.databinding.DiscoverFragmentRvBinding
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult

class DiscoverNovelAdapterAdapter(
    inline val mDoOnTapComic: (DiscoverNovelHomeResult) -> Unit
) : PagingDataAdapter<DiscoverNovelHomeResult, DiscoverNovelAdapterAdapter.ViewHolder>(DiffCallback())
    , MangaXColorAdapter<DiscoverNovelAdapterAdapter.ViewHolder> {

    class DiffCallback : DiffUtil.ItemCallback<DiscoverNovelHomeResult>() {
        override fun areItemsTheSame(oldItem: DiscoverNovelHomeResult, newItem: DiscoverNovelHomeResult): Boolean {
            return oldItem.mName == newItem.mName
        }

        override fun areContentsTheSame(oldItem: DiscoverNovelHomeResult, newItem: DiscoverNovelHomeResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class ViewHolder(binding: DiscoverFragmentRvBinding) : MangaXCoilViewHolder<DiscoverFragmentRvBinding>(binding) {
        init {
            initComponent(binding.loading, binding.loadingText, binding.image)
            val layoutParams = binding.image.layoutParams
            layoutParams.width = appComicCardWidth - appDp10
            layoutParams.height = appComicCardHeight
            binding.card.setClickListener {
                mDoOnTapComic(getItem(absoluteAdapterPosition) ?: return@setClickListener)
            }
        }

        fun onBind(item: DiscoverNovelHomeResult) {
            binding.name.text = item.mName.orEmpty()
            binding.author.text = item.mAuthor.joinToString { it.mName.orEmpty() }
            binding.hot.text = formatHotValue(item.mPopular)
            binding.time.text = item.mDatetimeUpdated.orEmpty().orEmpty()
            loadCoverImage(item.mImageUrl.orEmpty())
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) : ViewHolder { return ViewHolder(DiscoverFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)) }

    override fun onBindViewHolder(vh: ViewHolder, position: Int) { vh.onBind(getItem(position) ?: return) }

    override fun setColor(vh: ViewHolder, color: Int) {
        vh.binding.name.setTextColor(color)
        vh.binding.author.setTextColor(color)
        vh.binding.time.setTextColor(color)
        vh.binding.hot.setTextColor(color)
    }
}
