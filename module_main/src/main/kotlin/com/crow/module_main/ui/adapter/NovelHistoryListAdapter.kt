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
import com.crow.module_main.model.resp.novel_history.NovelHistoryResult
import com.crow.module_main.ui.compose.history.HistoryCard
import com.crow.module_main.ui.compose.history.HistoryCardUiState
import com.crow.module_book.R as bookR

/**
 * 浏览历史 - 轻小说列表。
 *
 * 与漫画列表共用同一份 Compose 卡片（[HistoryCard]），只是数据模型不同。
 */
class NovelHistoryListAdapter(
    private val onClick: (name: String, pathword: String) -> Unit,
) : PagingDataAdapter<NovelHistoryResult, NovelHistoryListAdapter.HistoryVHX>(DiffCallback()) {

    inner class HistoryVHX(binding: MainHistoryRvBinding) : RecyclerView.ViewHolder(binding.root) {

        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: NovelHistoryResult? = null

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
                            mItem?.mBook?.let { onClick(it.mName, it.mPathWord) }
                        },
                    )
                }
            }
        }

        fun onBind(item: NovelHistoryResult) {
            mItem = item
            val context = itemView.context
            val novel = item.mBook
            mState = HistoryCardUiState(
                name = novel.mName.orEmpty(),
                author = context.getString(bookR.string.book_author, novel.mAuthor.joinToString { it.mName }),
                hot = context.getString(bookR.string.book_hot, formatHotValue(novel.mPopular)),
                time = context.getString(bookR.string.book_update, novel.mDatetimeUpdated.orEmpty()),
                readed = context.getString(
                    bookR.string.book_readed_chapter,
                    fixEncodingIfNeeded(item.mLastChapterName.orEmpty()),
                ),
                lastest = context.getString(bookR.string.book_new_chapter, novel.mLastChapterName.orEmpty()),
                cover = novel.mCover.orEmpty(),
            )
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<NovelHistoryResult>() {
        override fun areItemsTheSame(oldItem: NovelHistoryResult, newItem: NovelHistoryResult): Boolean {
            return oldItem.mBook == newItem.mBook
        }

        override fun areContentsTheSame(oldItem: NovelHistoryResult, newItem: NovelHistoryResult): Boolean {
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
