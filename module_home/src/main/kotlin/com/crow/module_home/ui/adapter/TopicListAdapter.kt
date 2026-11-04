package com.crow.module_home.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import com.crow.base.R
import com.crow.base.application.app
import com.crow.base.tools.extensions.getColorStateListFromAttr
import com.crow.mangax.tools.extensions.appComicCardHeight
import com.crow.mangax.tools.extensions.appComicCardWidth
import com.crow.mangax.tools.extensions.formatHotValue
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.px2sp
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.adapter.MangaXCoilViewHolder
import com.crow.module_home.databinding.HomeTopicRvBinding
import com.crow.module_home.model.resp.topic.TopicResult
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_main.ui.adapter
 * @Time: 2023/10/3 18:39
 * @Author: CrowForKotlin
 * @Description: HistoryListAdapter
 * @formatter:on
 **************************/
class TopicListAdapter(
    private val mLifecycleScope: LifecycleCoroutineScope,
    private val onClick: (name: String, pathword: String) -> Unit
) : PagingDataAdapter<TopicResult, TopicListAdapter.HistoryVHX>(DiffCallback()) {

    private val mChipTextSize = app.px2sp(app.resources.getDimension(R.dimen.base_sp12))

    inner class HistoryVHX(binding: HomeTopicRvBinding) : MangaXCoilViewHolder<HomeTopicRvBinding>(binding) {

        private val mChipColor = itemView.context.getColorStateListFromAttr(com.google.android.material.R.attr.chipBackgroundColor)

        init {
            initComponent(binding.loading, binding.loadingText, binding.image)

            binding.card.layoutParams.apply {
                width = appComicCardWidth
                height = appComicCardHeight
            }

            binding.card.updateLayoutParams<ConstraintLayout.LayoutParams> {
                height = (width * 1.25).toInt()
            }
            itemView.setClickListener { (getItem(absoluteAdapterPosition) ?: return@setClickListener).apply { onClick(mName, mPathWord) } }
        }

        fun onBind(item: TopicResult) {
            if (mChineseConvert) {
                mLifecycleScope.launch {
                    binding.chipGroup.removeAllViews()
                    item.mTheme.forEach {
                        val chip = Chip(itemView.context)
                        chip.chipBackgroundColor = mChipColor
                        chip.text = MangaXChineseConverter.convert(it.mName)
                        chip.textSize = mChipTextSize
                        binding.chipGroup.addView(chip)
                    }
                    binding.name.text = MangaXChineseConverter.convert(item.mName)
                }
            } else {
                binding.chipGroup.removeAllViews()
                item.mTheme.forEach {
                    val chip = Chip(itemView.context)
                    chip.chipBackgroundColor = mChipColor
                    chip.text = it.mName
                    chip.textSize = mChipTextSize
                    binding.chipGroup.addView(chip)
                }
                binding.name.text = item.mName
            }
            binding.author.text = item.mAuthor.joinToString { it.mName }
            binding.hot.text = formatHotValue(item.mPopular)
            loadCoverImage(item.mCover)
        }
    }

    /**
     * DiffCallback
     *
     * 2023-11-01 00:05:03 周三 上午
     * @author crowforkotlin
     */
    class DiffCallback : DiffUtil.ItemCallback<TopicResult>() {
        override fun areItemsTheSame(oldItem: TopicResult, newItem: TopicResult): Boolean {
            return oldItem.mPathWord == newItem.mPathWord
        }

        override fun areContentsTheSame(oldItem: TopicResult, newItem: TopicResult): Boolean {
            return oldItem == newItem
        }
    }

    /**
     * 复用VH
     *
     * 2023-11-01 00:04:50 周三 上午
     * @author crowforkotlin
     */
    override fun onBindViewHolder(holder: HistoryVHX, position: Int) { holder.onBind(getItem(position) ?: return) }

    /**
     * 创建VH
     *
     * 2023-11-01 00:04:43 周三 上午
     * @author crowforkotlin
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryVHX { return HistoryVHX(HomeTopicRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)) }
}