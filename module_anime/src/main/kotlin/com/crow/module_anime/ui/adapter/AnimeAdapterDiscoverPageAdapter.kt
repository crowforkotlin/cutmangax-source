package com.crow.module_anime.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.ui.view.TooltipsView
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.ui.adapter.MangaXColorAdapter
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_anime.databinding.AnimeFragmentRvBinding
import com.crow.module_anime.model.resp.discover.DiscoverPageResult

class AnimeAdapterDiscoverPageAdapter(
    val mLifecycleScope: LifecycleCoroutineScope,
    val mDoOnTapComic: (DiscoverPageResult) -> Unit
) : PagingDataAdapter<DiscoverPageResult, AnimeAdapterDiscoverPageAdapter.MangaXLoadingViewHolder>(DiffCallback()),
    MangaXColorAdapter<AnimeAdapterDiscoverPageAdapter.MangaXLoadingViewHolder> {

    class DiffCallback : DiffUtil.ItemCallback<DiscoverPageResult>() {
        override fun areItemsTheSame(oldItem: DiscoverPageResult, newItem: DiscoverPageResult): Boolean {
            return oldItem.mName == newItem.mName
        }

        override fun areContentsTheSame(oldItem: DiscoverPageResult, newItem: DiscoverPageResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class MangaXLoadingViewHolder(binding: AnimeFragmentRvBinding) : MangaXCoilViewHolder<AnimeFragmentRvBinding>(binding) {
        init {
            initComponent(binding.loading, binding.loadingText, binding.image)

            binding.image.layoutParams.height = appComicCardHeight

            binding.card.setClickListener { mDoOnTapComic(getItem(absoluteAdapterPosition) ?: return@setClickListener) }

            binding.root.setClickListener { mDoOnTapComic(getItem(absoluteAdapterPosition) ?: return@setClickListener) }

            TooltipsView.showTipsWhenLongClick(binding.name)
        }
        fun onBind(item: DiscoverPageResult) {
            mLifecycleScope.tryConvert(item.mName, binding.name::setText)
            binding.hot.text = formatHotValue(item.mPopular)
            binding.time.text = item.mDatetimeUpdated
            loadCoverImage(item.mCover)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) : MangaXLoadingViewHolder {
        return MangaXLoadingViewHolder(AnimeFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(vh: MangaXLoadingViewHolder, position: Int) { vh.onBind(getItem(position) ?: return) }

    override fun setColor(vh: MangaXLoadingViewHolder, color: Int) {
        vh.binding.name.setTextColor(color)
        vh.binding.hot.setTextColor(color)
        vh.binding.time.setTextColor(color)
    }
}