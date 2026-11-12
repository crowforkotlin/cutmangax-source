package com.crow.module_book.ui.adapter.novel

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.BASE_ANIM_200L
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import com.crow.module_book.ui.compose.ChapterItemCard
import com.crow.module_book.ui.compose.ChapterItemState
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 轻小说卷（章节）列表适配器。
 *
 * 仍然是 RecyclerView.Adapter：卷列表用"逐项插入"的动画替换整表（[doNotify]），
 * 这一点和 PagingData 不同，换成 Compose 列表会丢掉这个渐进动画。
 * 只有条目内容搬进了 Compose（[ChapterItemCard]）。
 */
class NovelChapterRvAdapter(
    private var mComic: MutableList<NovelChapterResult> = mutableListOf(),
    private var mDoOnTapChapter: (NovelChapterResult) -> Unit
) : RecyclerView.Adapter<NovelChapterRvAdapter.ViewHolder>() {

    var mChapterName: String? = null

    private val mMutex = Mutex()

    inner class ViewHolder(val composeView: ComposeView) : RecyclerView.ViewHolder(composeView) {

        private var mState by mutableStateOf(ChapterItemState())

        init {
            // 回收时随 ViewTree 销毁组合；条目里没有图片，但章节名要做简繁转换，
            // 留着组合会继续持有协程与转换结果。
            composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            composeView.setContent {
                MangaXTheme {
                    ChapterItemCard(
                        state = mState,
                        onClick = {
                            val position = bindingAdapterPosition
                            if (position != RecyclerView.NO_POSITION) mDoOnTapChapter(mComic[position])
                        },
                    )
                }
            }
        }

        fun onBind(novel: NovelChapterResult, position: Int) {
            mState = ChapterItemState(
                name = novel.name,
                // 卷没有发布时间，旧实现同样固定显示 "--"
                time = "--",
                isRead = mChapterName != null && novel.name == mChapterName,
                showBottomDivider = position == itemCount - 1,
            )
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ComposeView(parent.context))
    }

    override fun getItemCount(): Int = mComic.size

    override fun onBindViewHolder(vh: ViewHolder, position: Int) {
        vh.onBind(mComic[position], position)
    }

    suspend fun doNotify(newDataResult: MutableList<NovelChapterResult>, delayMs: Long = 1L) {
        mMutex.withLock {
            val isCountSame = itemCount == newDataResult.size
            if (isCountSame) mComic = newDataResult
            else if(itemCount != 0) {
                notifyItemRangeRemoved(0, itemCount)
                mComic.clear()
                delay(BASE_ANIM_200L)
            }
            newDataResult.forEachIndexed { index, data ->
                if (!isCountSame) {
                    mComic.add(data)
                    notifyItemInserted(index)
                } else notifyItemChanged(index)
                delay(delayMs)
            }
        }
    }
}
