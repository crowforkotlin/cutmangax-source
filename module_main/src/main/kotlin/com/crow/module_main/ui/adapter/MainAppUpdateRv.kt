@file:SuppressLint("SetTextI18n")

package com.crow.module_main.ui.adapter

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_main.databinding.MainUpdateUrlRvBinding
import com.crow.module_main.model.config.DownloadUrl
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/ui/adapter
 * @Time: 2023/4/7 18:09
 * @Author: CrowForKotlin
 * @Description: MainAppUpdateRv
 * @formatter:on
 **************************/
class MainAppUpdateRv(
    private val mUrl: List<DownloadUrl>,
    private val onClickUpdateNow: (Int) -> Unit,
) : RecyclerView.Adapter<MainAppUpdateRv.ViewHolder>() {
    inner class ViewHolder(
        val rvBinding: MainUpdateUrlRvBinding,
    ) : RecyclerView.ViewHolder(rvBinding.root)

    private val mPurple = ContextCompat.getColor(app, mangaR.color.mangax_purple_8f6af1)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder =
        ViewHolder(MainUpdateUrlRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { vh ->
            vh.rvBinding.mainUpdateUrlContent.setClickListener {
                // 只回传合法下标，由 UpdateView 按真实节点统一决策，避免同地址节点混淆。
                val position = vh.absoluteAdapterPosition
                if (position in mUrl.indices) {
                    onClickUpdateNow(position)
                }
            }
        }

    override fun getItemCount(): Int = mUrl.size

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
    ) {
        holder.rvBinding.mainUpdateUrlContent.text = mUrl[position].name
    }
}
