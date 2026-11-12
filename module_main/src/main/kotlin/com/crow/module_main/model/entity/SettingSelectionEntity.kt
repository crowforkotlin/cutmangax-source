package com.crow.module_main.model.entity

/**
 * 右侧带当前值的设置行。
 *
 * 与 [SettingSwitchEntity] 的区别在交互：开关是二态的，值可以直接在行内改；
 * 这类设置是多选一，行内只负责展示当前值，点开才进入具体选择。
 */
data class SettingSelectionEntity(
    val mID: Int = 0,
    val mResource: Int = 0,
    val mContent: String = "",
    val mValue: String = "",
)
