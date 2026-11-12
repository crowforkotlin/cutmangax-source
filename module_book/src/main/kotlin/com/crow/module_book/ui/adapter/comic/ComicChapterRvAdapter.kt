package com.crow.module_book.ui.adapter.comic

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.ui.compose.ChapterItemCard
import com.crow.module_book.ui.compose.ChapterItemState

/**
 * 漫画章节列表适配器。
 *
 * 列表本身仍是 RecyclerView + ListAdapter（PagingData 风格的分页提交、DiffUtil 复用都还在），
 * 只有条目布局换成了 Compose：条目的字号、颜色、分隔线都跟着主题走，
 * 不必在 ViewHolder 里逐个 setTextColor，也不必再为"最后一项画底线"写 position 判断的视图操作。
 */
class ComicChapterRvAdapter(
    private var mClick: (ComicChapterResult) -> Unit
) : ListAdapter<ComicChapterResult, ComicChapterRvAdapter.VH>(
    object : DiffUtil.ItemCallback<ComicChapterResult>() {
        override fun areItemsTheSame(oldItem: ComicChapterResult, newItem: ComicChapterResult): Boolean {
            return oldItem.index == newItem.index
        }
        override fun areContentsTheSame(oldItem: ComicChapterResult, newItem: ComicChapterResult): Boolean {
            return newItem == oldItem
        }
    }) {

    /**
     * 条目状态。
     *
     * 用 Compose 的 MutableState 而不是给 ComposeView 每次绑定都重设 setContent：
     * 回收复用时只改状态即可触发重组，组合本身（主题、字体解析）可以留着。
     */
    inner class VH(val composeView: ComposeView) : RecyclerView.ViewHolder(composeView) {

        private var mState by mutableStateOf(ChapterItemState())

        init {
            // 列表项被回收时要跟着 ViewTree 的生命周期销毁组合，否则条目滚出屏幕后
            // 组合仍持有 ViewHolder 与图片/文本资源。
            composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            composeView.setContent {
                MangaXTheme {
                    ChapterItemCard(
                        state = mState,
                        onClick = {
                            val position = bindingAdapterPosition
                            if (position != RecyclerView.NO_POSITION) mClick(getItem(position))
                        },
                    )
                }
            }
        }

        fun onBind(comic: ComicChapterResult, position: Int) {
            mState = ChapterItemState(
                name = comic.name,
                time = comic.datetimeCreated.orEmpty(),
                // 只有"最近读到的这一话"标强调色，语义与原实现一致
                isRead = mChapterName != null && comic.name == mChapterName,
                showBottomDivider = position == itemCount - 1,
            )
        }
    }

    var mChapterName: String? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(ComposeView(parent.context))
    }

    override fun getItemCount(): Int = currentList.size

    override fun onBindViewHolder(vh: VH, position: Int) { vh.onBind(getItem(position), position) }

    fun snapshot() = currentList.toMutableList()
}
