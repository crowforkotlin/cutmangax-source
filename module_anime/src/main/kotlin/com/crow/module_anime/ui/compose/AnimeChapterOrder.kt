package com.crow.module_anime.ui.compose

/**
 * 把剧集列表的显示下标映射回源列表下标。
 *
 * 倒序只改变展示顺序，不复制也不重排源列表；点击回调仍使用源下标，
 * 因此首播（源下标 0）与连播的原始顺序不受显示排序影响。
 */
internal fun animeChapterSourceIndex(
    displayIndex: Int,
    count: Int,
    descending: Boolean,
): Int = if (descending) count - 1 - displayIndex else displayIndex
