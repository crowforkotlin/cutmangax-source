package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult

/**
 * 首页内容保留策略。
 *
 * 轮播只展示业务类型 1/2，专题非空或推荐中至少一条 mComic 非空（列表渲染会跳过空条目），
 * 任意一项满足即视为有内容；由 ViewModel 校验与 Route 展示共用同一判断，避免两处口径不一致。
 */
object HomeContentPolicy {
    /** 过滤掉不参与首页展示的轮播类型 */
    fun filterBanners(banners: List<Banner>): List<Banner> = banners.filter { it.mType <= 2 }

    /** 是否存在过滤后仍可展示的轮播 */
    fun hasBanners(banners: List<Banner>): Boolean = banners.any { it.mType <= 2 }

    /** 过滤后的轮播、专题、含有效漫画的推荐任意一项有内容就保留首页内容 */
    fun hasContent(
        banners: List<Banner>,
        topics: List<Topices>,
        recommend: List<RecComicsResult>,
    ): Boolean = hasBanners(banners) || topics.isNotEmpty() || recommend.any { it.mComic != null }
}
