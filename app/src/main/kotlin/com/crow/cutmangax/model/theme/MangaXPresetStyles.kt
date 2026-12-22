package com.crow.cutmangax.model.theme

import com.crow.cutmangax.R

/**
 * 24 套预设主题样式的资源 id，下标与 MangaXPalettePresets.SEEDS 一一对应。
 *
 * 单独成一个文件：由 .toolchain/sync-seeds.js 生成，
 * 和色值清单同源，避免手写数组漏项或顺序错位。
 */
object MangaXPresetStyles {
    val THEMES =
        intArrayOf(
            R.style.App_Theme_Preset_Green,
            R.style.App_Theme_Preset_Teal,
            R.style.App_Theme_Preset_Blue,
            R.style.App_Theme_Preset_Indigo,
            R.style.App_Theme_Preset_Purple,
            R.style.App_Theme_Preset_Brand,
            R.style.App_Theme_Preset_Magenta,
            R.style.App_Theme_Preset_Rose,
            R.style.App_Theme_Preset_Orange,
            R.style.App_Theme_Preset_Lime,
            R.style.App_Theme_Preset_Olive,
        )
}
