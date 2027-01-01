package com.crow.module_home.ui.compose

import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.tools.extensions.resolvePosterGridColumns
import com.crow.mangax.tools.extensions.resolveWorkListColumns

internal const val SEARCH_GRID_HORIZONTAL_PADDING_DP = POSTER_GRID_HORIZONTAL_PADDING_DP
internal const val SEARCH_GRID_SPACING_DP = POSTER_GRID_SPACING_DP

internal data class SearchGridLayout(
    val fixedColumns: Int,
)

internal fun resolveSearchGridLayout(
    poster: Boolean,
    fixed: Int,
    fontScale: Float,
    availableWidth: Float,
    windowWidth: Float = availableWidth,
): SearchGridLayout {
    val columns =
        if (poster) {
            resolvePosterGridColumns(availableWidth, fontScale, fixed, windowWidth)
        } else {
            resolveWorkListColumns(availableWidth, fontScale, windowWidth)
        }
    return SearchGridLayout(columns)
}
