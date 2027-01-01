package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.ComicResultXX
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeContentPolicyTest {
    @Test
    fun allSectionsEmptyMeansNoContent() {
        assertFalse(
            HomeContentPolicy.hasContent(
                banners = emptyList(),
                topics = emptyList(),
                recommend = emptyList(),
            ),
        )
    }

    @Test
    fun onlyVisibleBannerCountsAsContent() {
        assertTrue(
            HomeContentPolicy.hasContent(
                banners = listOf(Banner(mType = 1)),
                topics = emptyList(),
                recommend = emptyList(),
            ),
        )
        assertFalse(
            HomeContentPolicy.hasContent(
                banners = listOf(Banner(mType = 3)),
                topics = emptyList(),
                recommend = emptyList(),
            ),
        )
    }

    @Test
    fun topicCountsAsContent() {
        assertTrue(
            HomeContentPolicy.hasContent(
                banners = emptyList(),
                topics = listOf(Topices()),
                recommend = emptyList(),
            ),
        )
    }

    @Test
    fun recommendRequiresNavigableComic() {
        assertTrue(
            HomeContentPolicy.hasContent(
                banners = emptyList(),
                topics = emptyList(),
                recommend = listOf(RecComicsResult(mComic = ComicResultXX(mPathWord = "comic"))),
            ),
        )
        assertFalse(
            HomeContentPolicy.hasContent(
                banners = emptyList(),
                topics = emptyList(),
                recommend =
                    listOf(
                        RecComicsResult(mComic = null),
                        RecComicsResult(mComic = ComicResultXX(mPathWord = "  ")),
                    ),
            ),
        )
    }
}
