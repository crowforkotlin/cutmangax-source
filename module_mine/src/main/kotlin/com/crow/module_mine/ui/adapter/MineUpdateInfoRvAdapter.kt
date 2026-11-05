package com.crow.module_mine.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_mine.databinding.MineFragmentInfoRvBinding
import com.crow.module_mine.model.entity.MineUpdateInfoItem

class MineUpdateInfoRvAdapter(
    private val itemTap: (pos: Int, content: String) -> Unit
)  : ListAdapter<MineUpdateInfoItem, MineUpdateInfoRvAdapter.VH>(
    object : DiffUtil.ItemCallback<MineUpdateInfoItem>() {
        override fun areItemsTheSame(oldItem: MineUpdateInfoItem, newItem: MineUpdateInfoItem): Boolean {
            return oldItem.mContent == newItem.mContent
        }
        override fun areContentsTheSame(oldItem: MineUpdateInfoItem, newItem: MineUpdateInfoItem): Boolean {
            return newItem == oldItem
        }
    }) {
    inner class VH(val binding: MineFragmentInfoRvBinding) : RecyclerView.ViewHolder(binding.root) {

        init {
            itemView.setClickListener {
                val item = getItem(absoluteAdapterPosition)
                itemTap(item.mDrawableId ?: 0, item.mContent.orEmpty())
            }
        }

        fun onBind(item: MineUpdateInfoItem, position: Int) {

            // 设置名称
            binding.content.text = item.mContent


            // 文本的StartDrawable
            binding.content.setCompoundDrawablesRelativeWithIntrinsicBounds(ContextCompat.getDrawable(itemView.context, item.mDrawableId ?: 0), null, null, null)

            if (position == itemCount - 1) {
                binding.diverBottom.isGone = true
            } else {
                binding.diverBottom.isVisible = true
            }
            /*if (position in 1..< itemCount) {
                binding.diverTop.isVisible = true
                binding.diverBottom.isVisible = true
            } else if(position == 0) {
                binding.diverTop.isVisible = true
                binding.diverBottom.isGone = true
            } else {
                binding.diverTop.isGone = true
                binding.diverBottom.isVisible = true
            }*/
        }
    }

    override fun getItemCount(): Int = currentList.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH { return VH(MineFragmentInfoRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)) }
    override fun onBindViewHolder(vh: VH, position: Int) { vh.onBind(getItem(position), position) }
}