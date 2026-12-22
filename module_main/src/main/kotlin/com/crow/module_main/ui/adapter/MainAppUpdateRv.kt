@file:SuppressLint("SetTextI18n")

package com.crow.module_main.ui.adapter

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.application.app
import com.crow.base.tools.extensions.error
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
    private val onClickUpdateNow: (String) -> Unit,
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
                runCatching {
                    val url = mUrl[vh.absoluteAdapterPosition]
                    val link = url.url
                    if (url.online) {
                        onClickUpdateNow(link.orEmpty())
                    } else {
                        val intent = Intent()
                        intent.data = Uri.parse(link.orEmpty())
                        intent.action = Intent.ACTION_VIEW
                        parent.context.startActivity(intent)
                    }
                }.onFailure { cause -> cause.stackTraceToString().error() }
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
