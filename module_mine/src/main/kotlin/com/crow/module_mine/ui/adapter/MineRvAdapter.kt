package com.crow.module_mine.ui.adapter

import android.view.LayoutInflater.from
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_mine.databinding.MineFragmentRvBinding
import com.crow.module_mine.model.entity.MineItem

/**
 * 抽屉菜单适配器。
 *
 * 条目是 Material3 IconButton 样式的行：图标 + 文字 + 整行点击。
 * 菜单项由 MainFragment 按登录态构建，适配器只负责渲染与回调。
 */
class MineRvAdapter : ListAdapter<MineItem, MineRvAdapter.VH>(
    object : DiffUtil.ItemCallback<MineItem>() {
        override fun areItemsTheSame(oldItem: MineItem, newItem: MineItem): Boolean {
            return oldItem === newItem
        }

        override fun areContentsTheSame(oldItem: MineItem, newItem: MineItem): Boolean {
            return newItem.mDrawableId == oldItem.mDrawableId
        }
    }) {

    inner class VH(val binding: MineFragmentRvBinding) : RecyclerView.ViewHolder(binding.root) {

        init {
            itemView.setClickListener { getItem(absoluteAdapterPosition).mCallback?.invoke() }
        }

        fun onBind(item: MineItem) {
            binding.button.icon = ContextCompat.getDrawable(app, item.mDrawableId)
            binding.button.text = item.mContent
        }
    }

    override fun getItemCount(): Int = currentList.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(MineFragmentRvBinding.inflate(from(parent.context), parent, false))
    }

    override fun onBindViewHolder(vh: VH, position: Int) { vh.onBind(getItem(position)) }

    fun snapshot() = currentList.toMutableList()
}
