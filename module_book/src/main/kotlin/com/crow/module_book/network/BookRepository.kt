package com.crow.module_book.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.resp.MangaXResultResp
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/network
 * @Time: 2023/3/13 23:36
 * @Author: CrowForKotlin
 * @Description: ContainerRepository
 * @formatter:on
 **************************/
class BookRepository(
    private val service: ComicService,
) {
    fun getComicInfo(pathword: String) = service.getComicInfo(pathword)

    /**
     * 章节列表。
     *
     * `limit` 上限 500：超过时服务端返回 `code:210` + "請確認輸入值小於或等於 500"，
     * 整个章节表变成错误信封；不传则默认 20。收口放在仓库层，调用点可以放心传大值。
     */
    fun getComicChapter(
        pathword: String,
        group: String,
        start: Int,
        limit: Int = 100,
    ): Flow<MangaXResultResp<JsonElement>> {
        val result = service.getComicChapter(pathword, group, start, limit.coerceIn(1, CHAPTER_LIMIT_MAX))
        return result
    }

    /**
     * 章节图片。
     *
     * `/chapter/{uuid}` 对游客与登录用户都返回全部页面（实测 `size` 与 `contents`
     * 等长），所以这里没有登录态分支：旧的两条路径 (`chapter2download` 需 token、
     * `chapter2` 只给 5 张) 在详情组主机上都已 404。
     */
    fun getComicPage(
        pathword: String,
        uuid: String,
    ) = service.getComicPage(pathword, uuid)

    // 下载和相邻章节预加载只取公开内容，不携带当前账号的阅读身份。
    fun getBackgroundComicPage(
        pathword: String,
        uuid: String,
    ) = service.getComicPage(pathword, uuid, backgroundHeaders(MangaXPreferencesConfig.mCopyDetailHeader))

    fun syncComicReadProgress(
        pathword: String,
        uuid: String,
        headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ) = service.syncComicReadProgress(pathword, uuid, headers = headers)

    fun getComicBrowserHistory(pathword: String) = service.getComicBrowserHistory(pathword)

    fun getNovelInfo(pathword: String) = service.getNovelInfo(pathword)

    fun getNovelPage(novelPageUrl: String) = service.getNovelPage(novelPageUrl)

    fun getNovelChapter(pathword: String) = service.getNovelChapter(pathword)

    // 后台缓存不应以当前账号产生阅读历史。
    fun getBackgroundNovelVolume(
        pathword: String,
        volumeId: String,
    ) = service.getNovelCatelogueByVolume(pathword, volumeId, backgroundHeaders(MangaXPreferencesConfig.mCopyHeader))

    fun getNovelCatelogueByVolume(
        pathword: String,
        volumeId: String,
        headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ) = service.getNovelCatelogueByVolume(pathword, volumeId, headers)

    fun getNovelBrowserHistory(pathword: String) = service.getNovelBrowserHistory(pathword)

    fun addComicToBookshelf(
        comicId: String,
        isCollect: Int,
    ) = service.addComicToBookshelf(comicId, isCollect)

    fun addNovelToBookshelf(
        novelId: String,
        isCollect: Int,
    ) = service.addNovelToBookshelf(novelId, isCollect)

    fun getComicComment(
        chapterId: String,
        position: Int,
        pagesize: Int,
    ) = service.getComicComment(chapterId, position, pagesize)

    fun getComicTotalComment(
        comicId: String,
        position: Int,
        pagesize: Int,
    ) = service.getComicTotalComment(comicId, position, pagesize)

    fun submitComment(
        chapterId: String,
        content: String,
    ) = service.submitComment(chapterId, content)

    fun submitComicTotalComment(
        comicId: String,
        content: String,
    ) = service.submitTotalComment(comicId, content)

    companion object {
        /** `/comic/{pw}/group/{g}/chapters` 的 `limit` 上限；超限是 `code:210`，不是截断。 */
        const val CHAPTER_LIMIT_MAX = 500
    }
}

internal fun backgroundHeaders(headers: Map<String, String>): Map<String, String> =
    headers.filterKeys { !it.equals("authorization", ignoreCase = true) }
