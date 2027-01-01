package com.crow.module_discover.ui.viewmodel

/** 标签尚未加载时保留路径，确认路径失效后才恢复全部。 */
internal fun resolveBrowseQuery(
    active: Boolean,
    query: DiscoverQuery,
    themes: List<String>?,
    regions: List<String>? = null,
): DiscoverQuery? {
    if (!active) return null
    return query.copy(
        theme = resolveBrowsePath(query.theme, themes),
        region = resolveBrowsePath(query.region, regions),
    )
}

/** 标签尚未加载时保留路径，确认失效后才恢复全部。 */
internal fun resolveBrowsePath(
    path: String,
    available: List<String>?,
): String = path.takeIf { it.isEmpty() || available == null || it in available }.orEmpty()

/** 标签重排后仍显示已选路径，避免截断列表使筛选失去选中状态。 */
internal fun <T> visibleBrowseTags(
    tags: List<T>,
    selected: String,
    path: (T) -> String,
): List<T> {
    val visible = tags.take(25)
    val selectedTag = tags.firstOrNull { path(it) == selected && selected.isNotEmpty() }
    return if (selectedTag != null && selectedTag !in visible) visible + selectedTag else visible
}
