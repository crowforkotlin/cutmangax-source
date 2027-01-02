package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.RecComicsResult

/**
 * 首页内容保留策略。
 *
 * 轮播展示有效图片，专题非空或推荐中至少一条具有可导航标识，
 * 任意一项满足即视为有内容；由 ViewModel 校验与 Route 展示共用同一判断，避免两处口径不一致。
 */
object HomeContentPolicy {
    /** 同图优先保留可导航项，保留首次出现的位置。 */
    fun filterBanners(banners: List<Banner>): List<Banner> {
        val images = linkedMapOf<String, Banner>()
        for (banner in banners) {
            if (!isDisplayableBanner(banner)) continue
            val image = banner.mImgUrl?.trim() ?: continue
            val previous = images[image]
            if (previous == null || (!canOpenBanner(previous) && canOpenBanner(banner))) images[image] = banner
        }
        return images.values.toList()
    }

    private fun isDisplayableBanner(banner: Banner): Boolean = banner.mType in 0..2 && !banner.mImgUrl.isNullOrBlank()

    fun canOpenBanner(banner: Banner): Boolean = !banner.mComic?.mPathWord.isNullOrBlank()

    /** 判断与实际展示采用相同的有效性条件。 */
    fun hasBanners(banners: List<Banner>): Boolean = banners.any(::isDisplayableBanner)

    private fun topicKey(topic: Topices): String? = topic.mPathWord.trim().takeIf { it.isNotEmpty() }

    /** 专题需要有效路径才能打开，同一路径保留首次出现的条目与顺序。 */
    fun filterTopics(topics: List<Topices>): List<Topices> {
        val seen = HashSet<String>()
        return topics.mapNotNull { topic ->
            val key = topicKey(topic) ?: return@mapNotNull null
            if (!seen.add(key)) return@mapNotNull null
            if (topic.mPathWord == key) topic else topic.copy(mPathWord = key)
        }
    }

    /** 过滤后的轮播、专题、含有效漫画的推荐任意一项有内容就保留首页内容 */
    fun hasContent(
        banners: List<Banner>,
        topics: List<Topices>,
        recommend: List<RecComicsResult>,
    ): Boolean = hasBanners(banners) || topics.any { topicKey(it) != null } || recommend.any { recommendationKey(it) != null }
}
