package com.crow.module_main.ui.fragment

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.mangax.model.MangaXPalettePresets
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXSelectionMenu
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.tools.extensions.MangaXUiScale
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.ui.view.MangaXColorSwatchView
import com.crow.mangax.ui.view.MangaXColorWheelView
import com.crow.module_main.R
import com.crow.module_main.databinding.MainDialogCustomColorBinding
import com.crow.module_main.databinding.MainFragmentThemeSettingsBinding

/**
 * 主题与色彩（二级页）。
 *
 * 调色板 = 11 个预设色系 + 1 个自定义入口，用 MangaXFlowLayout 自动换行居中。
 * 自定义入口打开色相圆盘取色，确认后吸附到最近的预设档——
 * XML 主题是编译期资源，无法承载任意色值。
 */
class ThemeSettingsFragment : Fragment() {

    private var _binding: MainFragmentThemeSettingsBinding? = null
    private val mBinding get() = _binding!!

    private val presets = MangaXPalettePresets.SEEDS
    private val swatches = mutableListOf<MangaXColorSwatchView>()
    private var customSwatch: MangaXColorSwatchView? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = MainFragmentThemeSettingsBinding.inflate(inflater, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        immersionPadding(mBinding.root)
        MangaXUiScale.apply(mBinding.root, MangaXPreferencesConfig.mFontScaleSettings)
        mBinding.toolbar.navigateIconClickGap { navigateBack() }

        initDarkMode()
        initDynamicColor()
        initHighContrast()
        buildPalette()
    }

    private fun darkModeItems(): List<String> = listOf(
        getString(R.string.main_settings_dark_mode_system),
        getString(R.string.main_settings_dark_mode_light),
        getString(R.string.main_settings_dark_mode_dark),
    )

    private fun darkModeIndex(): Int = when (MangaXPreferencesConfig.mTheme) {
        MangaXThemeExt.LIGHT -> 1
        MangaXThemeExt.DARK -> 2
        else -> 0
    }

    private fun initDarkMode() {
        val row = mBinding.rowDarkMode.root
        mBinding.rowDarkMode.rowTitle.text = getString(R.string.main_settings_dark_mode)
        mBinding.rowDarkMode.rowArrow.visibility = View.GONE
        mBinding.rowDarkMode.rowValue.text = darkModeItems()[darkModeIndex()]

        row.setOnClickListener {
            MangaXSelectionMenu.show(row, darkModeItems(), darkModeIndex()) { index ->
                mBinding.rowDarkMode.rowValue.text = darkModeItems()[index]
                val mode = when (index) {
                    1 -> MangaXThemeExt.LIGHT
                    2 -> MangaXThemeExt.DARK
                    else -> MangaXThemeExt.SYSTEM
                }
                MangaXPreferencesConfig.saveTheme(mode)
                AppCompatDelegate.setDefaultNightMode(
                    when (mode) {
                        MangaXThemeExt.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                        MangaXThemeExt.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    }
                )
            }
        }
    }

    private fun initDynamicColor() {
        if (!isDynamicColorSupported()) {
            mBinding.dynamicColorRow.visibility = View.GONE
            return
        }
        mBinding.dynamicColorSwitch.isChecked = MangaXPreferencesConfig.mDynamicColor
        mBinding.dynamicColorSwitch.setOnCheckedChangeListener { _, checked ->
            MangaXPreferencesConfig.saveDynamicColor(checked)
            refreshPaletteState()
            requireActivity().recreate()
        }
    }

    private fun initHighContrast() {
        mBinding.highContrastSwitch.isChecked = MangaXPreferencesConfig.mBlackBackground
        mBinding.highContrastSwitch.setOnCheckedChangeListener { _, checked ->
            MangaXPreferencesConfig.saveBlackBackground(checked)
            requireActivity().recreate()
        }
    }

    private fun isDynamicColorSupported(): Boolean =
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

    private fun isDynamicActive(): Boolean =
        isDynamicColorSupported() && MangaXPreferencesConfig.mDynamicColor

    private fun buildPalette() {
        mBinding.paletteContainer.removeAllViews()
        swatches.clear()

        val size = (52 * resources.displayMetrics.density).toInt()

        presets.forEach { color ->
            val swatch = MangaXColorSwatchView(requireContext()).apply {
                layoutParams = ViewGroup.LayoutParams(size, size)
                setSeedColor(color)
                contentDescription = "主题色"
                setOnClickListener {
                    if (isDynamicActive()) return@setOnClickListener
                    MangaXPreferencesConfig.saveThemeSeed(color)
                    requireActivity().recreate()
                }
            }
            swatches.add(swatch)
            mBinding.paletteContainer.addView(swatch)
        }

        // 自定义入口：彩色圆盘图标
        customSwatch = MangaXColorSwatchView(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(size, size)
            setSeedColor(Color.WHITE)
            setWheelIcon(true)
            contentDescription = getString(R.string.main_settings_custom_color)
            setOnClickListener {
                if (isDynamicActive()) return@setOnClickListener
                showCustomColorDialog()
            }
        }
        mBinding.paletteContainer.addView(customSwatch)

        refreshPaletteState()
    }

    private fun showCustomColorDialog() {
        val binding = MainDialogCustomColorBinding.inflate(layoutInflater)

        val hsv = FloatArray(3)
        Color.colorToHSV(MangaXPreferencesConfig.mThemeSeed, hsv)
        binding.wheel.setColor(hsv[0], hsv[1])
        binding.satSeek.progress = (hsv[1] * 100).toInt().coerceIn(0, 100)

        fun currentColor(): Int {
            val s = (binding.satSeek.progress / 100f).coerceIn(0f, 1f)
            return Color.HSVToColor(floatArrayOf(binding.wheel.hue, s, 0.62f))
        }

        fun refresh() {
            binding.preview.backgroundTintList = ColorStateList.valueOf(currentColor())
        }
        refresh()

        binding.wheel.onColorChanged = { _, s ->
            binding.satSeek.progress = (s * 100).toInt().coerceIn(0, 100)
            refresh()
        }
        binding.satSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = refresh()
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val dialog = AlertDialog.Builder(requireContext()).setView(binding.root).create()

        binding.apply.setOnClickListener {
            val picked = currentColor()
            val index = MangaXPalettePresets.nearestIndex(picked)
            MangaXPreferencesConfig.saveThemeSeed(MangaXPalettePresets.SEEDS[index])
            dialog.dismiss()
            requireActivity().recreate()
        }
        dialog.show()
    }

    private fun refreshPaletteState() {
        val dynamic = isDynamicActive()
        val current = MangaXPreferencesConfig.mThemeSeed

        swatches.forEachIndexed { index, swatch ->
            swatch.setSelectedColor(!dynamic && presets[index] == current)
            swatch.isEnabled = !dynamic
            swatch.alpha = if (dynamic) 0.35f else 1f
        }
        customSwatch?.let {
            it.setSelectedColor(false)
            it.isEnabled = !dynamic
            it.alpha = if (dynamic) 0.35f else 1f
        }
        mBinding.paletteContainer.alpha = if (dynamic) 0.6f else 1f
        mBinding.paletteDisabledTips.visibility = if (dynamic) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        swatches.clear()
        customSwatch = null
    }
}
