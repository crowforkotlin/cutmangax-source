package com.crow.module_bookshelf.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_bookshelf.model.resp.BookshelfComicResp
import com.crow.module_bookshelf.model.resp.BookshelfNovelResp

open class BookshelfIntent : BaseMviIntent() {
    data class GetComic(
        val bookshelfComicResp: BookshelfComicResp? = null,
        val initialOffset: Int = 0,
    ) : BookshelfIntent()

    data class GetNovel(
        val bookshelfNovelResp: BookshelfNovelResp? = null,
        val initialOffset: Int = 0,
    ) : BookshelfIntent()
}
