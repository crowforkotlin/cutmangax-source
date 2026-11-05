package com.crow.module_home.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.appDp10
import com.crow.mangax.ui.adapter.MangaXColorAdapter
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_home.databinding.HomeFragmentSearchRvBinding
import com.crow.module_home.model.resp.search.comic_reuslt.SearchComicResult

class SearchAdapterComicRvAdapter(
    val mLifecycleScope: LifecycleCoroutineScope,
    val onClick: (SearchComicResult) -> Unit
) : PagingDataAdapter<SearchComicResult, SearchAdapterComicRvAdapter.MangaXLoadingViewHolder>(DiffCallback()),
    MangaXColorAdapter<SearchAdapterComicRvAdapter.MangaXLoadingViewHolder> {

    class DiffCallback: DiffUtil.ItemCallback<SearchComicResult>() {
        override fun areItemsTheSame(oldItem: SearchComicResult, newItem: SearchComicResult): Boolean {
            return oldItem.mPathWord == newItem.mPathWord
        }

        override fun areContentsTheSame(oldItem: SearchComicResult, newItem: SearchComicResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class MangaXLoadingViewHolder(binding: HomeFragmentSearchRvBinding) : MangaXCoilViewHolder<HomeFragmentSearchRvBinding>(binding) {

        init {
            initComponent(binding.loading, binding.loadingText, binding.image)
            val layoutParams = binding.image.layoutParams
            layoutParams.width = appComicCardWidth - appDp10
            layoutParams.height = appComicCardHeight
            binding.image.setClickListener { onClick(getItem(absoluteAdapterPosition) ?: return@setClickListener) }
        }
        fun onBind(item: SearchComicResult) {
            mLifecycleScope.tryConvert(item.mName.orEmpty(), binding.name::setText)
            binding.name.text = item.mName.orEmpty()
            binding.author.text = item.mAuthor.joinToString { it.mName.orEmpty() }
            binding.hot.text = formatHotValue(item.mPopular ?: 0)
            loadCoverImage(item.mImageUrl.orEmpty())
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MangaXLoadingViewHolder { return MangaXLoadingViewHolder(HomeFragmentSearchRvBinding.inflate(LayoutInflater.from(parent.context), parent,false)) }

    override fun onBindViewHolder(vh: MangaXLoadingViewHolder, position: Int) { vh.onBind(getItem(position) as SearchComicResult) }

    override fun setColor(vh: MangaXLoadingViewHolder, color: Int) {
        vh.binding.name.setTextColor(color)
        vh.binding.author.setTextColor(color)
        vh.binding.hot.setTextColor(color)
    }
}