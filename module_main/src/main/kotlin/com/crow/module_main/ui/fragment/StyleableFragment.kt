package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.setClickListener
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.databinding.MainStyleThemeLayoutBinding
import com.crow.module_main.ui.compose.styleable.StyleableScreen
import com.crow.module_main.ui.compose.styleable.StyleableUiState

/**
 * 个性化页宿主。
 *
 * 页面本身只有一行（主题设置），渲染在 [StyleableScreen]；
 * 主题选择弹窗仍然用原来的 XML 布局，它是独立于页面的弹窗，不在本次迁移范围内。
 *
 * 这里没有继承 BaseMviFragment：基类要求子类提供 ViewBinding，而本页根视图是
 * ComposeView。原来基类顺带管理的对话框存储，这里用一个字段代替。
 */
class StyleableFragment : Fragment() {

    /** 主题弹窗；重复点击时先关旧的，避免叠出多个窗口。 */
    private var mThemeDialog: androidx.appcompat.app.AlertDialog? = null

    private var mState by mutableStateOf(StyleableUiState(themeTip = MangaXThemeExt.getString()))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaXTheme {
                    StyleableScreen(
                        state = mState,
                        onBack = ::back,
                        onThemeClick = ::loadThemeDialog,
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 顶栏要让开状态栏
        immersionPadding(view)
    }

    override fun onDestroyView() {
        mThemeDialog?.dismiss()
        mThemeDialog = null
        super.onDestroyView()
    }

    private fun back() {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    /**
     * 主题选择弹窗。
     *
     * 三个选项写入的是"下次启动也生效"的偏好，同时立刻切一次 AppCompat 的夜间模式；
     * 两者的分工不能省：只存偏好不切模式要等重启，只切模式不存偏好重启就丢了。
     */
    private fun loadThemeDialog() {
        val binding = MainStyleThemeLayoutBinding.inflate(layoutInflater)
        mThemeDialog?.dismiss()
        mThemeDialog = requireContext().newMaterialDialog { builder -> builder.setView(binding.root) }
        binding.close.setClickListener {
            mThemeDialog?.dismiss()
            mThemeDialog = null
        }
        binding.group.check(
            when (MangaXPreferencesConfig.mTheme) {
                MangaXThemeExt.LIGHT -> binding.light.id
                MangaXThemeExt.DARK -> binding.dark.id
                else -> binding.system.id
            }
        )
        binding.group.setOnCheckedChangeListener { _, checkedId ->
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
            // 行尾提示要跟着变：选完立刻回到页面时旧文案会停在原主题上
            mState = mState.copy(themeTip = MangaXThemeExt.getString())
            mThemeDialog?.dismiss()
            mThemeDialog = null
        }
    }
}
