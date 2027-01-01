package com.crow.module_discover.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelTagResp

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_discovery/src/main/kotlin/com/crow/module_discovery/ui/model/intent
 * @Time: 2023/3/28 23:18
 * @Author: CrowForKotlin
 * @Description: DiscoverIntent
 * @formatter:on
 **************************/
open class DiscoverIntent private constructor() : BaseMviIntent() {
    data class GetComicTag(
        val showDialog: Boolean = false,
        val type: Int = 0,
        val comicTagResp: DiscoverComicTagResp? = null,
    ) : DiscoverIntent()

    class GetComicHome : DiscoverIntent()

    data class GetNovelTag(
        val novelTagResp: DiscoverNovelTagResp? = null,
    ) : DiscoverIntent()

    class GetNovelHome : DiscoverIntent()

    /** 分类结果页（小说）：按类别 + 排序取轻小说列表 */
    data class GetCategoryNovel(
        val theme: String = "",
        val ordering: String = "-datetime_updated",
    ) : DiscoverIntent()

    /** 分类结果页（详情页 tag 钻取进来）：按类别 + 排序取漫画列表 */
    data class GetCategoryComic(
        val theme: String = "",
        val ordering: String = "-datetime_updated",
        /** 地区（接口的 top 参数）：分类页可再按地区收窄 */
        val region: String = "",
    ) : DiscoverIntent()
}
