package com.crow.module_home.network

import com.crow.base.tools.network.asMultipartBodyPart
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.resp.MangaXResultResp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import java.io.File

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_home/src/main/kotlin/com/crow/module_home/model
 * @Time: 2023/3/6 9:12
 * @Author: CrowForKotlin
 * @Description: HomeRepository
 * @formatter:on
 **************************/
class HomeRepository(
    private val service: HomeService,
) {
    fun getSearchComicUpdate(pathword: String) = service.getSearchComicUpdate(pathword).flowOn(Dispatchers.IO)

    fun getSearchNovelUpdate(pathword: String) = service.getSearchNovelUpdate(pathword).flowOn(Dispatchers.IO)

    fun getHomePage() = service.getHomePage().flowOn(Dispatchers.IO)

    fun getRecPageByRefresh(
        limit: Int,
        start: Int,
    ) = service.getRecPage(start, limit).flowOn(Dispatchers.IO)

    /** 推荐池耗尽后用热门榜单真分页兜底 */
    fun getPopularComics(
        limit: Int,
        start: Int,
    ) = service.getPopularComics(start, limit.coerceAtMost(TOPIC_LIMIT_MAX)).flowOn(Dispatchers.IO)

    fun getTopic(
        pathword: String,
        start: Int,
        limit: Int,
    ) = service.getTopic(pathword, start, limit.coerceAtMost(TOPIC_LIMIT_MAX)).flowOn(Dispatchers.IO)

    fun doSearchComic(
        keyword: String,
        type: String,
        start: Int,
        limit: Int,
    ) = service.doSearchComic(keyword, type, start, limit.coerceAtMost(SEARCH_LIMIT_MAX)).flowOn(Dispatchers.IO)

    fun doSearchNovel(
        keyword: String,
        type: String,
        start: Int,
        limit: Int,
    ) = service.doSearchNovel(keyword, type, start, limit.coerceAtMost(SEARCH_LIMIT_MAX)).flowOn(Dispatchers.IO)

    fun getTopicInfo(pathword: String) = service.getTopicInfo(pathword).flowOn(Dispatchers.IO)

    companion object {
        /**
         * 服务端上限：搜索类 `limit` 超过 30 直接返回 `code:210`（而不是静默截断），
         * 表现成"搜索框一直转圈、拿不到任何结果"。
         *
         * Paging 的 `loadSize` 会随跳转增长，越过上限是必然的，所以在仓库层收口一次，
         * 不依赖每个 PagingConfig 都刚好设小。
         */
        const val SEARCH_LIMIT_MAX = 30

        /** 专题作品同样是 30 上限；`/comics` 是 50（静默截断，不报错）。 */
        const val TOPIC_LIMIT_MAX = 30
    }
}
