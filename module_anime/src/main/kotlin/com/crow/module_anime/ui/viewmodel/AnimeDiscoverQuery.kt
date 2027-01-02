package com.crow.module_anime.ui.viewmodel

import com.crow.base.tools.paging.isOppositeOrderOf

/** 分页源创建时的查询条件，用于判断能否在完整数据上切换方向。 */
internal data class AnimeDiscoverQuery(
    val order: String,
    val year: String,
    val theme: String,
) {
    fun canReuseFor(
        requested: AnimeDiscoverQuery,
        fullyLoaded: Boolean,
    ): Boolean =
        fullyLoaded && year == requested.year && theme == requested.theme &&
            (order == requested.order || isReversedFor(requested.order))

    fun isReversedFor(requestedOrder: String): Boolean = order.isOppositeOrderOf(requestedOrder)
}
