package com.crow.module_book.ui.adapter.comic.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutGone
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.module_book.databinding.BookComicDoublePageRvBinding
import com.crow.module_book.databinding.BookComicLoadingHorizontalPageRvBinding
import com.crow.module_book.model.entity.comic.reader.DoublePageItem
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 双列模式适配器。
 *
 * 一面一个 item：两页并排、或一页居中（末页奇数 / 首页单独显示）。
 *
 * 尺寸不是「各占一半屏宽」，而是**按图片真实比例算出来再摆**：两页各自按
 * 「半屏宽 × 屏高」等比缩放，宽度相加正好贴合，所以两页之间没有黑缝、整行居中。
 * 这也是 JHenTai 用 `applyBoxFit` 逐张算尺寸的同一个思路。
 *
 * 绘制与缩放都交给 [com.crow.module_book.ui.view.comic.reader.DoublePageImageView]：
 * 一个 View 一次画两张图，所以两页之间不可能出现接缝，缩放也永远同步。
 */
class ComicPageDoubleAdapter(
    private val mLifecycleOwner: LifecycleOwner,
    /** 右到左阅读：同一面里靠前的那一页放在右边，与纸书翻页方向一致。 */
    private val isReverse: Boolean,
    private val onRetry: (uuid: String, isNext: Boolean) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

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
                                binding.loadingLeft.animateFadeIn().withEndAction {
                                    onRetry(item.mPrevUuid, false)
                                }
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
                                binding.loadingRight.animateFadeIn().withEndAction {
                                    onRetry(item.mNextUuid, true)
                                }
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
            // 空字符串表示这一侧加载失败；只有确实存在相邻章（uuid 非空）才给重试按钮，
            // 否则点到的是"没有上一话"那一侧，点了会拿空 uuid 去请求。
            if (prev.isEmpty() && item.mPrevUuid.isNotEmpty()) {
                if (binding.retryLeft.isGone) binding.retryLeft.animateFadeIn()
            } else {
                binding.textLeft.text = prev
            }
            if (next.isEmpty() && item.mNextUuid.isNotEmpty()) {
                if (binding.retryRight.isGone) binding.retryRight.animateFadeIn()
            } else {
                binding.textRight.text = next
            }
        }
    }

    inner class PageViewHolder(val binding: BookComicDoublePageRvBinding) : RecyclerView.ViewHolder(binding.root) {

        private var mLeftJob: Job? = null
        private var mRightJob: Job? = null
        /** 本面还有几页没加载完；归零才收起转圈。 */
        private var mPending = 0
        private var mLeftBitmap: Bitmap? = null
        private var mRightBitmap: Bitmap? = null

        fun onBind(item: DoublePageItem) {
            mLeftJob?.cancel()
            mRightJob?.cancel()
            mLeftBitmap = null
            mRightBitmap = null
            binding.spreadImage.resetZoom()
            binding.spreadImage.setBitmaps(null, null)
            binding.loading.isVisible = true

            val pages = item.mPages
            val first = pages.firstOrNull()
            val second = pages.getOrNull(1)
            // 右到左时靠前那页在右；只有一页时：首页单独显示的那一页放左边，
            // 其余单页（章节末页奇数）仍放右侧——与右到左的翻页顺序一致。
            val singleOnLeft = !isReverse || item.mChapterPagePos == 1
            val leftPage = when {
                pages.size >= 2 -> if (isReverse) second else first
                else -> if (singleOnLeft) first else null
            }
            val rightPage = when {
                pages.size >= 2 -> if (isReverse) first else second
                else -> if (singleOnLeft) null else first
            }
            mPending = pages.size

            loadSlot(leftPage?.mImageUrl, isLeft = true)
            loadSlot(rightPage?.mImageUrl, isLeft = false)
        }

        /** 解出一页的位图，两张都到齐后交给 DoublePageImageView 一次画完。 */
        private fun loadSlot(url: String?, isLeft: Boolean) {
            if (url.isNullOrEmpty()) {
                finishOne()
                return
            }
            val job = mLifecycleOwner.lifecycleScope.launch {
                val link = getImageUrlByProxy(getImageUrlByResolution(url))
                runCatching {
                    val result = SingletonImageLoader.get(app).execute(
                        ImageRequest.Builder(itemView.context)
                            .data(link)
                            .decoderFactory { r, option, _ ->
                                Decoder {
                                    DecodeResult(
                                        image = BitmapFactory.decodeStream(r.source.source().inputStream())
                                            .toDrawable(option.context.resources)
                                            .asImage(),
                                        false,
                                    )
                                }
                            }
                            .build(),
                    )
                    val bitmap = result.image?.toBitmap() ?: return@runCatching
                    if (isLeft) mLeftBitmap = bitmap else mRightBitmap = bitmap
                    binding.spreadImage.setBitmaps(mLeftBitmap, mRightBitmap)
                }
                finishOne()
            }
            if (isLeft) mLeftJob = job else mRightJob = job
        }

        /** 一页收尾：计数归零时收起转圈。 */
        private fun finishOne() {
            mPending = (mPending - 1).coerceAtLeast(0)
            if (mPending == 0) binding.loading.isGone = true
        }

        fun recycle() {
            mLeftJob?.cancel()
            mRightJob?.cancel()
            mLeftBitmap = null
            mRightBitmap = null
            binding.spreadImage.setBitmaps(null, null)
        }
    }
    private val mDiffCallback: DiffUtil.ItemCallback<Any> = object : DiffUtil.ItemCallback<Any>() {
        override fun areItemsTheSame(oldItem: Any, newItem: Any): Boolean {
            return if (oldItem is ReaderPageLoading && newItem is ReaderPageLoading) {
                newItem.mChapterID == oldItem.mChapterID
            } else if (oldItem is DoublePageItem && newItem is DoublePageItem) {
                oldItem.mChapterID == newItem.mChapterID && oldItem.mChapterPagePos == newItem.mChapterPagePos
            } else false
        }

        override fun areContentsTheSame(oldItem: Any, newItem: Any): Boolean = oldItem == newItem
    }

    private val mDiffer = AsyncListDiffer(this, mDiffCallback)

    private fun getItem(position: Int) = mDiffer.currentList[position]

    fun getCurrentList() = mDiffer.currentList

    fun submitList(contents: MutableList<Any>, runnable: Runnable) = mDiffer.submitList(contents) { runnable.run() }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            LOADING_VIEW -> PageLoadingVH(
                BookComicLoadingHorizontalPageRvBinding.inflate(LayoutInflater.from(parent.context), parent, false),
            )
            CONTENT_VIEW -> PageViewHolder(
                BookComicDoublePageRvBinding.inflate(LayoutInflater.from(parent.context), parent, false),
            )
            else -> error("unknow view type!")
        }
    }

    override fun getItemCount(): Int = mDiffer.currentList.size

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position)) {
            is DoublePageItem -> CONTENT_VIEW
            is ReaderPageLoading -> LOADING_VIEW
            else -> error("unknow view type!")
        }
    }

    override fun onViewRecycled(vh: RecyclerView.ViewHolder) {
        if (vh is PageViewHolder) vh.recycle()
        super.onViewRecycled(vh)
    }

    override fun onBindViewHolder(vh: RecyclerView.ViewHolder, position: Int) {
        when (vh) {
            is PageViewHolder -> vh.onBind(getItem(position) as DoublePageItem)
            is PageLoadingVH -> vh.onBind(getItem(position) as ReaderPageLoading)
        }
    }
}
