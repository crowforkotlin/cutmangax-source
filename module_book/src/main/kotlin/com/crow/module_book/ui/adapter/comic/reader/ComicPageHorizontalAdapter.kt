
package com.crow.module_book.ui.adapter.comic.reader

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.IntRange
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.error
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.module_book.databinding.BookComicLoadingHorizontalPageRvBinding
import com.crow.module_book.databinding.BookComicPagerPageRvBinding
import com.crow.module_book.model.entity.comic.reader.ReaderLoading
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import com.crow.module_book.model.resp.comic_page.Content
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView


/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_comic/src/main/kotlin/com/crow/module_comic/ui/adapter
 * @Time: 2023/3/15 16:42
 * @Author: CrowForKotlin
 * @Description: ComicInfoChapterRvAdapter
 * @formatter:on
 **************************/
class ComicPageHorizontalAdapter(
    val mLifecycleOwner: LifecycleOwner,
    val onRetry: (uuid: String, isNext: Boolean) -> Unit) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val LOADING_VIEW = 0
        private const val CONTENT_VIEW = 1
    }

    inner class PageLoadingVH(val binding: BookComicLoadingHorizontalPageRvBinding) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.retryLeft.setClickListener {
                val item = getItem(absoluteAdapterPosition)
                if (item is ReaderPageLoading) {
                    binding.retryLeft.animateFadeOut()
                        .withEndAction(object : Runnable {
                            override fun run() {
                                binding.retryLeft.isGone = true
                                binding.loadingLeft.animateFadeIn() .withEndAction { onRetry(item.mPrevUuid, false) }
                            }
                        })
                }
            }
            binding.retryRight.setClickListener {
                val item = getItem(absoluteAdapterPosition)
                if (item is ReaderPageLoading) {
                    binding.retryRight.animateFadeOut()
                        .withEndAction(object : Runnable {
                            override fun run() {
                                binding.retryRight.isGone = true
                                binding.loadingRight.animateFadeIn() .withEndAction { onRetry(item.mNextUuid, true) }
                            }
                        })
                }
            }
        }

        fun onBind(item: ReaderPageLoading) {
            val prev = item.mPrevMessage
            val next = item.mNextMessage
            if (binding.loadingLeft.isVisible) binding.loadingLeft.animateFadeOutGone()
            if (binding.loadingRight.isVisible) binding.loadingRight.animateFadeOutGone()
            // 空串 = 这一侧加载失败（见 PagerLoader.obtainErrorPages）；非空就是正常文字。
            if (prev.isEmpty()) {
                if (binding.retryLeft.isGone) binding.retryLeft.animateFadeIn().withEndAction {
                    if (binding.textLeft.isVisible) binding.textLeft.animateFadeOutInVisibility()
                }
            } else {
                binding.textLeft.text = prev
                if (binding.textLeft.isInvisible) binding.textLeft.animateFadeIn().withEndAction {
                    if (binding.retryLeft.isVisible) binding.retryLeft.animateFadeOutGone()
                }
            }

            if (next.isEmpty()) {
                if (binding.retryRight.isGone) binding.retryRight.animateFadeIn().withEndAction {
                    if (binding.textRight.isVisible) binding.textRight.animateFadeOutInVisibility()
                }
            } else {
                binding.textRight.text = next
                if (binding.textRight.isInvisible) binding.textRight.animateFadeIn().withEndAction {
                    if (binding.retryRight.isVisible) binding.retryRight.animateFadeOutGone()
                }
            }
        }
    }

    inner class PageViewHolder(val binding: BookComicPagerPageRvBinding) : ComicViewHolderMangaX<BookComicPagerPageRvBinding>(mLifecycleOwner.lifecycleScope, binding) {

        private var mCurrentImage: String? = null

        init {
            initComponent(
                loading = binding.loading,
                loadingText = binding.loadingText,
                image = binding.image,
            )
            initImageListener {
                binding.image.apply {
                    resetScaleAndCenter()
                    minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_CUSTOM
                    maxScale = 2f * maxOf(
                        width / sWidth.toFloat(),
                        height / sHeight.toFloat(),
                    )
                }
            }
        }

        fun onBind(url: String) {
            loadPageImage(getImageUrlByProxy(url))
        }
    }

    private val mDiffCallback: DiffUtil.ItemCallback<Any> = object : DiffUtil.ItemCallback<Any>() {
        override fun areItemsTheSame(oldItem: Any, newItem: Any): Boolean {
            return if (oldItem is ReaderPageLoading && newItem is ReaderPageLoading) {
                newItem.mChapterID == oldItem.mChapterID
            } else if(oldItem is Content && newItem is Content) {
                oldItem.mImageUrl == newItem.mImageUrl
            } else false
        }

        override fun areContentsTheSame(oldItem: Any, newItem: Any): Boolean {
            return if (oldItem is ReaderLoading && newItem is ReaderLoading) {
                oldItem == newItem
            } else if (oldItem is Content && newItem is Content) {
                oldItem == newItem
            } else false
        }
    }

    private val mDiffer = AsyncListDiffer(this, mDiffCallback)

    private fun getItem(@IntRange(from = 0) position: Int) = mDiffer.currentList[position]

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            LOADING_VIEW -> PageLoadingVH(BookComicLoadingHorizontalPageRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            CONTENT_VIEW -> PageViewHolder(BookComicPagerPageRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            else -> error("unknow view type!")
        }
    }

    override fun onViewRecycled(vh: RecyclerView.ViewHolder) {
        if (vh is PageViewHolder) { vh.binding.image.recycle() }
        super.onViewRecycled(vh)
    }

    override fun getItemCount(): Int = mDiffer.currentList.size

    override fun getItemViewType(position: Int): Int {
        return when(getItem(position)) {
            is Content -> CONTENT_VIEW
            is ReaderPageLoading -> LOADING_VIEW
            else -> error("unknow view type!")
        }
    }

    override fun onBindViewHolder(vh: RecyclerView.ViewHolder, position: Int) {
        when(vh) {
            is PageViewHolder -> { vh.onBind(getImageUrlByResolution((getItem(position) as Content).mImageUrl)) }
            is PageLoadingVH -> { vh.onBind(getItem(position) as ReaderPageLoading) }
        }
    }

    fun getCurrentList() = mDiffer.currentList

    fun submitList(contents: MutableList<Any>, runnable: Runnable) = mDiffer.submitList(contents) { runnable.run() }

}