package com.crow.module_main.ui.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.module_main.model.intent.MainIntent
import com.crow.module_main.model.resp.comic_history.ComicHistoryResult
import com.crow.module_main.model.resp.novel_history.NovelHistoryResult
import com.crow.module_main.network.MainRepository
import com.crow.module_main.ui.compose.history.CloudHistoryMemory
import com.crow.module_main.ui.compose.history.LocalHistorySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn

class HistoryViewModel(
    val repository: MainRepository,
) : BaseMviViewModel<MainIntent>() {
    private var mOrder: String = ""

    internal var localSnapshot: LocalHistorySnapshot? = null
    internal val comicSearchMemory = CloudHistoryMemory<ComicHistoryResult>()
    internal val novelSearchMemory = CloudHistoryMemory<NovelHistoryResult>()

    // 暴露的 漫画流
    var mComicHistoryFlowPager: Flow<PagingData<ComicHistoryResult>>? = null
        private set

    // 暴露的 轻小说流
    var mNovelHistoryFlowPager: Flow<PagingData<NovelHistoryResult>>? = null
        private set

    private fun getComicHistory(intent: MainIntent.GetComicHistory) {
        if (mComicHistoryFlowPager != null) return
        mComicHistoryFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<ComicHistoryResult>(AppMessage.HISTORY()) { position, pageSize ->
                        flowResult(
                            repository.getComicHistory(
                                offset = position,
                                limit = pageSize,
                                order = mOrder,
                            ),
                            intent,
                        ) { value -> intent.copy(comic = value.mResults) }
                            .mResults
                            .let { OffsetPage(it.mList, it.mTotal) }
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun getNovelHistory(intent: MainIntent.GetNovelHistory) {
        if (mNovelHistoryFlowPager != null) return
        mNovelHistoryFlowPager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<NovelHistoryResult>(AppMessage.HISTORY()) { position, pageSize ->
                        flowResult(
                            repository.getNovelHistory(
                                offset = position,
                                limit = pageSize,
                                order = mOrder,
                            ),
                            intent,
                        ) { value -> intent.copy(novel = value.mResults) }
                            .mResults
                            .let { OffsetPage(it.mList, it.mTotal) }
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    override fun dispatcher(
        intent: MainIntent,
        onEndAction: () -> Unit,
    ) {
        when (intent) {
            is MainIntent.GetComicHistory -> getComicHistory(intent = intent)
            is MainIntent.GetNovelHistory -> getNovelHistory(intent = intent)
        }
        onEndAction()
    }
}
