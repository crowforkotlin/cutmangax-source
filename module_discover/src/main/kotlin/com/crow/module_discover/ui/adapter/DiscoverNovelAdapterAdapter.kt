package com.crow.module_discover.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.card.ComicCardUiState
import com.crow.mangax.ui.compose.card.ComicListCard
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_discover.databinding.DiscoverFragmentRvBinding
import com.crow.module_discover.model.resp.novel_home.DiscoverNovelHomeResult

/**
 * 发现页小说列表。
 *
 * 与漫画列表共用同一份 Compose 卡片（[ComicListCard]），只是数据模型不同。
 */
class DiscoverNovelAdapterAdapter(
    private val mDoOnTapComic: (DiscoverNovelHomeResult) -> Unit,
) : PagingDataAdapter<DiscoverNovelHomeResult, DiscoverNovelAdapterAdapter.ViewHolder>(DiffCallback()) {
    class DiffCallback : DiffUtil.ItemCallback<DiscoverNovelHomeResult>() {
        override fun areItemsTheSame(
            oldItem: DiscoverNovelHomeResult,
            newItem: DiscoverNovelHomeResult,
        ): Boolean = oldItem.mName == newItem.mName

        override fun areContentsTheSame(
            oldItem: DiscoverNovelHomeResult,
            newItem: DiscoverNovelHomeResult,
        ): Boolean = oldItem == newItem
    }

    inner class ViewHolder(
        binding: DiscoverFragmentRvBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: DiscoverNovelHomeResult? = null

        private var mState by mutableStateOf(ComicCardUiState())

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            binding.root.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            binding.root.setContent {
                MangaXTheme {
                    ComicListCard(
                        state = mState,
                        onClick = { mItem?.let(mDoOnTapComic) },
                    )
                }
            }
        }

        fun onBind(item: DiscoverNovelHomeResult) {
            mItem = item
            mState =
                ComicCardUiState(
                    name = item.mName.orEmpty(),
                    hot = formatHotValue(item.mPopular),
                    time = item.mDatetimeUpdated.orEmpty(),
                    cover = item.mImageUrl.orEmpty(),
                )
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(DiscoverFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(
        vh: ViewHolder,
        position: Int,
    ) {
        vh.onBind(getItem(position) ?: return)
    }
}
