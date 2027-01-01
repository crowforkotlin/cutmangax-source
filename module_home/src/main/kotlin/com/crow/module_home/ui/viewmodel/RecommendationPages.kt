package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.results.RecComicsResult

/** 没有导航标识的推荐无法打开详情。 */
internal fun recommendationKey(item: RecComicsResult): String? = item.mComic?.mPathWord?.takeUnless { it.isBlank() }

internal data class RecommendationPage(
    val items: List<RecComicsResult>,
    val nextOffset: Int,
)

/** 已知总数时允许继续寻找后续新增，未知总数时限制无进展请求。 */
internal fun popularRecommendationsComplete(
    rawCount: Int,
    nextOffset: Int,
    total: Int,
    emptyPages: Int,
    pageSize: Int,
): Boolean =
    rawCount == 0 || (total > 0 && nextOffset >= total) ||
        (total <= 0 && (emptyPages >= 2 || rawCount < pageSize))

internal fun shouldPausePopularRecommendations(
    complete: Boolean,
    emptyPages: Int,
): Boolean = !complete && emptyPages >= 2

/** 保留首次出现的导航标识，分页偏移按服务端原始条数推进。 */
internal class RecommendationPages {
    private val seen = HashSet<String>()

    fun reset() {
        seen.clear()
    }

    fun page(
        incoming: List<RecComicsResult>,
        offset: Int,
    ): RecommendationPage {
        val fresh =
            incoming.filter { item ->
                val key = recommendationKey(item)
                key != null && seen.add(key)
            }
        return RecommendationPage(fresh, offset + incoming.size)
    }
}
