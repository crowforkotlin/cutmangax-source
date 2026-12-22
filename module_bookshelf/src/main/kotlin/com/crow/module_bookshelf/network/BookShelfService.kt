package com.crow.module_bookshelf.network

import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.module_bookshelf.model.resp.BookshelfComicResp
import com.crow.module_bookshelf.model.resp.BookshelfNovelResp
import kotlinx.coroutines.flow.Flow
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Query

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_bookshelf/src/main/kotlin/com/crow/module_bookshelf/network
 * @Time: 2023/3/22 23:53
 * @Author: CrowForKotlin
 * @Description: BookShelfService
 * @formatter:on
 **************************/
interface BookShelfService {
    @GET(MangaXStrings.URL.BookshelfComic)
    fun getBookshlefComic(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<BookshelfComicResp>>

    @GET(MangaXStrings.URL.BookshelfNovel)
    fun getBookshlefNovel(
        @Query("offset") start: Int,
        @Query("limit") limit: Int,
        @Query("ordering") order: String,
        @HeaderMap headers: Map<String, String> = MangaXPreferencesConfig.mCopyHeader,
    ): Flow<MangaXResultResp<BookshelfNovelResp>>
}
