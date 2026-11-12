package com.crow.module_home.ui.adapter

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_home.model.resp.search.novel_result.SearchNovelResult
import com.crow.module_home.ui.compose.SearchCardUiState
import com.crow.module_home.ui.compose.SearchListItem

/**
 * 搜索结果（轻小说）列表。
 *
 * 与漫画列表共用同一份 Compose 卡片（[SearchListItem]），只是数据模型不同。
 */
class SearchAdapterNovelRvAdapter(
    private val onClick: (SearchNovelResult) -> Unit
) : PagingDataAdapter<SearchNovelResult, SearchAdapterNovelRvAdapter.MangaXLoadingViewHolder>(DiffCallback()) {

    class DiffCallback : DiffUtil.ItemCallback<SearchNovelResult>() {
        override fun areItemsTheSame(oldItem: SearchNovelResult, newItem: SearchNovelResult): Boolean {
            return oldItem.mPathWord == newItem.mPathWord
        }

        override fun areContentsTheSame(oldItem: SearchNovelResult, newItem: SearchNovelResult): Boolean {
            return oldItem == newItem
        }
    }

    inner class MangaXLoadingViewHolder(val composeView: ComposeView) : RecyclerView.ViewHolder(composeView) {

        /** 当前条目：点击时用它，避免回收期间 absoluteAdapterPosition 失效 */
        private var mItem: SearchNovelResult? = null

        private var mState by mutableStateOf(SearchCardUiState())

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            composeView.setContent {
                MangaXTheme {
                    SearchListItem(
                        state = mState,
                        onClick = { mItem?.let(onClick) },
                    )
                }
            }
        }

        fun onBind(item: SearchNovelResult) {
            mItem = item
            mState = SearchCardUiState(
                name = item.mName,
                author = item.mAuthor.joinToString { it.mName },
                hot = formatHotValue(item.mPopular ?: 0),
                cover = item.mImageUrl,
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MangaXLoadingViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        return MangaXLoadingViewHolder(composeView)
    }

    override fun onBindViewHolder(vh: MangaXLoadingViewHolder, position: Int) {
        vh.onBind(getItem(position) ?: return)
    }
}
