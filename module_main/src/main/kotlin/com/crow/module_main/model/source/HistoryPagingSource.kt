package com.crow.module_main.model.source

import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.CancellationException

internal data class HistoryPage<T : Any>(val items: List<T>, val total: Int?)

/** 漫画和轻小说接口都按偏移量分页。末页没有下一页，不能用下一页反推刷新位置。 */
internal class HistoryPagingSource<T : Any>(
    private val fetch: suspend (offset: Int, limit: Int) -> HistoryPage<T>?,
) : PagingSource<Int, T>() {

    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        val start = page.prevKey ?: 0
        // 末页可能只有一两条，向前补足一屏，避免刷新时可见区域只剩占位。
        return if (page.nextKey == null && page.data.size < state.config.initialLoadSize) {
            (start + page.data.size - state.config.initialLoadSize).coerceAtLeast(0)
        } else start
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        return try {
            val key = params.key ?: 0
            // 向前加载时，key 是已展示区间的起点。靠近首页时缩小请求，避免重复。
            val prepend = params is LoadParams.Prepend
            var offset = if (prepend) (key - params.loadSize).coerceAtLeast(0) else key
            val limit = if (prepend) key - offset else params.loadSize
            var page = read(offset, limit)
            // 其他设备清理记录后原锚点可能已经越界，只在刷新时回到首页重读一次。
            if (params is LoadParams.Refresh && offset > 0 && page.items.isEmpty()) {
                offset = 0
                page = read(offset, limit)
            }
            val data = page.items.toMutableList()
            // 服务端可能限制单次条数。向前加载必须补齐到已有记录之前，否则中间会漏条目。
            if (prepend) {
                while (data.size < limit) {
                    check(data.isNotEmpty()) { "历史记录已变化，请刷新" }
                    val more = read(offset + data.size, limit - data.size)
                    check(more.items.isNotEmpty()) { "历史记录已变化，请刷新" }
                    data.addAll(more.items)
                }
            }
            val end = offset + data.size
            val total = page.total?.takeIf { it > 0 }
            val hasMore = if (total != null) end < total else data.size == limit
            LoadResult.Page(
                data = data,
                prevKey = offset.takeIf { it > 0 },
                nextKey = end.takeIf { data.isNotEmpty() && (prepend || hasMore) },
                // 仅为刷新锚点之前的记录留位，尾部仍按需追加。否则刷新会压缩列表并跳顶。
                itemsBefore = offset,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }

    private suspend fun read(offset: Int, limit: Int): HistoryPage<T> {
        val page = checkNotNull(fetch(offset, limit)) { "历史记录响应缺少数据" }
        check(page.items.size <= limit) { "历史记录条数超出请求范围" }
        return page
    }
}
