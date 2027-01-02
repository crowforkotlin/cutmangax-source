package com.crow.base.tools.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.crow.base.application.AppMessage
import kotlinx.coroutines.CancellationException

/**
 * 偏移量分页接口的一页结果。
 *
 * [rawCount] 是服务端当页返回的原始条数，默认等于 [items] 的条数。书架等数据源会对
 * 列表执行过滤，此时 [items] 会比服务端返回的原始条数少；偏移推进、limit 校验与
 * 向前补齐都必须基于原始条数，否则过滤掉个别空记录后会重复请求同一偏移或死循环。
 */
data class OffsetPage<T : Any>(
    val items: List<T>,
    val total: Int?,
    val rawCount: Int = items.size,
)

/** 漫画、轻小说、番剧与历史记录共用的偏移量分页源。 */
class OffsetPagingSource<T : Any>(
    private val label: String = AppMessage.PAGE(),
    private val fetch: suspend (offset: Int, limit: Int) -> OffsetPage<T>?,
) : PagingSource<Int, T>() {
    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        val start = page.prevKey ?: 0
        // 末页可能只有一两条，向前补足一屏，避免刷新时可见区域只剩占位。
        return if (page.nextKey == null && page.data.size < state.config.initialLoadSize) {
            (start + page.data.size - state.config.initialLoadSize).coerceAtLeast(0)
        } else {
            start
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> =
        try {
            val key = params.key ?: 0
            // 向前加载时，key 是已展示区间的起点。靠近首页时缩小请求，避免重复。
            val prepend = params is LoadParams.Prepend
            var offset = if (prepend) (key - params.loadSize).coerceAtLeast(0) else key
            val limit = if (prepend) key - offset else params.loadSize
            var page = read(offset, limit)
            // 更换筛选条件后原位置可能越界，已知总数时补最后一屏，未知时才回退到首屏。
            if (params is LoadParams.Refresh && offset > 0 && page.rawCount == 0) {
                val total = page.total?.takeIf { it in 1..offset }
                offset = if (total == null || !params.placeholdersEnabled) 0 else (total - limit).coerceAtLeast(0)
                page = read(offset, limit)
            }
            val data = page.items.toMutableList()
            var consumed = page.rawCount
            // 服务端可能限制单次条数。向前加载必须补齐到已有记录之前，否则中间会漏条目。
            if (prepend) {
                while (consumed < limit) {
                    if (consumed == 0 || page.rawCount == 0) {
                        throw IllegalStateException(AppMessage.PAGE_CHANGE(label))
                    }
                    val more = read(offset + consumed, limit - consumed)
                    if (more.rawCount == 0) {
                        throw IllegalStateException(AppMessage.PAGE_CHANGE(label))
                    }
                    data.addAll(more.items)
                    consumed += more.rawCount
                }
            }
            val end = offset + consumed
            val total = page.total?.takeIf { it > 0 }
            val hasMore = if (total != null) end < total else consumed == limit
            LoadResult.Page(
                data = data,
                prevKey = offset.takeIf { it > 0 },
                nextKey = end.takeIf { consumed > 0 && (prepend || hasMore) },
                // 仅为刷新锚点之前的记录留位，尾部仍按需追加。否则刷新会压缩列表并跳顶。
                itemsBefore = offset,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LoadResult.Error(error)
        }

    private suspend fun read(
        offset: Int,
        limit: Int,
    ): OffsetPage<T> {
        val page = checkNotNull(fetch(offset, limit)) { AppMessage.PAGE_MISSING(label) }
        check(page.rawCount >= page.items.size) { AppMessage.PAGE_COUNT(label) }
        check(page.rawCount <= limit) { AppMessage.PAGE_LIMIT(label) }
        return page
    }
}
