package com.crow.module_main.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.tools.extensions.fixEncodingIfNeeded
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.databinding.MainHistoryRvBinding
import com.crow.module_main.model.resp.comic_history.ComicHistoryResult
import com.crow.module_main.ui.compose.history.HistoryCard
import com.crow.module_main.ui.compose.history.HistoryCardUiState
import com.crow.module_book.R as bookR

/**
 * 浏览历史 - 漫画列表。
 *
 * 卡片本身是 Compose 的 [HistoryCard]；分页与回收仍由 PagingDataAdapter 负责，
 * 这里只把条目翻译成 [HistoryCardUiState]。简繁转换在卡片内部做。
 */
class ComicHistoryListAdapter(
    private val onClick: (name: String, pathword: String) -> Unit,
) : PagingDataAdapter<ComicHistoryResult, ComicHistoryListAdapter.HistoryVHX>(DiffCallback()) {

    inner class HistoryVHX(binding: MainHistoryRvBinding) : RecyclerView.ViewHolder(binding.root) {

        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: ComicHistoryResult? = null

        private var mState by mutableStateOf(HistoryCardUiState())

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            binding.root.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            binding.root.setContent {
                MangaXTheme {
                    HistoryCard(
                        state = mState,
                        onClick = {
                            mItem?.mComic?.let { onClick(it.mName, it.mPathWord) }
                        },
                    )
                }
            }
        }

        fun onBind(item: ComicHistoryResult) {
            mItem = item
            val context = itemView.context
            val comic = item.mComic
            mState = HistoryCardUiState(
                name = comic.mName,
                author = context.getString(bookR.string.book_author, comic.mAuthor.joinToString { it.mName }),
                hot = context.getString(bookR.string.book_hot, formatHotValue(comic.mPopular)),
                time = context.getString(bookR.string.book_update, comic.mDatetimeUpdated.orEmpty()),
                readed = context.getString(
                    bookR.string.book_readed_chapter,
                    fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                ),
                lastest = context.getString(bookR.string.book_new_chapter, comic.mLastChapterName.orEmpty()),
                cover = comic.mCover.orEmpty(),
            )
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<ComicHistoryResult>() {
        override fun areItemsTheSame(oldItem: ComicHistoryResult, newItem: ComicHistoryResult): Boolean {
            return oldItem.mComic == newItem.mComic
        }

        override fun areContentsTheSame(oldItem: ComicHistoryResult, newItem: ComicHistoryResult): Boolean {
            return oldItem == newItem
        }
    }

    override fun onBindViewHolder(holder: HistoryVHX, position: Int) {
        holder.onBind(getItem(position) ?: return)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryVHX {
        return HistoryVHX(MainHistoryRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }
}
