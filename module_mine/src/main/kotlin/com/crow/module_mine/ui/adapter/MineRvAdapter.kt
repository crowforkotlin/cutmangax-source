package com.crow.module_mine.ui.adapter

import android.view.LayoutInflater.from
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_mine.R
import com.crow.mangax.R as mangaR
import com.crow.module_mine.databinding.MineFragmentRvBinding
import com.crow.module_mine.model.entity.MineItem

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/ui/adapter
 * @Time: 2023/3/20 14:41
 * @Author: CrowForKotlin
 * @Description: UserRvAdapter
 * @formatter:on
 **************************/
class MineRvAdapter : ListAdapter<MineItem ,MineRvAdapter.VH>(
    object : DiffUtil.ItemCallback<MineItem>() {
        override fun areItemsTheSame(oldItem: MineItem, newItem: MineItem): Boolean {
            return oldItem === newItem
        }
        override fun areContentsTheSame(oldItem: MineItem, newItem: MineItem): Boolean {
            return newItem.mDrawableId == oldItem.mDrawableId
        }
}) {

    inner class VH(val binding: MineFragmentRvBinding) : RecyclerView.ViewHolder(binding.root) {

        init { itemView.setClickListener { getItem(absoluteAdapterPosition).mCallback?.invoke() } }

        fun onBind(item: MineItem) {
            binding.button.icon = ContextCompat.getDrawable(app, item.mDrawableId)
            binding.button.text = item.mContent
        }
    }

    private var mTextView: TextView? = null

    override fun getItemCount(): Int = currentList.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(MineFragmentRvBinding.inflate(from(parent.context), parent, false))
    }

    override fun onBindViewHolder(vh: VH, position: Int) { vh.onBind(getItem(position)) }

    fun snapshot() = currentList.toMutableList()


    inline fun updateWhenLogin(isLogin: Boolean, crossinline onLogin: () -> Unit, crossinline onInfo: () -> Unit, crossinline onExit: () -> Unit) {
        val list = snapshot()
        list.removeFirst()
        if (isLogin) {
            if (list.first().mDrawableId != mangaR.drawable.mangax_ic_user_24dp)
                list.add(0, MineItem(mangaR.drawable.mangax_ic_user_24dp, app.getString(R.string.mine_info)) { onInfo() })
            list.add(0, MineItem(R.drawable.mine_ic_exit_24dp, app.getString(R.string.mine_exit)) { onExit() })
        } else {
            list.removeFirst()
            list.add(0, MineItem(R.drawable.mine_ic_login_24dp, app.getString(R.string.mine_login)) { onLogin() })
        }
        submitList(list)
    }
}