package com.crow.module_book.reader

/** 音量键只决定翻页先后，阅读方向与点击区域由各阅读器独立处理。 */
internal fun volumePageDirection(
    volumeUp: Boolean,
    reversed: Boolean,
): Int = if (volumeUp xor reversed) -1 else 1
