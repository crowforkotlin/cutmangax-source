package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 榜单接口（`/api/v3/comics`）返回的轻量漫画条目。
 *
 * 用于推荐接口 `/api/v3/recs` 池耗尽后的真分页兜底，只映射列表卡片所需的字段。
 */
@Serializable
data class PopularComicItem(
    @SerialName("name")
    val mName: String = "",
    @SerialName("path_word")
    val mPathWord: String = "",
    @SerialName("cover")
    val mImageUrl: String = "",
    @SerialName("author")
    val mAuthor: List<AuthorResult> = emptyList(),
    @SerialName("popular")
    val mPopular: Int = 0,
)

fun PopularComicItem.toRecommendationComic(): ComicResultXX =
    ComicResultXX(
        mName = mName,
        mPathWord = mPathWord,
        mImageUrl = mImageUrl,
        mPopular = mPopular,
        mAuthorResult = mAuthor,
    )
