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
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.module_book.databinding.BookComicDoublePageRvBinding
import com.crow.module_book.databinding.BookComicLoadingHorizontalPageRvBinding
import com.crow.module_book.model.entity.comic.reader.DoublePageItem
import com.crow.module_book.model.entity.comic.reader.ReaderPageLoading
import kotlinx.coroutines.Job
import okhttp3.HttpUrl.Companion.toHttpUrl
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

        /**
         * 每次绑定自增。异步加载回来时先比对世代号，不是当前这一面就丢弃。
         *
         * 原来只靠 mPending 计数：快速翻页时上一面的任务还在跑，它们的 finishOne()
         * 会把当前面的计数减掉，于是要么转圈提前消失、要么永远不消失
         * （图片已经画出来了、圈还挂在上面）。
         */
        private var mGeneration = 0

        /**
         * 本面各页已下载字节 / 总字节。
         *
         * 百分比按两页**总字节**合并算（Σ已读 / Σ总长），而不是各页百分比取最小：
         * 两页大小差很多时（一页 200KB、一页 2MB），取最小会让数字长时间停在 0 附近，
         * 与实际还剩多少不符。合并后单调递增，也不会在两页之间来回跳。
         */
        private val mBytes: MutableMap<String, LongArray> = mutableMapOf()

        /** 各页是否已下载完成；只有两页都完成才允许显示 100%。 */
        private val mDone: MutableMap<String, Boolean> = mutableMapOf()

        /**
         * 已经显示出去的百分比。
         *
         * 只增不减：两页的进度事件是交错到达的，分母（总字节）会先小后大，
         * 直接显示算出来的值就会出现 100% → 80% → 100% 这种回跳。
         */
        private var mDisplayed = 0

        /** 已注册的进度监听，换面/回收时要逐个摘掉，否则工厂表会越积越大。 */
        private val mFactories: MutableList<MangaXProgressFactory> = mutableListOf()

        fun onBind(item: DoublePageItem) {
            mGeneration++
            mLeftJob?.cancel()
            mRightJob?.cancel()
            mLeftBitmap = null
            mRightBitmap = null
            releaseProgress()
            binding.spreadImage.resetZoom()
            binding.spreadImage.setBitmaps(null, null)
            binding.loading.isVisible = true
            binding.loadingText.isVisible = true
            binding.loadingText.text = MangaXProgressFactory.PERCENT_0
            mDisplayed = 0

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
            // 只统计真的要去下载的那几页。
            //
            // 原来写的是 mPending = pages.size，但 loadSlot 一定会被调用两次
            // （另一侧传 null），null 那侧也会走一次 finishOne：单页展开时
            // pages.size 是 1，null 侧一收就把计数清零，于是圈和百分比立刻被收掉，
            // 真正那一页还在下载——表现就是"首页单独显示时没有进度条"。
            val slotCount = (if (leftPage != null) 1 else 0) + (if (rightPage != null) 1 else 0)
            mPending = slotCount
            if (slotCount == 0) {
                binding.loading.isGone = true
                binding.loadingText.isGone = true
            } else {
                loadSlot(leftPage?.mImageUrl, isLeft = true)
                loadSlot(rightPage?.mImageUrl, isLeft = false)
            }
        }

        /** 解出一页的位图，两张都到齐后交给 DoublePageImageView 一次画完。 */
        private fun loadSlot(url: String?, isLeft: Boolean) {
            val generation = mGeneration
            // 这一侧没有页：不参与计数（计数只加在真正要下载的页上）
            if (url.isNullOrEmpty()) return
            val link = getImageUrlByProxy(getImageUrlByResolution(url))
            registerProgress(link)
            val job = mLifecycleOwner.lifecycleScope.launch {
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
                    // 回来时这一面可能已经被翻走/回收，别把旧图盖到新面上
                    if (generation != mGeneration) return@runCatching
                    if (isLeft) mLeftBitmap = bitmap else mRightBitmap = bitmap
                }
                finishOne(generation)
            }
            if (isLeft) mLeftJob = job else mRightJob = job
        }

        /**
         * 一页收尾：两页都到齐才一次性画出来并收圈。
         *
         * 原来每页到达就 setBitmaps，于是半面已经画出来、圈还挂在图中间；
         * 现在两页齐了才画，圈与内容不会同时出现在画面上。
         */
        private fun finishOne(generation: Int) {
            if (generation != mGeneration) return
            mPending = (mPending - 1).coerceAtLeast(0)
            if (mPending > 0) return
            binding.spreadImage.setBitmaps(mLeftBitmap, mRightBitmap)
            binding.loading.isGone = true
            binding.loadingText.isGone = true
            releaseProgress()
        }

        /** 给一页注册下载进度；圈里的数字由两页合并得出。 */
        private fun registerProgress(link: String) {
            val key = runCatching { link.toHttpUrl().toString() }.getOrDefault(link)
            mBytes[key] = longArrayOf(0L, 0L)
            mDone[key] = false
            mFactories += MangaXProgressFactory.createProgressListener(key) { url, isComplete, _, bytesRead, totalBytes ->
                mBytes[url] = longArrayOf(bytesRead, if (totalBytes > 0L) totalBytes else bytesRead)
                mDone[url] = isComplete
                val allDone = mDone.isNotEmpty() && mDone.values.all { it }
                val total = mBytes.values.sumOf { it[1] }
                val read = mBytes.values.sumOf { it[0] }
                val raw = when {
                    allDone -> 100
                    total > 0L -> (read * 100 / total).toInt().coerceIn(0, 99)
                    else -> 0
                }
                if (raw > mDisplayed) {
                    mDisplayed = raw
                    binding.loading.setProgressCompat(mDisplayed, true)
                    binding.loadingText.text = MangaXProgressFactory.formateProgress(mDisplayed)
                }
            }
        }

        /** 摘掉本面注册的进度监听，避免工厂表里留下指向已回收 ViewHolder 的引用。 */
        private fun releaseProgress() {
            mFactories.forEach { it.removeProgressListener().remove() }
            mFactories.clear()
            mBytes.clear()
            mDone.clear()
        }

        fun recycle() {
            mGeneration++
            releaseProgress()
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
