package com.crow.module_bookshelf.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_bookshelf.databinding.BookshelfFragmentRvBinding
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.ui.compose.BookshelfCard
import com.crow.module_bookshelf.ui.compose.BookshelfCardUiState

/**
 * 书架列表（漫画 / 小说共用）。
 *
 * 卡片本身是 Compose 的 [BookshelfCard]；分页与回收仍由 PagingDataAdapter 负责，
 * 这里只把条目数据翻译成 [BookshelfCardUiState]。
 */
class BookshelfRvAdapter(
    private val onClick: (MangaAdapterBean) -> Unit
) : PagingDataAdapter<MangaAdapterBean, BookshelfRvAdapter.BSViewHolder>(DiffCallback()) {

    class DiffCallback : DiffUtil.ItemCallback<MangaAdapterBean>() {
        override fun areItemsTheSame(oldItem: MangaAdapterBean, newItem: MangaAdapterBean): Boolean {
            return oldItem.mUuid == newItem.mUuid
        }

        override fun areContentsTheSame(oldItem: MangaAdapterBean, newItem: MangaAdapterBean): Boolean {
            return oldItem == newItem
        }
    }

    inner class BSViewHolder(binding: BookshelfFragmentRvBinding) : RecyclerView.ViewHolder(binding.root) {

        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: MangaAdapterBean? = null

        private var mState by mutableStateOf(BookshelfCardUiState())

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            binding.root.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            binding.root.setContent {
                MangaXTheme {
                    BookshelfCard(
                        state = mState,
                        onClick = { mItem?.let(onClick) },
                    )
                }
            }
        }

        fun onBind(item: MangaAdapterBean) {
            mItem = item
            // 未登录没有"已读"信息，角标一律不显示；登录后读过最新话的也不显示
            val showNew = MangaXPreferencesConfig.mCopyToken.isNotEmpty() &&
                item.mLastBrowerName != item.mLastChapterName
            mState = BookshelfCardUiState(
                name = item.mName.orEmpty(),
                time = item.mDatetimeUpdated.orEmpty(),
                cover = item.mCover.orEmpty(),
                showNew = showNew,
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BSViewHolder {
        return BSViewHolder(BookshelfFragmentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(vh: BSViewHolder, position: Int) {
        vh.onBind(getItem(position) ?: return)
    }
}
