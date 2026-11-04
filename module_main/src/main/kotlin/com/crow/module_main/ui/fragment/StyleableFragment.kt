package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.updateLayoutParams
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_main.R
import com.crow.module_main.databinding.MainFragmentStyleableBinding
import com.crow.module_main.databinding.MainStyleThemeLayoutBinding
import com.crow.module_main.model.entity.StyleableTitleEntity
import com.crow.module_main.model.entity.StyleableTitleTipEntity
import com.crow.module_main.ui.adapter.StyleableAdapter

class StyleableFragment : BaseMviFragment<MainFragmentStyleableBinding>() {

    private var mAdapter: StyleableAdapter? = null

    private fun getStyleableEntities(): MutableList<Any> {
        return mutableListOf(
            StyleableTitleTipEntity(
                mTitleRes = R.string.main_theme,
                mIconIdRes = R.drawable.main_ic_theme_24dp,
                mTip = MangaXThemeExt.getString()
            )
        )
    }

    /** 获取ViewBinding */
    override fun getViewBinding(inflater: LayoutInflater) = MainFragmentStyleableBinding.inflate(inflater)

    override fun onDestroyView() {
        super.onDestroyView()
        mAdapter = null
    }

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionPadding(mBinding.root) { view, insets, _ ->
            mBinding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = insets.top }
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
            }
        }

        mBinding.styleableRv.adapter = StyleableAdapter { idRes ->
            when (idRes) {
                R.string.main_theme -> {
                    loadThemeDialog()
//                    val darkMode = if (isSwitch) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
//                    MangaXPreferencesConfig.saveDarkMode(darkMode == AppCompatDelegate.MODE_NIGHT_YES)
//                    AppCompatDelegate.setDefaultNightMode(darkMode)
                }
            }
        }.also { adapter ->
            mAdapter = adapter
            adapter.submitList(getStyleableEntities())
        }
    }

    override fun initListener() {
        mBinding.styleableToolbar.navigateIconClickGap { navigateBack() }
    }

    private fun loadThemeDialog() {
        val binding = MainStyleThemeLayoutBinding.inflate(layoutInflater)
        unloadDialog(THEME)
        loadDialog(THEME, binding) { builder -> builder.setView(binding.root) }
        binding.close.setClickListener { unloadDialog(THEME) }
        binding.group.check(
            when (MangaXPreferencesConfig.mTheme) {
                MangaXThemeExt.SYSTEM -> {
                    binding.system.id
                }

                MangaXThemeExt.LIGHT -> {
                    binding.light.id
                }

                MangaXThemeExt.DARK -> {
                    binding.dark.id
                }

                else -> binding.system.id
            }
        )
        binding.group.setOnCheckedChangeListener { group, checkedId ->
            when (checkedId) {
                binding.system.id -> {
                    MangaXPreferencesConfig.saveTheme(MangaXThemeExt.SYSTEM)
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                }

                binding.light.id -> {
                    MangaXPreferencesConfig.saveTheme(MangaXThemeExt.LIGHT)
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                }

                binding.dark.id -> {
                    MangaXPreferencesConfig.saveTheme(MangaXThemeExt.DARK)
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                }
            }
            updateItem(R.string.main_theme) { item, _ ->
                if (item is StyleableTitleTipEntity) {
                    item.mTip = MangaXThemeExt.getString()
                }
            }
            unloadDialog(THEME)
        }
    }

    private fun updateItem(@StringRes idRes: Int, update: (item: Any, index: Int) -> Unit) {
        val list = mAdapter?.getCurrentList() ?: return
        for ((index, item) in list.withIndex()) {
            when (item) {
                is StyleableTitleTipEntity -> {
                    if (item.mTitleRes == idRes) {
                        update(item, index)
                        mAdapter?.notifyItemChanged(index)
                        return
                    }
                }

                is StyleableTitleEntity -> {
                    if (item.mTitleRes == idRes) {
                        update(item, index)
                        mAdapter?.notifyItemChanged(index)
                        return
                    }
                }

                else -> {}
            }
        }
    }

    companion object {
        private const val THEME = "theme"
    }
}