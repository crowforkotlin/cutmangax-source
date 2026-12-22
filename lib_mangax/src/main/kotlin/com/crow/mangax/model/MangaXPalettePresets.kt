package com.crow.mangax.model

/**
 * 主题调色板预设。
 *
 * 24 个色系沿色环每 15° 一档，品牌蓝固定占其中一档。
 * 密度足够让"自定义取色"落到肉眼无差别的一档——XML 主题只能在编译期生成，
 * 运行期无法用任意色值构造主题，所以自定义色是"吸附到最近色系"，
 * 15° 的粒度下与用户所选颜色几乎无法分辨。
 *
 * 本文件由 .toolchain/sync-seeds.js 自动生成，勿手改。
 */
object MangaXPalettePresets {
    /** 顺序即调色板展示顺序，也是主题样式的下标顺序 */
    val SEEDS =
        intArrayOf(
            0xFF2FDA68.toInt(),
            0xFF2FDACC.toInt(),
            0xFF2F85DA.toInt(),
            0xFF3D2FDA.toInt(),
            0xFFA12FDA.toInt(),
            0xFF2F5BD6.toInt(),
            0xFFDA2FAF.toInt(),
            0xFFDA2F4B.toInt(),
            0xFFDA932F.toInt(),
            0xFFBEDA2F.toInt(),
            0xFF5ADA2F.toInt(),
        )

    /** 每档对应的色相（0~360），用于自定义取色时吸附最近档 */
    val HUES = intArrayOf(140, 175, 210, 245, 280, 224, 315, 350, 35, 70, 105)

    /** 品牌蓝下标 */
    val BRAND_INDEX: Int = SEEDS.indexOf(0xFF2F5BD6.toInt()).takeIf { it >= 0 } ?: 0

    /** 默认种子色（品牌蓝） */
    val DEFAULT: Int get() = SEEDS[BRAND_INDEX]

    /** 返回该色在 [SEEDS] 中的下标，未知色值回落到品牌色 */
    fun indexOf(seed: Int): Int = SEEDS.indexOf(seed).takeIf { it >= 0 } ?: BRAND_INDEX

    /** 把任意色值吸附到最近的一档，返回下标 */
    fun nearestIndex(color: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        var best = 0
        var bestDiff = Float.MAX_VALUE
        HUES.forEachIndexed { i, h ->
            var d = kotlin.math.abs(h - hsv[0])
            if (d > 180f) d = 360f - d
            if (d < bestDiff) {
                bestDiff = d
                best = i
            }
        }
        return best
    }
}
