package com.crow.module_discover.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent

open class DiscoverIntent private constructor() : BaseMviIntent() {
    class GetComicHome : DiscoverIntent()

    class GetNovelHome : DiscoverIntent()

    /** 分类结果页（小说）：按类别 + 排序取轻小说列表 */
    data class GetCategoryNovel(
        val theme: String = "",
        val ordering: String = "-datetime_updated",
        val author: String? = null,
        val initialOffset: Int = 0,
    ) : DiscoverIntent()

    /** 分类结果页（详情页 tag 钻取进来）：按类别 + 排序取漫画列表 */
    data class GetCategoryComic(
        val theme: String = "",
        val ordering: String = "-datetime_updated",
        /** 地区（接口的 top 参数）：分类页可再按地区收窄 */
        val region: String = "",
        val author: String? = null,
        val initialOffset: Int = 0,
    ) : DiscoverIntent()
}
