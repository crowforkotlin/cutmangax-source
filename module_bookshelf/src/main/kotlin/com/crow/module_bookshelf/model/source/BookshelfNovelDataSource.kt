package com.crow.module_bookshelf.model.source

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.model.resp.BookshelfNovelResp

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_bookshelf/src/main/kotlin/com/crow/module_bookshelf/model/source
 * @Time: 2023/3/23 0:42
 * @Author: CrowForKotlin
 * @Description: BookShelfDataSource
 * @formatter:on
 **************************/
class BookshelfNovelDataSource(val onPage: suspend (position: Int, pageSize: Int) -> BookshelfNovelResp?) : PagingSource<Int, MangaAdapterBean>() {

    companion object {
        private const val START_POSITION = 0
        private const val LOAD_POSITION = 20
    }

    // 当刷新时调用
    override fun getRefreshKey(state: PagingState<Int, MangaAdapterBean>): Int? {

        // 获取最近的结尾页面位置
        val anchorPage = state.closestPageToPosition(state.anchorPosition ?: return null)

        // 刷新后重载的Load函数返回值会让nextKey + 20 此时判断nextKey 不为空则 -20 即 position为 + 20 - 20 原封不
        return anchorPage?.prevKey?.plus(LOAD_POSITION) ?: anchorPage?.nextKey?.minus(LOAD_POSITION)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MangaAdapterBean> {

        // 获取起点位置
        val position = params.key ?: START_POSITION

        // 下一个位置
        val nextPos = position + LOAD_POSITION

        return try {

            // 获取轻小说书架集
            val result = (onPage(position, params.loadSize) ?: return LoadResult.Page(mutableListOf(), null, null))

            // mNovel is optional in the payload, so entries without one are skipped
            // instead of failing the whole page.
            val beans = result.mList.mapNotNull { item ->
                val novel = item.mNovel ?: return@mapNotNull null
                MangaAdapterBean(
                    mUuid = novel.mUuid.orEmpty(),
                    mName = novel.mName.orEmpty(),
                    mCover = novel.mCover,
                    mDatetimeUpdated = novel.mDatetimeUpdated,
                    mLastBrowerName = item.mLastBrowse?.mLastBrowseName.orEmpty(),
                    mLastChapterName = novel.mLastChapterName.orEmpty(),
                    mPathword = novel.mPathWord.orEmpty(),
                    mIsComic =  false
                )
            }

            // 下一个键 = 如果 当前位置 + 预加载页数 大于 总共的数量则返回空 否则 返回下一个起点
            val nextKey = if (nextPos > (result.mTotal ?: 0)) null else nextPos

            // 返回数据
            if (beans.isEmpty()) {
                LoadResult.Page(mutableListOf(), null, null)
            } else {
                LoadResult.Page(beans, prevKey = null, nextKey = nextKey)
            }

        } catch (e: Exception) {
            e.printStackTrace()
            LoadResult.Error(e)
        }
    }
}

