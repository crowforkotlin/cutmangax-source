package com.crow.base.ui.adapter

import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/java/cn/barry/base/adapter
 * @Time: 2022/5/6 18:08
 * @Author: CrowForKotlin
 * @Description: BaseRvListAdapter
 * @formatter:off
 **************************/

abstract class BaseRvVBListAdapter<T : Any, VB : ViewBinding>(
    // Kotlin 2.4 不再允许在构造函数参数上使用 inline 修饰符；直接引用该函数类型参数
    // 即可获得同样的零额外对象调用效果。
    val getContentIsSame: (oldItem: T, newItem: T) -> Boolean,
) : ListAdapter<T, RecyclerView.ViewHolder>(
        object : DiffUtil.ItemCallback<T>() {
            override fun areItemsTheSame(
                oldItem: T,
                newItem: T,
            ) = oldItem === newItem

            override fun areContentsTheSame(
                oldItem: T,
                newItem: T,
            ) = getContentIsSame(oldItem, newItem)
        },
    ) {
    abstract fun getViewBinding(parent: ViewGroup): VB
}
