package com.crow.mangax.tools.extensions

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.crow.mangax.R

/**
 * 按页面调整字号。
 *
 * 实现方式是布局解析完成后遍历视图树，把 TextView 的字号按比例放大。
 *
 * 为什么不用 `createConfigurationContext` 改 fontScale：
 * 那个 Context 不带 app 主题，Material 组件（AppBarLayout、MaterialSwitch 等）在构造时
 * 需要读取主题属性，会直接抛 `The style on this component requires your app theme to be
 * Theme.AppCompat`——设置页因此崩溃过。遍历视图树没有这个问题，也不影响主题、配色和
 * 系统无障碍字体缩放（系统那一层已经在解析布局时结算完了）。
 */
object MangaXUiScale {
    const val MIN = 0.8f
    const val MAX = 1.6f

    const val SMALL = 1.00f
    const val NORMAL = 1.15f
    const val LARGE = 1.30f
    const val EXTRA_LARGE = 1.45f

    /** 可选倍率，顺序与设置页菜单一致 */
    val STEPS = floatArrayOf(SMALL, NORMAL, LARGE, EXTRA_LARGE)

    /**
     * 对整棵视图树应用倍率。
     *
     * 用 tag 记录原始字号，避免重复调用（切换页面、无效重新布局）时被反复放大。
     */
    fun apply(
        root: View,
        scale: Float,
    ) {
        val safe = scale.coerceIn(MIN, MAX)
        if (safe == 1f) return
        scaleTree(root, safe)
    }

    private fun scaleTree(
        view: View,
        scale: Float,
    ) {
        if (view is TextView) {
            val tag = view.getTag(R.id.mangax_tag_font_scale)
            val base =
                if (tag is Float) {
                    tag
                } else {
                    view.textSize.also {
                        view.setTag(R.id.mangax_tag_font_scale, it)
                    }
                }
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * scale)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                scaleTree(view.getChildAt(i), scale)
            }
        }
    }
}
