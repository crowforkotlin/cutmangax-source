package com.crow.mangax.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.paging.LoadState
import androidx.paging.LoadStateAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.databinding.BasePagingFooterRetryBinding
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.tools.extensions.appComicCardHeight

class MangaXLoadStateAdapter(
    private val doOnRetry: () -> Unit,
) : LoadStateAdapter<MangaXLoadStateAdapter.LoadStateViewHolder>() {
    inner class LoadStateViewHolder(
        val binding: BasePagingFooterRetryBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(loadState: LoadState) {
            binding.loading.isVisible = loadState is LoadState.Loading
            binding.retry.isVisible = loadState is LoadState.Error
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        loadState: LoadState,
    ): LoadStateViewHolder =
        LoadStateViewHolder(BasePagingFooterRetryBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { vh ->
            vh.binding.root.layoutParams.height = appComicCardHeight / 2
            vh.binding.retry.setClickListener { doOnRetry() }
        }

    override fun onBindViewHolder(
        holder: LoadStateViewHolder,
        loadState: LoadState,
    ) = holder.bind(loadState)
}
