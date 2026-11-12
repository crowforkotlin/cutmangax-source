package com.crow.module_discover.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_discover.databinding.DiscoverFragmentRvBinding
import com.crow.module_discover.model.resp.comic_home.DiscoverComicHomeResult
import com.crow.module_discover.ui.compose.ComicCardUiState
import com.crow.module_discover.ui.compose.ComicListCard

/**
 * 发现页漫画列表。
 *
 * 卡片本身是 Compose 的 [ComicListCard]；分页、回收仍由 PagingDataAdapter 负责，
 * 所以这里只把条目数据翻译成 [ComicCardUiState]，不再持有任何 TextView 引用。
 */
class DiscoverComicAdapter(
    private val onClick: (DiscoverComicHomeResult) -> Unit
) : PagingDataAdapter<DiscoverComicHomeResult, DiscoverComicAdapter.ComicCardViewHolder>(DiffCallback()) {

    class DiffCallback : DiffUtil.ItemCallback<DiscoverComicHomeResult>() {
        override fun areItemsTheSame(oldItem: DiscoverComicHomeResult, newItem: DiscoverComicHomeResult): Boolean {
            return oldItem.mName == newItem.mName
        }

        override fun areContentsTheSame(oldItem: DiscoverComicHomeResult, newItem: DiscoverComicHomeResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class ComicCardViewHolder(binding: DiscoverFragmentRvBinding) : RecyclerView.ViewHolder(binding.root) {

        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: DiscoverComicHomeResult? = null

        private var mState by mutableStateOf(ComicCardUiState())

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            binding.root.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            binding.root.setContent {
                MangaXTheme {
                    ComicListCard(
                        state = mState,
                        onClick = { mItem?.let(onClick) },
                    )
                }
            }
        }

        fun onBind(item: DiscoverComicHomeResult) {
            mItem = item
            mState = ComicCardUiState(
                name = item.mName.orEmpty(),
                hot = formatHotValue(item.mPopular),
                time = item.mDatetimeUpdated.orEmpty(),
                cover = item.mImageUrl.orEmpty(),
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ComicCardViewHolder {
        return ComicCardViewHolder(
            DiscoverFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(vh: ComicCardViewHolder, position: Int) {
        vh.onBind(getItem(position) ?: return)
    }
}
