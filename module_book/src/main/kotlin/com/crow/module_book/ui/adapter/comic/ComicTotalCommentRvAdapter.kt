package com.crow.module_book.ui.adapter.comic

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.placeholder
import coil3.request.target
import coil3.size.Scale
import com.crow.base.application.app
import com.crow.mangax.R.drawable.base_icon_app
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_book.databinding.BookComicCommentRvBinding
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResult

/**
 * ComicCommentRvAdapter
 *
 * 2024/3/3 21:08
 * @author crowforkotlin
 * @formatter:on
 */
class ComicTotalCommentRvAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private val onClick: (ComicTotalCommentResult) -> Unit,
) : PagingDataAdapter<ComicTotalCommentResult, ComicTotalCommentRvAdapter.VHX>(DiffCallback()) {
    /**
     * DiffCallback
     *
     * 2023-10-22 01:28:53 周日 上午
     * @author crowforkotlin
     */
    class DiffCallback : DiffUtil.ItemCallback<ComicTotalCommentResult>() {
        override fun areItemsTheSame(
            oldItem: ComicTotalCommentResult,
            newItem: ComicTotalCommentResult,
        ): Boolean = oldItem.mId == newItem.mId

        override fun areContentsTheSame(
            oldItem: ComicTotalCommentResult,
            newItem: ComicTotalCommentResult,
        ): Boolean = oldItem == newItem
    }

    /**
     * Bookshelf ViewHolder
     *
     * 2023-10-22 01:29:27 周日 上午
     * @author crowforkotlin
     */
    inner class VHX(
        binding: BookComicCommentRvBinding,
    ) : MangaXCoilViewHolder<BookComicCommentRvBinding>(binding) {
        init {
        }

        fun onBind(item: ComicTotalCommentResult) {
            val avatar = with(item.mUserAvatar) { if (this == null) null else getImageUrlByProxy(this) }

            app.imageLoader.enqueue(
                ImageRequest
                    .Builder(itemView.context)
                    .data(avatar)
                    .scale(Scale.FIT)
                    .placeholder(base_icon_app)
                    .decoderFactory { result, option, _ ->
                        Decoder {
                            DecodeResult(
                                image =
                                    BitmapFactory
                                        .decodeStream(
                                            result.source.source().inputStream(),
                                        ).toDrawable(option.context.resources)
                                        .asImage(),
                                false,
                            )
                        }
                    }.target(binding.icon)
                    .build(),
            )

            binding.name.text = item.mUserName
            binding.comment.text = item.mComment
            binding.commentTime.text = item.mCreateAt
        }
    }

    /**
     * onCreateVH
     *
     * 2023-10-22 01:29:37 周日 上午
     * @author crowforkotlin
     */
    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = VHX(
        BookComicCommentRvBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    /**
     * onBindVH
     *
     * 2023-10-22 01:29:46 周日 上午
     * @author crowforkotlin
     */
    override fun onBindViewHolder(
        vh: VHX,
        position: Int,
    ) {
        vh.onBind(getItem(position) ?: return)
    }
}
