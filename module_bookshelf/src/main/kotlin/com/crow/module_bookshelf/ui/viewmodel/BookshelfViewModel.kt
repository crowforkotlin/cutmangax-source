package com.crow.module_bookshelf.ui.viewmodel

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.MangaXPreferencesConfig.mUpdatePrefix
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.model.intent.BookshelfIntent
import com.crow.module_bookshelf.model.source.BookshelfComicDataSource
import com.crow.module_bookshelf.model.source.BookshelfNovelDataSource
import com.crow.module_bookshelf.network.BookShelfRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_bookshelf/src/main/java/com/crow/module_bookshelf
 * @Time: 2023/3/7 22:34
 * @Author: CrowForKotlin
 * @Description: BookShelfViewModel
 * @formatter:on
 **************************/
class BookshelfViewModel(val repository: BookShelfRepository) : BaseMviViewModel<BookshelfIntent>() {

    var mComicFlowPager : Flow<PagingData<MangaAdapterBean>>? by mutableStateOf(null)
        private set
    var mNovelFlowPager : Flow<PagingData<MangaAdapterBean>>? by mutableStateOf(null)
        private set
    var mComicTotal: Int = 0
        private set
    var mNovelTotal: Int = 0
        private set

    private var mOrder = if (mUpdatePrefix) "-datetime_updated" else "-datetime_modifier"

    /** 当前排序字段（含升降序前缀）；Route 用它判断要不要重建分页流 */
    val currentOrder: String get() = mOrder

    // 默认加载20页 第一次初始化加载的大小默认为 （PageSize * 3）这里也设置成20
    fun getBookshelfComic(intent: BookshelfIntent.GetComic) {
        mComicFlowPager = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                BookshelfComicDataSource { position, pagesize ->
                    flowResult(repository.getBookshelfComic(position, pagesize, mOrder), intent) { value ->
                        if (mComicTotal == 0) mComicTotal = value.mResults.mTotal.orZero()
                        intent.copy(bookshelfComicResp = value.mResults)
                    }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    fun getBookshelfNovel(intent: BookshelfIntent.GetNovel) {
        mNovelFlowPager = Pager(
            config = PagingConfig(
                pageSize = 20,
                initialLoadSize = 20,
                enablePlaceholders = true,
            ),
            pagingSourceFactory = {
                BookshelfNovelDataSource { position, pagesize ->
                    flowResult(repository.getBookshelfNovel(position, pagesize, mOrder), intent) { value ->
                        if (mNovelTotal == 0) mNovelTotal = value.mResults.mTotal.orZero()
                        intent.copy(bookshelfNovelResp = value.mResults)
                    }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    fun sendGetBookshelfInent(order: String) {

        mOrder = order

        // 发送获取书架 “漫画” 的意图 需要动态收集书架状态才可
        input(BookshelfIntent.GetComic())
    }

    override fun dispatcher(intent: BookshelfIntent) {
        when (intent) {
            is BookshelfIntent.GetComic -> getBookshelfComic(intent)
            is BookshelfIntent.GetNovel -> getBookshelfNovel(intent)
        }
    }
}

/** Treats a missing Int as 0 so paging arithmetic keeps compiling. */
internal fun Int?.orZero(): Int = this ?: 0
