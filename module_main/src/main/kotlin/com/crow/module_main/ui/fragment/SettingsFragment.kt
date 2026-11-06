package com.crow.module_main.ui.fragment

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.forEach
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.lifecycle.lifecycleScope
import com.crow.base.application.GlobalEvent
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.coroutine.FlowBus
import com.crow.base.tools.coroutine.launchDelay
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOut
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.interval
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXEvent
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXPreferencesConfig.mChineseConvert
import com.crow.mangax.model.MangaXPreferencesConfig.mCoverOriginal
import com.crow.mangax.model.MangaXPreferencesConfig.mHotAccurateDisplay
import com.crow.mangax.model.MangaXPreferencesConfig.mUpdatePrefix
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigate
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_main.R
import com.crow.module_main.databinding.MainFragmentSettingsBinding
import com.crow.module_main.databinding.MainSettingsProxyLayoutBinding
import com.crow.module_main.databinding.MainSettingsResolutionLayoutBinding
import com.crow.module_main.databinding.MainSettingsSiteLayoutBinding
import com.crow.module_main.model.entity.SettingContentEntity
import com.crow.module_main.model.entity.SettingSwitchEntity
import com.crow.module_main.model.entity.SettingTitleEntity
import com.crow.module_main.model.intent.AppIntent
import com.crow.module_main.model.config.SiteList
import com.crow.module_main.ui.adapter.SettingsAdapter
import com.crow.module_main.ui.viewmodel.MainViewModel
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR
import com.crow.module_mine.R as mineR


class SettingsFragment : BaseMviFragment<MainFragmentSettingsBinding>() {

    companion object {
        private const val STYLE = 0
        private const val SITE = 1
        private const val PROXY = 2
        private const val RESOLUTION = 3
        private const val ABOUT = 11
        private const val UPDATE = 12
        private const val JOIN = 13

        /**
         * 远程没给出群链接时的兜底地址。
         *
         * 远程 `group.json` 才是首选：群满、换群只需改仓库，不必发版。
         * 这个常量只保证入口永远可点。
         */
        private const val FALLBACK_GROUP_URL = "https://qm.qq.com/q/OGxEfntA2c"
    }

    /**
     * 屏幕高度 / 6
     *
     * 2023-10-02 23:27:58 周一 下午
     */
    private val mScreenHeight by lazy { mContext.resources.displayMetrics.heightPixels / 5 }

    /**
     * 容器VM
     *
     * 2023-10-02 23:28:07 周一 下午
     */
    private val mVm by viewModel<MainViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    /**
     * 站点Dialog
     *
     * 2023-10-02 23:28:32 周一 下午
     */
    private var mSiteAlertDialog: AlertDialog? = null

    /**
     * 站点Dialog Binding
     *
     * 2023-10-02 23:28:42 周一 下午
     */
    private var mSiteDialogBinding: MainSettingsSiteLayoutBinding? = null

    /**
     * Global BaseEvent
     *
     * 2023-10-02 23:41:17 周一 下午
     */
    private val mBaseEvent by lazy { BaseEvent.getSIngleInstance() }

    /**
     * Settings Rv Adapter
     *
     * 2023-12-15 01:41:54 周五 上午
     * @author crowforkotlin
     */
    private var mAdapter: SettingsAdapter? = null

    /**
     * 已解析到的群链接。
     *
     * 缓存的作用是让后续点击不再走网络：第一次点击取回链接并打开，之后再点直接复用。
     */
    private var mGroupUrl: String? = null

    /**
     * 本次群链接请求是否还需要跳转。
     *
     * [com.crow.base.ui.viewmodel.mvi.BaseMviViewModel] 的状态流 replay=1，fragment 的
     * view 重建（从浏览器切回、旋转屏幕）会重新订阅并重放最后一条 intent。没有这个
     * 一次性标记，重放会把用户又弹一次浏览器，表现为"点一次却跳了很多次"。
     */
    private var mGroupPending = false

    /**
     * 点击Item
     *
     * 2023-10-02 23:26:28 周一 下午
     */
    private fun onClickItem(id: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            when(id) {
                STYLE -> navigate(mangaR.id.appStyleFragment)
                ABOUT -> navigate(mangaR.id.appAboutFragment)
                SITE -> initSiteView()
                PROXY -> initProxyView()
                RESOLUTION -> initResolutionView()
                UPDATE -> initUpdateView()
                JOIN -> initJoinView()
            }
        }
    }

    private fun initJoinView() {
        // 已经拿到过群链接就直接打开，不再请求：一次点击只对应一次跳转。
        mGroupUrl?.takeIf { it.isNotBlank() }?.let { url ->
            openLink(url)
            return
        }
        mGroupPending = true
        mAdapter?.updateItem(2, getString(mangaR.string.mangax_loading_now), getString(R.string.main_join_tips))
        launchDelay(100L) { mVm.input(AppIntent.GetGroup()) }
    }

    private fun initUpdateView() {
        mAdapter?.updateItem(3, getString(mangaR.string.mangax_loading_now), getString(R.string.main_check_updating))
        launchDelay(100L) { mVm.input(AppIntent.GetUpdate()) }
    }

    private fun onCheckedItem(position: Int, switch: MaterialSwitch) {
        when(position) {
            5 -> MangaXPreferencesConfig.saveChineseConvert(switch.isChecked)
            6 -> MangaXPreferencesConfig.saveHotAccurateDisplay(switch.isChecked)
            7 -> MangaXPreferencesConfig.saveUpdatePrefix(switch.isChecked)
            8 -> MangaXPreferencesConfig.saveCoverOriginal(switch.isChecked)
        }
        toast(getString(mangaR.string.mangax_restart_effect))
    }

    private suspend fun initResolutionView() {

        val binding = MainSettingsResolutionLayoutBinding.inflate(layoutInflater)

        val alertDialog = mContext.newMaterialDialog { dialog -> dialog.setView(binding.root) }

        alertDialog.setCancelable(false)

        binding.close.setClickListener { alertDialog.dismiss() }

        when(MangaXPreferencesConfig.mResolution) {
            800 -> binding.resolution800.isChecked = true
            1200 -> binding.resolution1200.isChecked = true
            1500 -> binding.resolution1500.isChecked = true
        }

        binding.resolutionRadioGroup.setOnCheckedChangeListener { _, checkedId ->
            mBaseEvent.interval {
                when(checkedId) {
                    binding.resolution800.id -> { MangaXPreferencesConfig.saveResolution(800) }
                    binding.resolution1200.id -> { MangaXPreferencesConfig.saveResolution(1200) }
                    binding.resolution1500.id -> { MangaXPreferencesConfig.saveResolution(1500) }
                }
                mHandler.postDelayed({ alertDialog.dismiss() },BaseEvent.BASE_FLAG_TIME_300)
            }
        }
    }

    private suspend fun initSiteView() {
        mSiteDialogBinding = MainSettingsSiteLayoutBinding.inflate(layoutInflater)

        mSiteDialogBinding?.apply {
            mSiteAlertDialog = mContext.newMaterialDialog { dialog ->
                dialog.setCancelable(false)
                dialog.setView(root)
            }

            close.setClickListener { mSiteAlertDialog?.dismiss() }

            // 取消弹窗的时候吧 局部AlertDialog和DialogBinding置空 防止泄漏
            mSiteAlertDialog?.setOnDismissListener {
                mSiteDialogBinding = null
                mSiteAlertDialog = null
            }

            if (MangaXPreferencesConfig.mDynamicSite) {
                siteDynamicRadio.isChecked  = true
                siteCurrent.text = getString(R.string.main_site_current, siteDynamicRadio.text)
            } else {
                when (MangaXPreferencesConfig.mCopyMangaSite.removePrefix("https://")) {
                    MangaXStrings.URL.CopyManga01 -> {
                        siteRadioOne.isChecked = true
                        siteCurrent.text = getString(R.string.main_site_current, siteRadioOne.text)
                    }

                    MangaXStrings.URL.CopyManga02 -> {
                        siteRadioTwo.isChecked = true
                        siteCurrent.text = getString(R.string.main_site_current, siteRadioTwo.text)
                    }

                    else -> { siteCurrent.text = getString(R.string.main_site_current, getString(mangaR.string.mangax_unknow)) }
                }
            }

            // 设置 静态、动态站点的ScrollView最大高度为 屏幕高度像素 / 6
            (siteStaticScrollview.layoutParams as ConstraintLayout.LayoutParams).matchConstraintMaxHeight = mScreenHeight
            (siteDynamicScrollview.layoutParams as ConstraintLayout.LayoutParams).matchConstraintMaxHeight = mScreenHeight

            // 动态站点 重新加载按钮点击事件： 发送动态站点意图、加载动画淡入、按钮淡出
            siteReload.setClickListener {
                mVm.input(AppIntent.GetSite())
                siteLoading.animateFadeIn()
                siteReload.animateFadeOutInVisibility()
            }

            // 静态站点按钮组点击事件：根据CheckedID设置全局URL的后缀、保存APP配置、延时关闭DIALOG
            siteStaticRadioGroup.setOnCheckedChangeListener { _, checkedId ->
                mBaseEvent.interval {
                    when(checkedId) {
                        siteDynamicRadio.id -> {
                            MangaXPreferencesConfig.saveDynamicSite(true)
                            mMangaXVm.sendEvent(MangaXEvent.UPDATE_SITE)
                        }
                        siteRadioOne.id -> {
                            MangaXPreferencesConfig.saveDynamicSite(false)
                            MangaXStrings.URL.setCopyMangaUrl(MangaXStrings.URL.CopyManga01)
                        }
                        siteRadioTwo.id -> {
                            MangaXPreferencesConfig.saveDynamicSite(false)
                            MangaXStrings.URL.setCopyMangaUrl(MangaXStrings.URL.CopyManga02)
                        }
                    }
                    mHandler.postDelayed({ mSiteAlertDialog?.dismiss() },BaseEvent.BASE_FLAG_TIME_300)
                }
            }
        }

        // 打开弹窗后 发送获取动态站点意图
        mVm.input(AppIntent.GetSite())
    }

    private suspend fun initProxyView() {

        val binding = MainSettingsProxyLayoutBinding.inflate(layoutInflater)

        val alertDialog = mContext.newMaterialDialog { dialog ->
            dialog.setCancelable(false)
            dialog.setView(binding.root)
        }

        binding.close.setClickListener { alertDialog.dismiss() }

        // 根据用户的路线 设置RadioButton的状态
        if (MangaXPreferencesConfig.mDynamicRoute) {
            binding.proxyDynamicRoute.isChecked = true
        } else {
            when(MangaXPreferencesConfig.mCopyRoute) {
                "0" -> binding.proxyDomesticRoute.isChecked = true
                "1" -> binding.proxyOverseasRoute.isChecked = true
            }
        }

        // 代理组设置 选中监听
        binding.proxyRadioGroup.setOnCheckedChangeListener { _, checkedId ->

            // 根据选中的RadioButton设置 用户路线
            when(checkedId) {
                binding.proxyDynamicRoute.id -> {
                    MangaXPreferencesConfig.saveDynamicRoute(true)
                    mMangaXVm.sendEvent(MangaXEvent.UPDATE_ROUTE)
                }
                binding.proxyDomesticRoute.id -> {
                    MangaXPreferencesConfig.saveDynamicRoute(false)
                    MangaXPreferencesConfig.saveCopyRoute("0")
                }
                binding.proxyOverseasRoute.id -> {
                    MangaXPreferencesConfig.saveDynamicRoute(false)
                    MangaXPreferencesConfig.saveCopyRoute("1")
                }
            }

            // 延时关闭Dialog 让RadioButton选中后的过渡效果执行完毕
            mHandler.postDelayed({ alertDialog.dismiss() },BaseEvent.BASE_FLAG_TIME_300)
        }
        binding.proxyInputEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) { }
            override fun onTextChanged(chars: CharSequence?, start: Int, before: Int, count: Int) {
                chars?.let {
                    if (it.length >= 20) {
                        MangaXPreferencesConfig.saveApiSecret(value = it.toString())
                    }
                }
            }
        })

        binding.customProxySwitch.setOnCheckedChangeListener { _, checked ->

            val viewStates = listOf(
                binding.proxyInputLayout to if (binding.customProxySwitch.isChecked) !checked else binding.proxySwitch.isChecked,
                binding.proxySwitch to !checked,
                binding.customProxyInputLayout to checked,
            )
            val animators = mutableListOf<Animator>()
            for ((view, enabled) in viewStates) {
                view.isEnabled = enabled
                val targetAlpha = if (enabled) 1.0f else 0.5f // 启用时完全不透明，禁用时半透明
                if (view.alpha != targetAlpha) {
                    animators.add(
                        ObjectAnimator
                            .ofFloat(view, View.ALPHA, view.alpha, targetAlpha)
                            .setDuration(BASE_ANIM_300L)
                    )
                }
            }
            if (animators.isNotEmpty()) {
                AnimatorSet().apply {
                    playTogether(animators) // 让所有动画同时播放
                    start()
                }
            }

            if (checked) {

            }
        }
        binding.proxySwitch.setOnCheckedChangeListener { _, isChecked ->
            binding.proxyInputLayout.isEnabled = isChecked
            if (isChecked) {
                val text = binding.proxyInputEdit.text
                when {
                    text.isNullOrEmpty() -> { toast(getString(R.string.main_api_input_tips)) }
                    text.length < 20 -> { toast(getString(R.string.main_api_length_tips)) }
                }
                MangaXPreferencesConfig.saveApiProxyEnable(value = true)
            } else {
                MangaXPreferencesConfig.saveApiProxyEnable(value = false)
            }
        }

        /*binding.imageProxySwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                val text = binding.proxyInputEdit.text
                when {
                    text.isNullOrEmpty() -> { toast(getString(R.string.main_api_input_tips)) }
                    text.length < 20 -> { toast(getString(R.string.main_api_length_tips)) }
                }
                MangaXPreferencesConfig.saveApiImageProxyEnable(value = true)
            } else {
                MangaXPreferencesConfig.saveApiImageProxyEnable(value = false)
            }
        }*/
    }

    override fun getViewBinding(inflater: LayoutInflater) =  MainFragmentSettingsBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root)

        // 初始化Rv适配器
        mBinding.list.adapter = SettingsAdapter(
            onClick = { onClickItem(it) },
            onChecked = { pos, switch -> onCheckedItem(pos, switch) }
        ).also { mAdapter = it }
    }

    override fun initData(savedInstanceState: Bundle?) {
        mAdapter?.submitList(
            mutableListOf(
                SettingTitleEntity(mID = 10,mTitle = getString(R.string.main_app)),
                SettingContentEntity(mID = ABOUT, mResource = mineR.drawable.mine_ic_about_24dp, mContent = getString(R.string.main_about)),
                SettingContentEntity(mID = JOIN, mResource = R.drawable.main_ic_join_24dp, mContent = getString(R.string.main_join)),
                SettingContentEntity(mID = UPDATE, mResource = mineR.drawable.mine_ic_update_24dp, mContent = getString(R.string.main_check_update)),
                SettingTitleEntity(mID = 9,mTitle = getString(R.string.main_settings_title_basic)),
                SettingContentEntity(mID = STYLE, mResource = R.drawable.main_ic_personalise_24dp, mContent = getString(R.string.main_settings_style)),
                SettingContentEntity(mID = SITE, mResource = R.drawable.main_ic_site_24dp, mContent = getString(R.string.main_settings_site)),
                SettingContentEntity(mID = PROXY, mResource = R.drawable.main_ic_proxy_24dp, mContent = getString(R.string.main_settings_proxy)),
                SettingContentEntity(mID = RESOLUTION, mResource = R.drawable.main_ic_resolution_24dp, mContent = getString(R.string.main_settings_resolution)),
                SettingTitleEntity(mID = 4, mTitle = getString(R.string.main_settings_title_genric)),
                SettingSwitchEntity(mID = 5, mContent = "> 繁体转简体", mEnable = mChineseConvert),
                SettingSwitchEntity(mID = 7, mContent = "> 书架更新前置", mEnable = mUpdatePrefix),
                SettingSwitchEntity(mID = 6, mContent = "> 热度精准显示", mEnable = mHotAccurateDisplay),
                SettingSwitchEntity(mID = 8, mContent = "> 封面原图显示", mEnable = mCoverOriginal),
            )
        )
    }

    override fun initListener() {
        mBinding.toolbar.navigateIconClickGap { navigateBack() }
    }

    override fun initObserver(saveInstanceState: Bundle?) {

        val baseEvent = BaseEvent.newInstance()

        mVm.onOutput { intent ->
            when (intent) {
                is AppIntent.GetGroup -> {
                    // 只有用户真的点了"加入群组"才处理：状态流会重放上一条 intent，
                    // 订阅时若没有待处理请求，直接忽略，避免再次弹浏览器。
                    if (!mGroupPending) return@onOutput
                    intent.mViewState
                        .doOnSuccess {
                            mAdapter?.updateItem(2, getString(mangaR.string.mangax_loading_now), getString(R.string.main_join))
                            if (!consumeGroupIntent()) return@doOnSuccess
                            mGroupUrl = intent.resp?.url
                            openLink(intent.resp?.url.orEmpty())
                        }
                        .doOnError { _, _ ->
                            // 远程没有给出可用的群链接时退回内置地址，保证入口始终可用
                            mAdapter?.updateItem(2, getString(mangaR.string.mangax_loading_now), getString(R.string.main_join))
                            if (!consumeGroupIntent()) return@doOnError
                            mGroupUrl = FALLBACK_GROUP_URL
                            openLink(FALLBACK_GROUP_URL)
                        }
                }

                is AppIntent.GetUpdate -> intent.mViewState
                    .doOnError { _, _ ->
                        mAdapter?.updateItem(3, getString(mangaR.string.mangax_loading_now), getString(R.string.main_check_update))
                    }
                    .doOnSuccess {
                        mAdapter?.updateItem(3, getString(mangaR.string.mangax_loading_now), getString(R.string.main_check_update))
                        viewLifecycleScope { FlowBus.withUnSafety<Any>(GlobalEvent).postViewScope(BaseValue(MangaXStrings.UpdateDialog, intent.resp ?: return@viewLifecycleScope)) }
                    }

                is AppIntent.GetSite -> intent.mViewState
                    .doOnError { _, _ ->
                        if (mSiteDialogBinding != null) {
                            baseEvent.interval(mHandler) {
                                mSiteDialogBinding?.siteReload?.animateFadeIn()
                                mSiteDialogBinding?.siteLoading?.animateFadeOut()?.withEndAction { mSiteDialogBinding?.siteLoading?.isInvisible = false }
                            }
                        }
                    }
                    .doOnSuccess { intent.resp.loadSiteIntoDialog(baseEvent) }

                else -> Unit
            }
        }
    }

    /** 打开外部链接；浏览器缺失时静默失败，不打断设置页。 */
    private fun openLink(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    /**
     * 认领这一次群链接请求，返回 true 表示本次应当跳转。
     *
     * 成功与失败共用这一个标记：先到的那条结果负责跳转，另一条以及后续的重放都返回 false。
     */
    private fun consumeGroupIntent(): Boolean {
        if (!mGroupPending) return false
        mGroupPending = false
        return true
    }

    private fun SiteList?.loadSiteIntoDialog(baseEvent: BaseEvent) {
        if (mSiteDialogBinding == null) return
        baseEvent.interval(mHandler) {
            // 遍历站点列表
            this?.sites?.forEach { site ->

                // 解码站点
                val siteUrl = site.url

                // 添加RadioButton To RadioGroup
                mSiteDialogBinding?.siteRadioGroup?.addView(MaterialRadioButton(mContext).also { button ->

                    // 设置Button Width Match
                    button.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

                    // 站点链接 和 解码站点链接相同
                    if (MangaXStrings.URL.CopyManga == siteUrl) {

                        button.isChecked = true

                        // 静态站点选中按钮ID为-1代表 选中为空 此时给已选中的标题设置 当前获取数据的站点名
                        if (mSiteDialogBinding!!.siteStaticRadioGroup.checkedRadioButtonId == -1) {
                            mSiteDialogBinding!!.siteCurrent.text = getString(R.string.main_site_current, site.name)
                            mSiteDialogBinding!!.siteCurrent.animateFadeIn()
                        }
                    }

                    // 粗体
                    button.typeface = Typeface.DEFAULT_BOLD

                    // 按钮名称 为 站点名称
                    button.text = site.name

                    // 利用tag存储 解码的站点
                    button.tag = siteUrl

                    /*
                    * 1：这一段处理逻辑 -> radioButton 被选中添加到group后会触发回调 需要手动处理逻辑
                    * 按钮选中后遍历group中的子View根据当前选中的button和子View的id做比较，不等则吧button选中状态为false
                    * 2：获取tag的解码站点赋值给公共URL
                    * 3：保存配置
                    * 4：Handler延时关闭dialog 让选中的radiobutton有一个过渡效果
                    * */
                    button.setOnCheckedChangeListener { buttonView, isChecked ->
                        if (isChecked) {
                            mSiteDialogBinding!!.siteRadioGroup.forEach { childView -> if (buttonView.id != (childView as MaterialRadioButton).id) childView.isChecked = false }
                            MangaXStrings.URL.CopyManga = buttonView.tag.toString()
                            mHandler.postDelayed({ mSiteAlertDialog?.dismiss() },BaseEvent.BASE_FLAG_TIME_300)
                            MangaXPreferencesConfig.saveCopyMangaSite(MangaXStrings.URL.CopyManga)
                        }
                    }
                })
            }

            // 加载动画淡出 动态站点Title、RadioGroup 淡入
            mSiteDialogBinding?.let {
                it.siteLoading.animateFadeOut().withEndAction {
                    it.siteLoading.isGone = true
                    it.siteTitle.animateFadeIn()
                    it.siteRadioGroup.animateFadeIn()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
        mSiteDialogBinding = null
        mSiteAlertDialog = null
    }
}