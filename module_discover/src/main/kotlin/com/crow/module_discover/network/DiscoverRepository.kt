package com.crow.module_discover.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discover/src/main/kotlin/com/crow/module_discover/network
 * @Time: 2023/3/29 11:28
 * @Author: CrowForKotlin
 * @Description: DiscoveryRepository
 * @formatter:on
 **************************/
class DiscoverRepository(
    val service: DiscoverService,
) {
    fun getComicTag() = service.getComicTag().flowOn(Dispatchers.IO)

    fun getComicHome(
        start: Int,
        limit: Int,
        order: String,
        theme: String,
        region: String,
        author: String? = null,
    ) = service
        .getComicHome(
            start,
            limit.coerceAtMost(COMIC_LIMIT_MAX),
            order = order,
            theme = theme,
            region = region,
            author = author,
        ).flowOn(Dispatchers.IO)

    fun getNovelTag() = service.getNovelTag().flowOn(Dispatchers.IO)

    fun getNovelHome(
        start: Int,
        limit: Int,
        order: String,
        theme: String = "",
        author: String? = null,
    ) = service.getNovelHome(start, limit.coerceAtMost(NOVEL_LIMIT_MAX), order, theme, author).flowOn(Dispatchers.IO)

    companion object {
        /**
         * `/api/v3/comics` 的 `limit` 上限。
         *
         * 超限时服务端**静默截到 50** 并保持 `code:200`，不会报错；后果是分页器按
         * 请求条数推进 offset，每页少拿的部分被跳过，列表出现空洞。因此按实际返回条数
         * 推进 offset 的 Paging 必须在这里收口。
         */
        const val COMIC_LIMIT_MAX = 50

        /** `/api/v3/books` 同样是 50，超过静默截断。 */
        const val NOVEL_LIMIT_MAX = 50
    }
}
