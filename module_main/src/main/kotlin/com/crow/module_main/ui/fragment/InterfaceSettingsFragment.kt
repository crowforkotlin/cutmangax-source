package com.crow.module_main.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.crow.base.tools.extensions.immersionPadding
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.toast
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXSelectionMenu
import com.crow.mangax.tools.extensions.MangaXUiScale
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.module_main.R
import com.crow.module_main.databinding.MainFragmentInterfaceSettingsBinding
import com.crow.mangax.R as mangaR

/**
 * 界面（二级页）。
 *
 * 三块内容：繁简转换、初始页面、字号与布局。
 * 所有"多选一"都用行尾弹出菜单（[MangaXSelectionMenu]），页面上不再平铺选项。
 */
class InterfaceSettingsFragment : Fragment() {

    private var _binding: MainFragmentInterfaceSettingsBinding? = null
    private val mBinding get() = _binding!!

    private val startPageItems: List<String>
        get() = listOf(
            getString(R.string.main_start_page_home),
            getString(R.string.main_start_page_comic),
            getString(R.string.main_start_page_bookshelf),
        )

    private val fontItems: List<String>
        get() = listOf(
            getString(R.string.main_settings_font_small),
            getString(R.string.main_settings_font_normal),
            getString(R.string.main_settings_font_large),
            getString(R.string.main_settings_font_xlarge),
        )

    private val columnItems: List<String>
        get() = listOf(getString(R.string.main_settings_grid_auto)) + (2..6).map {
            getString(R.string.main_settings_grid_columns_value, it)
        }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = MainFragmentInterfaceSettingsBinding.inflate(inflater, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        immersionPadding(mBinding.root)
        MangaXUiScale.apply(mBinding.root, MangaXPreferencesConfig.mFontScaleSettings)
        mBinding.toolbar.navigateIconClickGap { navigateBack() }

        initChineseConvert()
        initStartPage()
        initFontScales()
        initGridColumns()
    }

    private fun initChineseConvert() {
        mBinding.chineseConvertSwitch.isChecked = MangaXPreferencesConfig.mChineseConvert
        mBinding.chineseConvertSwitch.setOnCheckedChangeListener { _, checked ->
            MangaXPreferencesConfig.saveChineseConvert(checked)
            toast(getString(mangaR.string.mangax_restart_effect))
        }
    }

    private fun startPageIndex(): Int =
        MangaXPreferencesConfig.mStartPage.coerceIn(0, 2)

    private fun initStartPage() {
        val row = mBinding.rowStartPage.root
        mBinding.rowStartPage.rowTitle.text = getString(R.string.main_settings_start_page)
        mBinding.rowStartPage.rowArrow.visibility = View.GONE
        mBinding.rowStartPage.rowValue.text = startPageItems[startPageIndex()]

        row.setOnClickListener {
            MangaXSelectionMenu.show(row, startPageItems, startPageIndex()) { index ->
                MangaXPreferencesConfig.saveStartPage(index)
                mBinding.rowStartPage.rowValue.text = startPageItems[index]
            }
        }
    }

    /** 字号 → 菜单下标（取最接近的一档，避免浮点误差导致匹配不到） */
    private fun fontIndex(scale: Float): Int {
        var best = 1
        var bestDiff = Float.MAX_VALUE
        MangaXUiScale.STEPS.forEachIndexed { index, step ->
            val diff = kotlin.math.abs(step - scale)
            if (diff < bestDiff) { bestDiff = diff; best = index }
        }
        return best
    }

    private fun initFontScales() {
        bindFontRow(
            row = mBinding.rowFontSettings,
            title = getString(R.string.main_settings_font_scale_settings),
            current = MangaXPreferencesConfig.mFontScaleSettings,
        ) {
            MangaXPreferencesConfig.saveFontScaleSettings(it)
            // 本页字号已经按旧值解析过，重进设置页才会变；这里明确告知，避免用户以为没生效
            toast(getString(mangaR.string.mangax_restart_effect))
        }

        bindFontRow(
            row = mBinding.rowFontComic,
            title = getString(R.string.main_settings_font_scale_comic),
            current = MangaXPreferencesConfig.mFontScaleComic,
        ) {
            MangaXPreferencesConfig.saveFontScaleComic(it)
            toast(getString(mangaR.string.mangax_restart_effect))
        }

        bindFontRow(
            row = mBinding.rowFontDetail,
            title = getString(R.string.main_settings_font_scale_detail),
            current = MangaXPreferencesConfig.mFontScaleDetail,
        ) {
            MangaXPreferencesConfig.saveFontScaleDetail(it)
            toast(getString(mangaR.string.mangax_restart_effect))
        }
    }

    private fun bindFontRow(
        row: com.crow.module_main.databinding.MainItemSettingRowBinding,
        title: String,
        current: Float,
        onPick: (Float) -> Unit,
    ) {
        row.rowTitle.text = title
        row.rowArrow.visibility = View.GONE
        row.rowValue.text = fontItems[fontIndex(current)]
        row.root.setOnClickListener {
            MangaXSelectionMenu.show(row.root, fontItems, fontIndex(current)) { index ->
                row.rowValue.text = fontItems[index]
                onPick(MangaXUiScale.STEPS[index])
            }
        }
    }

    private fun initGridColumns() {
        val current = MangaXPreferencesConfig.mGridColumns
        val index = if (current <= 0) 0 else (current - 2).coerceIn(0, 4) + 1

        mBinding.rowGridColumns.rowTitle.text = getString(R.string.main_settings_grid_columns)
        mBinding.rowGridColumns.rowArrow.visibility = View.GONE
        mBinding.rowGridColumns.rowValue.text = columnItems[index]

        mBinding.rowGridColumns.root.setOnClickListener {
            MangaXSelectionMenu.show(mBinding.rowGridColumns.root, columnItems, index) { picked ->
                val columns = if (picked == 0) 0 else picked + 1
                MangaXPreferencesConfig.saveGridColumns(columns)
                mBinding.rowGridColumns.rowValue.text = columnItems[picked]
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
