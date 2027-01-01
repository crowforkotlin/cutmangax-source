package com.crow.module_home.ui.viewmodel

import com.crow.module_home.model.resp.homepage.results.ComicResultXX
import com.crow.module_home.model.resp.homepage.results.RecComicsResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationPagesTest {
    private fun comic(path: String): RecComicsResult = RecComicsResult(mComic = ComicResultXX(mPathWord = path))

    @Test
    fun keysRejectMissingAndBlankPathsWithoutChangingNavigation() {
        assertEquals(null, recommendationKey(RecComicsResult()))
        assertEquals(null, recommendationKey(comic(" \t")))
        assertEquals(" a ", recommendationKey(comic(" a ")))
    }

    @Test
    fun invalidPagesAdvanceByRawCount() {
        val pages = RecommendationPages()
        val page = pages.page(listOf(RecComicsResult(), comic(""), comic("  ")), 5)
        assertEquals(emptyList<RecComicsResult>(), page.items)
        assertEquals(8, page.nextOffset)
        val empty = pages.page(emptyList(), page.nextOffset)
        assertEquals(8, empty.nextOffset)
    }

    @Test
    fun pagesKeepFirstOccurrenceAcrossAllSources() {
        val pages = RecommendationPages()
        val first = pages.page(listOf(comic("a"), comic("a"), RecComicsResult(), comic("b")), 0)
        assertEquals(listOf(comic("a"), comic("b")), first.items)
        assertEquals(4, first.nextOffset)
        val next = pages.page(listOf(comic("b"), comic("c"), comic("c")), first.nextOffset)
        assertEquals(listOf(comic("c")), next.items)
        assertEquals(7, next.nextOffset)
        val fallback = pages.page(listOf(comic("a"), comic("d")), 0)
        assertEquals(listOf(comic("d")), fallback.items)
        assertEquals(2, fallback.nextOffset)
        pages.reset()
        assertEquals(listOf(comic("a")), pages.page(listOf(comic("a")), 0).items)
    }

    @Test
    fun invalidFirstPageAndDuplicatePageCanBeFollowedByNewItems() {
        val pages = RecommendationPages()
        val first = pages.page(listOf(RecComicsResult(), comic(" ")), 0)
        val second = pages.page(listOf(comic("a"), comic("a")), first.nextOffset)
        val duplicate = pages.page(listOf(comic("a")), second.nextOffset)
        val last = pages.page(listOf(comic("b")), duplicate.nextOffset)
        assertEquals(6, last.nextOffset)
        assertEquals(listOf(comic("b")), last.items)
        assertEquals(emptyList<RecComicsResult>(), duplicate.items)
    }

    @Test
    fun popularCompletionHonorsKnownTotalAndUnknownLimit() {
        assertFalse(popularRecommendationsComplete(10, 20, 50, 2, 10))
        assertTrue(popularRecommendationsComplete(10, 50, 50, 0, 10))
        assertTrue(popularRecommendationsComplete(0, 20, 50, 0, 10))
        assertFalse(popularRecommendationsComplete(10, 20, 0, 1, 10))
        assertTrue(popularRecommendationsComplete(10, 30, 0, 2, 10))
        val complete = popularRecommendationsComplete(10, 30, 1000000, 2, 10)
        assertFalse(complete)
        assertTrue(shouldPausePopularRecommendations(complete, 2))
        assertFalse(shouldPausePopularRecommendations(true, 2))
        assertFalse(shouldPausePopularRecommendations(false, 0))
    }
}
