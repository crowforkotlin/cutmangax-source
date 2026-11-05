package com.crow.module_discover.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.ui.view.TooltipsView
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.mangax.ui.adapter.MangaXColorAdapter
import com.crow.module_discover.databinding.DiscoverFragmentRvBinding
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import kotlinx.coroutines.Job

class DiscoverComicAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private val onClick: (DiscoverComicHomeResult) -> Unit
) : PagingDataAdapter<DiscoverComicHomeResult, DiscoverComicAdapter.MangaXLoadingViewHolder>(DiffCallback()),
    MangaXColorAdapter<DiscoverComicAdapter.MangaXLoadingViewHolder> {

    class DiffCallback : DiffUtil.ItemCallback<DiscoverComicHomeResult>() {
        override fun areItemsTheSame(oldItem: DiscoverComicHomeResult, newItem: DiscoverComicHomeResult): Boolean {
            return oldItem.mName == newItem.mName
        }

        override fun areContentsTheSame(oldItem: DiscoverComicHomeResult, newItem: DiscoverComicHomeResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class MangaXLoadingViewHolder(binding: DiscoverFragmentRvBinding) : MangaXCoilViewHolder<DiscoverFragmentRvBinding>(binding) {

        private var mConvertJob: Job? = null

        init {
            initComponent(binding.loading, binding.loadingText, binding.image)

            binding.image.layoutParams.height = appComicCardHeight

            binding.card.setClickListener { onClick(getItem(absoluteAdapterPosition) ?: return@setClickListener) }

            binding.root.setClickListener { onClick(getItem(absoluteAdapterPosition) ?: return@setClickListener) }

            TooltipsView.showTipsWhenLongClick(binding.name)
        }

        fun onBind(item: DiscoverComicHomeResult) {
            loadCoverImage(item.mImageUrl.orEmpty())
            mConvertJob?.cancel()
            mConvertJob = mLifecycleScope.tryConvert(item.mName.orEmpty(), binding.name::setText)
            binding.author.text = item.mAuthor.joinToString { it.mName.orEmpty() }
            binding.hot.text = formatHotValue(item.mPopular)
            binding.time.text = item.mDatetimeUpdated.orEmpty()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) : MangaXLoadingViewHolder {
        return MangaXLoadingViewHolder(DiscoverFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(vh: MangaXLoadingViewHolder, position: Int) {
        vh.onBind(getItem(position) ?: return)
    }

    override fun setColor(vh: MangaXLoadingViewHolder, color: Int) {
        vh.binding.name.setTextColor(color)
        vh.binding.author.setTextColor(color)
        vh.binding.hot.setTextColor(color)
        vh.binding.time.setTextColor(color)
    }
}