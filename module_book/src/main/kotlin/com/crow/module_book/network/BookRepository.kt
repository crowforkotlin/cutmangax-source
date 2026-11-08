package com.crow.module_book.network

import kotlinx.serialization.json.JsonElement
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.resp.MangaXResultResp
import kotlinx.coroutines.flow.Flow

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_main/src/main/kotlin/com/crow/module_main/network
 * @Time: 2023/3/13 23:36
 * @Author: CrowForKotlin
 * @Description: ContainerRepository
 * @formatter:on
 **************************/
class BookRepository(private val service: ComicService) {

    fun getComicInfo(pathword: String) = service.getComicInfo(pathword)

    fun getComicChapter(pathword: String, group: String, start: Int, limit: Int = 100): Flow<MangaXResultResp<JsonElement>> {
        val result = service.getComicChapter(pathword, group, start, limit)
        return result
    }

    /**
     * 章节图片。
     *
     * 登录态走 `chapter2download`（返回全部页）；未登录时该接口返回 401
     * （`Authentication credentials were not provided.` / `Invalid token header...`），
     * 因此游客分支改走 `chapter2`，能拿到 5 张试看图而不是报错。
     */
    fun getComicPage(pathword: String, uuid: String) =
        if (MangaXPreferencesConfig.mCopyToken.isNotBlank()) service.getComicPage(pathword, uuid)
        else service.getComicPageAsGuest(pathword, uuid)

    fun getComicBrowserHistory(pathword: String) = service.getComicBrowserHistory(pathword)

    fun getNovelInfo(pathword: String) = service.getNovelInfo(pathword)

    fun getNovelPage(novelPageUrl: String) = service.getNovelPage(novelPageUrl)

    fun getNovelChapter(pathword: String) = service.getNovelChapter(pathword)


    fun getNovelCatelogueByVolume(pathword: String, volumeId: String) =
        service.getNovelCatelogueByVolume(pathword, volumeId)

    fun getNovelBrowserHistory(pathword: String) = service.getNovelBrowserHistory(pathword)

    fun addComicToBookshelf(comicId: String, isCollect: Int) = service.addComicToBookshelf(comicId, isCollect)

    fun addNovelToBookshelf(novelId: String, isCollect: Int) = service.addNovelToBookshelf(novelId, isCollect)

    fun getComicComment(chapterId: String, position: Int, pagesize: Int) = service.getComicComment(chapterId, position, pagesize)

    fun getComicTotalComment(comicId: String, position: Int, pagesize: Int) = service.getComicTotalComment(comicId, position, pagesize)

    fun submitComment(chapterId: String, content: String) = service.submitComment(chapterId, content)

    fun submitComicTotalComment(comicId: String, content: String) = service.submitTotalComment(comicId, content)
}
