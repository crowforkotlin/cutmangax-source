package com.crow.mangax.tools.extensions

import android.view.View
import androidx.appcompat.widget.PopupMenu

/**
 * 右下角弹出的单选菜单。
 *
 * 用于"点一行 → 在行尾下方弹出选项"，取代"把所有选项平铺在页面上"的写法：
 * 选项一多时平铺会让页面变成表单，而折叠成一行更接近 iOS / Material 的设置页习惯。
 */
object MangaXSelectionMenu {
    /**
     * @param anchor 触发弹出的视图（通常是整行），菜单会贴它的右下角展开
     * @param items 选项文案
     * @param checked 当前选中下标，传 -1 表示无选中
     * @param onPick 选中回调，返回下标
     */
    fun show(
        anchor: View,
        items: List<String>,
        checked: Int,
        onPick: (Int) -> Unit,
    ) {
        val popup = PopupMenu(anchor.context, anchor)
        popup.menu.setGroupCheckable(0, true, true)
        items.forEachIndexed { index, text ->
            popup.menu.add(0, index, index, text).apply {
                isCheckable = true
                isChecked = index == checked
            }
        }
        popup.setOnMenuItemClickListener { item ->
            onPick(item.itemId)
            true
        }
        // 贴行尾右下角展开；默认是靠左，视觉上与点击位置脱节
        popup.gravity = android.view.Gravity.END
        popup.show()
    }
}
