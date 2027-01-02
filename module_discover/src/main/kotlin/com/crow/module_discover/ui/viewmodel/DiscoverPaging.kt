package com.crow.module_discover.ui.viewmodel

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import java.net.HttpURLConnection

/** 每次建立分页时固定筛选条件。 */
internal data class DiscoverQuery(
    val order: String,
    val theme: String,
    val region: String = "",
)

/** 分页请求直接返回结果给 Paging，避免每页向页面事件通道发送状态。 */
internal suspend fun <R, T : Any> readDiscoverPage(
    source: () -> Flow<MangaXResultResp<R>>,
    page: (R) -> OffsetPage<T>,
): OffsetPage<T> {
    val result = source().first()
    check(result.mCode == HttpURLConnection.HTTP_OK) { result.errorText() }
    return page(result.mResults)
}

internal fun <R, T : Any> discoverSource(
    label: String,
    source: (Int, Int) -> Flow<MangaXResultResp<R>>,
    page: (R) -> OffsetPage<T>,
): OffsetPagingSource<T> =
    OffsetPagingSource(label) { position, size ->
        readDiscoverPage({ source(position, size) }, page)
    }

/** 每个页面独立替换缓存，旧查询随作用域取消。 */
internal fun <R, T : Any> discoverPager(
    cache: PagingCacheScope,
    label: String,
    source: (Int, Int) -> Flow<MangaXResultResp<R>>,
    initialOffset: Int = 0,
    page: (R) -> OffsetPage<T>,
): Flow<PagingData<T>> =
    Pager(
        config = PagingConfig(pageSize = 30, initialLoadSize = 30, enablePlaceholders = true),
        initialKey = initialOffset,
        pagingSourceFactory = {
            discoverSource(label, source, page)
        },
    ).flow.flowOn(Dispatchers.IO).cachedIn(cache.replace())
