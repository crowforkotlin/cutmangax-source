package com.crow.module_book.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.mangax.model.resp.MangaXNullableResultResp
import com.crow.module_book.model.resp.ComicBrowserResp
import com.crow.module_book.model.resp.ComicChapterResp
import com.crow.module_book.model.resp.ComicCommentListResp
import com.crow.module_book.model.resp.ComicCommentResp
import com.crow.module_book.model.resp.ComicInfoResp
import com.crow.module_book.model.resp.ComicPageResp
import com.crow.module_book.model.resp.NovelBrowserResp
import com.crow.module_book.model.resp.NovelCatelogueResp
import com.crow.module_book.model.resp.NovelChapterResp
import com.crow.module_book.model.resp.NovelInfoResp
import com.crow.module_book.model.resp.comic_comment_total.ComicTotalCommentResp
import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody

open class BookIntent : BaseMviIntent() {
    data class GetComicInfoPage(
        val pathword: String = "",
        val comicInfo: ComicInfoResp? = null,
    ) : BookIntent()

    data class GetComicChapter(
        val pathword: String = "",
        val mGroupPathword: String = "default",
        val pos: Int = -1,
        val isChangeGroup: Boolean = false,
        val comicChapter: ComicChapterResp? = null,
        val invalidResp: String? = null,
    ) : BookIntent()

    data class GetComicPage(
        val pathword: String = "",
        val uuid: String = "",
        val isNext: Boolean = false,
        val comicpage: ComicPageResp? = null,
        val isReloadEnable: Boolean = false,
    ) : BookIntent()

    data class GetComicBrowserHistory(
        val pathword: String = "",
        val comicBrowser: ComicBrowserResp? = null,
        val shelfRevision: Long = 0,
    ) : BookIntent()

    data class GetNovelInfoPage(
        val pathword: String = "",
        val novelInfo: NovelInfoResp? = null,
        val locationScope: String = "",
    ) : BookIntent()

    data class GetNovelChapter(
        val pathword: String = "",
        val novelChapter: NovelChapterResp? = null,
        val invalidResp: String? = null,
        val locationScope: String = "",
    ) : BookIntent()

    data class GetNovelBrowserHistory(
        val pathword: String = "",
        val novelBrowser: NovelBrowserResp? = null,
        val shelfRevision: Long = 0,
    ) : BookIntent()

    data class GetNovelPage(
        val pathword: String = "",
        val uuid: String = "",
        val novelPage: ResponseBody? = null,
    ) : BookIntent()

    data class AddComicToBookshelf(
        val comicId: String = "",
        val isCollect: Int = 0,
        val baseResultResp: MangaXNullableResultResp<JsonElement?>? = null,
        val requestId: Long = 0,
    ) : BookIntent()

    data class AddNovelToBookshelf(
        val novelId: String = "",
        val isCollect: Int = 0,
        val baseResultResp: MangaXNullableResultResp<JsonElement?>? = null,
        val requestId: Long = 0,
    ) : BookIntent()

    data class GetComicComment(
        val chapterId: String = "",
        val commentResp: ComicCommentListResp? = null,
    ) : BookIntent()

    data class SubmitComment(
        val chapterId: String = "",
        val content: String = "",
        val resp: MangaXNullableResultResp<ComicCommentResp?>? = null,
    ) : BookIntent()

    data class GetComicTotalComment(
        val comicId: String = "",
        val resp: ComicTotalCommentResp? = null,
    ) : BookIntent()

    data class SubmitComicTotalComment(
        val comicId: String = "",
        val content: String = "",
        val resp: MangaXNullableResultResp<JsonElement?>? = null,
    ) : BookIntent()
}
