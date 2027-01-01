package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.Banner
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.model.resp.homepage.results.ComicResultXX
import com.crow.module_home.model.resp.homepage.results.PathwordResult
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import org.junit.Assert.assertEquals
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
                banners = listOf(Banner(mType = 1, mImgUrl = "https://example.invalid/a", mComic = PathwordResult("a"))),
                topics = emptyList(),
                recommend = emptyList(),
            ),
        )
        assertFalse(
            HomeContentPolicy.hasContent(
                banners = listOf(Banner(mType = 3, mImgUrl = "https://example.invalid/a", mComic = PathwordResult("a"))),
                topics = emptyList(),
                recommend = emptyList(),
            ),
        )
    }

    @Test
    fun bannerFilteringRejectsInvalidEntriesAndKeepsFirstImage() {
        val first = Banner(mType = 1, mImgUrl = "https://example.invalid/a", mComic = PathwordResult("a"))
        val second = Banner(mType = 2, mImgUrl = "https://example.invalid/b", mComic = PathwordResult("b"))
        val static = first.copy(mImgUrl = "https://example.invalid/static", mComic = null)
        val noTarget = first.copy(mImgUrl = "https://example.invalid/a", mComic = null)
        val invalid =
            listOf(
                first.copy(mImgUrl = " "),
                first.copy(mType = 3),
            )
        assertFalse(HomeContentPolicy.hasBanners(invalid))
        assertEquals(emptyList<Banner>(), HomeContentPolicy.filterBanners(invalid))
        assertTrue(HomeContentPolicy.hasBanners(listOf(static)))
        assertFalse(HomeContentPolicy.canOpenBanner(static))
        assertEquals(
            listOf(first, static, second),
            HomeContentPolicy.filterBanners(
                invalid + noTarget + static + first + first.copy(mImgUrl = "  https://example.invalid/a  ") + second,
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
