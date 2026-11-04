package com.crow.module_book.ui.adapter.comic

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.setMargins
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.px2sp
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.tryConvert
import com.crow.module_book.R
import com.crow.module_book.databinding.BookFragmentChapterRvBinding
import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.shape.ShapeAppearanceModel
import kotlin.properties.Delegates
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_comic/src/main/kotlin/com/crow/module_comic/ui/adapter
 * @Time: 2023/3/15 16:42
 * @Author: CrowForKotlin
 * @Description: ComicInfoChapterRvAdapter
 * @formatter:on
 **************************/

class ComicChapterRvAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private var mClick: (ComicChapterResult) -> Unit
)  : ListAdapter<ComicChapterResult, ComicChapterRvAdapter.VH>(
    object : DiffUtil.ItemCallback<ComicChapterResult>() {
        override fun areItemsTheSame(oldItem: ComicChapterResult, newItem: ComicChapterResult): Boolean {
            return oldItem.index == newItem.index
        }
        override fun areContentsTheSame(oldItem: ComicChapterResult, newItem: ComicChapterResult): Boolean {
            return newItem == oldItem
        }
    }) {


    inner class VH(val binding: BookFragmentChapterRvBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            binding.root.setClickListener { mClick(getItem(absoluteAdapterPosition)) }
        }

        fun onBind(comic: ComicChapterResult, position: Int) {
            mLifecycleScope.tryConvert(comic.name, binding.name::setText)
            binding.time.text = comic.datetimeCreated
            if (mChapterName != null && comic.name == mChapterName!!) {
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

    var mChapterName: String? = null

    private var mBtSurfaceColor by Delegates.notNull<Int>()
    private var mBtTextColor by Delegates.notNull<Int>()
    private val mDimen10 by lazy { app.resources.getDimension(baseR.dimen.base_sp10) }
    private val mDimen10TextSize by lazy { app.px2sp(mDimen10) }
    private val mDimen0_5 by lazy { app.resources.getDimensionPixelSize(baseR.dimen.base_dp0_5) }
    private var mShapeAppearanceModel: ShapeAppearanceModel? = null
    private val mLayoutParams by lazy { FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.setMargins(app.resources.getDimensionPixelSize(baseR.dimen.base_dp4)) } }
    init {
        if (MangaXThemeExt.isDarkMode()) {
            mBtSurfaceColor = ContextCompat.getColor(app, mangaR.color.mangax_black)
            mBtTextColor = ContextCompat.getColor(app, android.R.color.white)
        } else {
            mBtSurfaceColor = ContextCompat.getColor(app, mangaR.color.mangax_white)
            mBtTextColor = ContextCompat.getColor(app, android.R.color.black)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(BookFragmentChapterRvBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun getItemCount(): Int = currentList.size

    override fun onBindViewHolder(vh: VH, position: Int) { vh.onBind(getItem(position), position) }

    private fun createMdButton(context: Context): MaterialButton {
        val button = MaterialButton(context)
        if (mShapeAppearanceModel == null) { mShapeAppearanceModel = button.shapeAppearanceModel.withCornerSize(app.resources.getDimension(baseR.dimen.base_dp7_5)) }
//        button.id = R.id.button
        button.layoutParams = mLayoutParams
        button.ellipsize = TextUtils.TruncateAt.END
        button.maxLines = 1
        button.textAlignment = View.TEXT_ALIGNMENT_CENTER
        button.textSize = mDimen10TextSize
        button.elevation = mDimen10
        button.shapeAppearanceModel = mShapeAppearanceModel!!
        button.strokeWidth = mDimen0_5
        button.setTypeface(null, Typeface.BOLD)
        button.setStrokeColorResource(mangaR.color.mangax_grey_400_40)
        return button
    }

    fun snapshot() = currentList.toMutableList()
}