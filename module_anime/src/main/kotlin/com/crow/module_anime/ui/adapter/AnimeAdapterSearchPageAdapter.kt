package com.crow.module_anime.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.ui.view.TooltipsView
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.mangax.ui.adapter.MangaXColorAdapter
import com.crow.module_anime.databinding.AnimeFragmentSearchRvBinding
import com.crow.module_anime.model.resp.search.SearchResult

class AnimeAdapterSearchPageAdapter(
    val mOnClick: (SearchResult) -> Unit,
) : PagingDataAdapter<SearchResult, AnimeAdapterSearchPageAdapter.MangaXLoadingViewHolder>(DiffCallback()),
    MangaXColorAdapter<AnimeAdapterSearchPageAdapter.MangaXLoadingViewHolder> {
    class DiffCallback : DiffUtil.ItemCallback<SearchResult>() {
        override fun areItemsTheSame(
            oldItem: SearchResult,
            newItem: SearchResult,
        ): Boolean = oldItem.mName == newItem.mName

        override fun areContentsTheSame(
            oldItem: SearchResult,
            newItem: SearchResult,
        ): Boolean = oldItem == newItem
    }

    inner class MangaXLoadingViewHolder(
        binding: AnimeFragmentSearchRvBinding,
    ) : MangaXCoilViewHolder<AnimeFragmentSearchRvBinding>(binding) {
        init {
            initComponent(binding.loading, binding.loadingText, binding.image)
        }

        fun onBind(item: SearchResult) {
            loadCoverImage(item.mCover)
            binding.name.text = item.mName
            binding.hot.text = formatHotValue(item.mPopular)
            binding.time.text = item.mYears
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): MangaXLoadingViewHolder {
        val binding = AnimeFragmentSearchRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return MangaXLoadingViewHolder(binding).also { vh ->

            vh.binding.image.layoutParams.apply {
                height = appComicCardHeight
                width = appComicCardWidth
            }

            vh.binding.card.setClickListener {
                mOnClick(getItem(vh.absoluteAdapterPosition) ?: return@setClickListener)
            }

            vh.binding.root.setClickListener {
                mOnClick(getItem(vh.absoluteAdapterPosition) ?: return@setClickListener)
            }

            TooltipsView.showTipsWhenLongClick(vh.binding.name)
        }
    }

    override fun onBindViewHolder(
        vh: MangaXLoadingViewHolder,
        position: Int,
    ) {
        vh.onBind(getItem(position) ?: return)
    }

    override fun setColor(
        vh: MangaXLoadingViewHolder,
        color: Int,
    ) {
        vh.binding.name.setTextColor(color)
        vh.binding.hot.setTextColor(color)
        vh.binding.time.setTextColor(color)
    }
}
