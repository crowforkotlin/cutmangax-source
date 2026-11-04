package com.crow.module_book.ui.adapter.novel

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.BASE_ANIM_200L
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentChapterRvBinding
import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.properties.Delegates

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_comic/src/main/kotlin/com/crow/module_comic/ui/adapter
 * @Time: 2023/3/15 16:42
 * @Author: CrowForKotlin
 * @Description: ComicInfoChapterRvAdapter
 * @formatter:on
 **************************/

class NovelChapterRvAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private var mComic: MutableList<NovelChapterResult> = mutableListOf(),
    private var mDoOnTapChapter: (NovelChapterResult) -> Unit
) : RecyclerView.Adapter<NovelChapterRvAdapter.ViewHolder>() {

    var mChapterName: String? = null

    private var mBtSurfaceColor by Delegates.notNull<Int>()

    private var mBtTextColor by Delegates.notNull<Int>()

    private val mMutex = Mutex()

    init {
        if (MangaXThemeExt.isDarkMode()) {
            mBtSurfaceColor = ContextCompat.getColor(app, com.crow.mangax.R.color.mangax_black)
            mBtTextColor = ContextCompat.getColor(app, android.R.color.white)
        } else {
            mBtSurfaceColor = ContextCompat.getColor(app, com.crow.mangax.R.color.mangax_white)
            mBtTextColor = ContextCompat.getColor(app, android.R.color.black)
        }
    }

    inner class ViewHolder(val binding: BookFragmentChapterRvBinding) : RecyclerView.ViewHolder(binding.root) {
        fun onBind(novel: NovelChapterResult, position: Int) {
            mLifecycleScope.tryConvert(novel.name, binding.name::setText)
            binding.time.text = "--"
            if (mChapterName != null && novel.name == mChapterName!!) {
                binding.name.setTextColor(ContextCompat.getColor(itemView.context, R.color.book_blue))
                binding.time.setTextColor(ContextCompat.getColor(itemView.context, R.color.book_blue))
            } else {
                binding.name.setTextColor(mBtTextColor)
                binding.time.setTextColor(mBtTextColor)
            }
            when (position) {
                0 -> {
                    binding.diverTop.isVisible = true
                    binding.diverBottom.isInvisible = true
                }
                itemCount - 1 -> {
                    binding.diverTop.isVisible = true
                    binding.diverBottom.isVisible = true
                }
                else -> {
                    binding.diverTop.isVisible = true
                    binding.diverBottom.isInvisible = true
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(BookFragmentChapterRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { vh ->
            vh.itemView.setClickListener { mDoOnTapChapter(mComic[vh.absoluteAdapterPosition]) }
        }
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