package com.crow.module_discover.model.intent

import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.module_discover.model.resp.DiscoverComicHomeResp
import com.crow.module_discover.model.resp.DiscoverComicTagResp
import com.crow.module_discover.model.resp.DiscoverNovelHomeResp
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
        val comicTagResp: DiscoverComicTagResp? = null
    ) : DiscoverIntent()

    data class GetComicHome(val comicHomeResp: DiscoverComicHomeResp? = null) : DiscoverIntent()

    data class GetNovelTag(val novelTagResp: DiscoverNovelTagResp? = null) : DiscoverIntent()

    data class GetNovelHome(val novelHomeResp: DiscoverNovelHomeResp? = null) : DiscoverIntent()

    /** 推荐页兜底：recs 池用完后，用它继续提供可无限下滑的热门列表 */
    data class GetRecommendList(val pageResp: DiscoverComicHomeResp? = null) : DiscoverIntent()

}