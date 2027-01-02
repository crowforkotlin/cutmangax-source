package com.crow.module_main.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.crow.base.tools.extensions.setClickListener
import com.crow.module_main.R
import com.crow.module_main.databinding.MainUpdateUrlRvBinding
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.UpdateLaunch
import com.crow.module_main.model.config.UpdateOption
import com.crow.module_main.model.config.updateOptions
import com.crow.module_main.ui.view.UpdateStage
import com.crow.module_main.ui.view.UpdateStatus
import com.crow.module_main.ui.view.transferText

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/ui/adapter
 * @Time: 2023/4/7 18:09
 * @Author: CrowForKotlin
 * @Description: MainAppUpdateRv
 * @formatter:on
 **************************/
internal class MainAppUpdateRv(
    private val release: Release,
    inAppUpdate: Boolean,
    private val onClick: (UpdateOption) -> Unit,
) : RecyclerView.Adapter<MainAppUpdateRv.ViewHolder>() {
    private val options = updateOptions(release.urls, inAppUpdate)
    private var status: UpdateStatus? = null

    inner class ViewHolder(
        val rvBinding: MainUpdateUrlRvBinding,
    ) : RecyclerView.ViewHolder(rvBinding.root)

    private fun statusFor(option: UpdateOption): UpdateStatus? =
        status?.takeIf {
            option.launch == UpdateLaunch.IN_APP && it.target.matches(release.versionCode, release.urls[option.nodeIndex])
        }

    fun showStatus(value: UpdateStatus?) {
        val previous = status
        if (previous == value) return
        status = value
        options.forEachIndexed { index, option ->
            if (option.launch != UpdateLaunch.IN_APP) return@forEachIndexed
            val node = release.urls[option.nodeIndex]
            if (previous?.target?.matches(release.versionCode, node) == true || statusFor(option) != null) {
                notifyItemChanged(index)
            }
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder =
        ViewHolder(MainUpdateUrlRvBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { vh ->
            vh.rvBinding.mainUpdateUrlContent.setClickListener {
                val option = options.getOrNull(vh.bindingAdapterPosition) ?: return@setClickListener
                if (statusFor(option)?.stage != UpdateStage.DOWNLOADING) onClick(option)
            }
        }

    override fun getItemCount(): Int = options.size

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
    ) {
        val context = holder.itemView.context
        val option = options[position]
        val node = release.urls[option.nodeIndex]
        val name = node.name.ifBlank { context.getString(R.string.main_update_url_unnamed, option.nodeIndex + 1) }
        val state = statusFor(option)
        val downloading = state?.stage == UpdateStage.DOWNLOADING
        val label =
            when {
                option.launch == UpdateLaunch.EXTERNAL -> R.string.main_update_open_browser
                downloading -> R.string.main_update_downloading_from
                state?.stage == UpdateStage.READY -> R.string.main_update_install_from
                state != null -> R.string.main_update_retry_from
                else -> R.string.main_update_download_from
            }
        holder.rvBinding.apply {
            mainUpdateUrlContent.text = context.getString(label, name)
            mainUpdateUrlContent.isEnabled = !downloading
            mainUpdateBar.isVisible = downloading
            mainUpdateBar.isIndeterminate = state?.percent == null
            mainUpdateBar.progress = state?.percent ?: 0
            mainUpdateStatus.isVisible = state != null
            val statusText =
                when (state?.stage) {
                    UpdateStage.DOWNLOADING -> {
                        val percent = state.percent
                        when {
                            percent == null && state.bytes > 0 -> context.getString(R.string.main_update_bytes, state.bytes / 1048576.0)
                            percent == null -> context.getString(R.string.main_update_loading)
                            percent >= 100 -> context.getString(R.string.main_update_verifying)
                            else ->
                                context.getString(
                                    R.string.main_update_percent,
                                    percent,
                                    state.bytes / 1048576.0,
                                    state.total / 1048576.0,
                                )
                        }
                    }
                    UpdateStage.FAILED -> context.getString(R.string.main_update_interrupted)
                    UpdateStage.INVALID_PACKAGE -> context.getString(R.string.main_update_invalid_apk)
                    UpdateStage.READY -> context.getString(R.string.main_update_ready)
                    null -> null
                }
            val transfer = if (downloading) context.transferText(state.estimate) else null
            mainUpdateStatus.text = if (transfer != null) "$statusText\n$transfer" else statusText
        }
    }
}
