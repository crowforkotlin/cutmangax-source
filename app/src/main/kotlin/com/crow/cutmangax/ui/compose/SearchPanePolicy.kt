package com.crow.cutmangax.ui.compose

internal const val SEARCH_PANE_GAP_DP = 20f

/** 侧栏需要同时容纳可读的搜索列表和详情。 */
internal fun supportsSearchDetailPane(
    widthDp: Int,
    heightDp: Int,
): Boolean = widthDp >= 1000 && heightDp >= 480 && widthDp > heightDp

internal fun searchPaneListWidth(width: Float): Float = (width * 0.38f).coerceIn(340f, 520f)

internal enum class SearchPanePresentation {
    Hidden,
    Split,
    Overlay,
}

internal fun searchPanePresentation(
    split: Boolean,
    open: Boolean,
): SearchPanePresentation =
    when {
        !open -> SearchPanePresentation.Hidden
        split -> SearchPanePresentation.Split
        else -> SearchPanePresentation.Overlay
    }
