package com.crow.module_main.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_main.databinding.MainItemStyleableTextBinding
import com.crow.module_main.databinding.MainItemStyleableTextTipBinding
import com.crow.module_main.model.entity.StyleableTitleEntity
import com.crow.module_main.model.entity.StyleableTitleTipEntity

class StyleableAdapter(val onClick: (titleRes: Int) -> Unit) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var mList: MutableList<Any> = mutableListOf()

    inner class TitleVH(val binding: MainItemStyleableTextBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setClickListener {
                val item = getItem(absoluteAdapterPosition)
                if (item is StyleableTitleEntity) { onClick(item.mTitleRes) }
            }
        }
        fun onBind(item: StyleableTitleEntity) {
            binding.title.text = itemView.context.getString(item.mTitleRes)
            binding.value.text = item.mValue
            binding.icon.setImageResource(item.mIconIdRes ?: return)
        }
    }
    inner class TitleTipVH(val binding: MainItemStyleableTextTipBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setClickListener {
                val item = getItem(absoluteAdapterPosition)
                if (item is StyleableTitleTipEntity) { onClick(item.mTitleRes) }
            }
        }
        fun onBind(item: StyleableTitleTipEntity) {
            binding.title.text = itemView.context.getString(item.mTitleRes)
            binding.tip.text = item.mTip
            binding.icon.setImageResource(item.mIconIdRes ?: return)
        }
    }

    override fun getItemCount(): Int = mList.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when(viewType) {
            TITLE -> { TitleVH(MainItemStyleableTextBinding.inflate(LayoutInflater.from(parent.context), parent, false)) }
            TITLE_TIP -> { TitleTipVH(MainItemStyleableTextTipBinding.inflate(LayoutInflater.from(parent.context), parent, false)) }
            else -> error("unknown view type!")
        }
    }

    override fun getItemViewType(position: Int): Int {
        return when(getItem(position)) {
            is StyleableTitleEntity -> TITLE
            is StyleableTitleTipEntity -> TITLE_TIP
            else -> super.getItemViewType(position)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when(holder) {
            is TitleVH -> holder.onBind(getItem(position) as StyleableTitleEntity)
            is TitleTipVH -> holder.onBind(getItem(position) as StyleableTitleTipEntity)
        }
    }

    private fun getItem(position: Int): Any { return mList[position] }
    fun getCurrentList() = mList
    fun submitList(styleableEntities: MutableList<Any>) {
        mList = styleableEntities
        notifyItemRangeChanged(0, itemCount)
    }

    companion object {
        private const val TITLE = 0
        private const val TITLE_TIP = 1
    }
}