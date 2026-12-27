package com.crow.module_book.reader.novel

import kotlin.math.abs

/** 两种阅读模式共用一份点击分区。中间格始终打开菜单，避免误设后进不了设置。 */
data class NovelTapZones(
    val pattern: String = DEFAULT,
    val reversed: Boolean = false,
) {
    enum class Action(
        val code: Char,
    ) {
        AUTO('a'),
        NEXT('n'),
        PREVIOUS('p'),
        MENU('m'),
    }

    operator fun get(index: Int): Action {
        if (index == CENTER) return Action.MENU
        return Action.entries.firstOrNull { it.code == pattern.getOrNull(index) } ?: Action.AUTO
    }

    fun cycle(index: Int): NovelTapZones {
        if (index !in DEFAULT.indices || index == CENTER) return this
        val actions = Action.entries
        val next = actions[(get(index).ordinal + 1) % actions.size]
        return copy(pattern = DEFAULT.indices.joinToString("") { (if (it == index) next else get(it)).code.toString() })
    }

    /** 仅自动格遵循反向开关，手动指定的方向始终与设置中的标签一致。 */
    fun direction(
        x: Float,
        y: Float,
        width: Int,
        height: Int,
    ): Int {
        if (width <= 0 || height <= 0) return 0
        val col = (x * 3 / width).toInt().coerceIn(0, 2)
        val row = (y * 3 / height).toInt().coerceIn(0, 2)
        return when (get(row * 3 + col)) {
            Action.MENU -> 0
            Action.NEXT -> 1
            Action.PREVIOUS -> -1
            Action.AUTO -> {
                val dx = x - width / 2f
                val dy = y - height / 2f
                val forward = if (abs(dx) >= abs(dy)) dx > 0 else dy > 0
                if (forward != reversed) 1 else -1
            }
        }
    }

    companion object {
        const val DEFAULT = "aaaamaaaa"
        const val CENTER = 4

        fun restore(
            pattern: String?,
            reversed: Boolean,
        ): NovelTapZones? {
            if (pattern == null || pattern.length != DEFAULT.length || pattern[CENTER] != Action.MENU.code) return null
            if (pattern.any { code -> Action.entries.none { it.code == code } }) return null
            return NovelTapZones(pattern, reversed)
        }
    }
}
