package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.ComicDatas
import com.crow.module_home.model.resp.homepage.FinishComicDatas
import com.crow.module_home.model.resp.homepage.HotComic
import com.crow.module_home.model.resp.homepage.NewComic
import com.crow.module_home.model.resp.homepage.RankComics
import com.crow.module_home.model.resp.homepage.Topices

/**
 * Results
 *
 * @property mBanners 轮播图
 * @property mFinishComicDatas 已完结漫画
 * @property mHotComics 热门漫画
 * @property mNewComics 新漫画
 * @property mRankDayComics 日排名漫画
 * @property mRankWeekComics 周排名漫画
 * @property mRankMonthComics 月排名漫画
 * @property mRecComicsResult 推荐的漫画
 * @property mTopics 专题系列
 * @constructor Create empty Results
 */




@Serializable
data class Results(

    @SerialName("banners")
    val mBanners: List<Banner> = emptyList(),

    @SerialName("finishComics")
    val mFinishComicDatas: FinishComicDatas? = null,

    @SerialName("hotComics")
    val mHotComics: List<HotComic> = emptyList(),

    @SerialName("newComics")
    val mNewComics: List<NewComic> = emptyList(),

    @SerialName("rankDayComics")
    val mRankDayComics: ComicDatas<RankComics>? = null,

    @SerialName("rankWeekComics")
    val mRankWeekComics: ComicDatas<RankComics>? = null,

    @SerialName("rankMonthComics")
    val mRankMonthComics: ComicDatas<RankComics>? = null,

    @SerialName("recComics")
    val mRecComicsResult: ComicDatas<RecComicsResult>? = null,

    @SerialName("topics")
    val mTopics: ComicDatas<Topices>? = null,
)