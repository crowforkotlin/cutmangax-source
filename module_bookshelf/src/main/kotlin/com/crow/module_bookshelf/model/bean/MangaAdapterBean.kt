package com.crow.module_bookshelf.model.bean

data class MangaAdapterBean(
    val mUuid: String? = null,
    val mPathword: String? = null,
    val mName: String? = null,
    val mCover: String? = null,
    val mDatetimeUpdated: String? = null,
    val mLastBrowerName: String? = null,
    val mLastChapterName: String? = null,
    val mIsComic: Boolean? = false,
    val author: String = "",
    // 在新排序请求返回前，屏幕上的数据仍可能来自上一次查询。
    val sourceOrder: String = "",
)
