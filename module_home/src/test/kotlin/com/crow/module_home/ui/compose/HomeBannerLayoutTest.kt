package com.crow.module_home.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBannerLayoutTest {
    @Test
    fun loadingBannersUseCachedCountWhenAvailable() {
        assertEquals(5, homeSkeletonBannerCount(0))
        assertEquals(5, homeSkeletonBannerCount(-1))
        assertEquals(1, homeSkeletonBannerCount(1))
        assertEquals(8, homeSkeletonBannerCount(8))
        val single = requireNotNull(homeBannerStripLayout(1200f, 800f, homeSkeletonBannerCount(1)))
        assertEquals(1, single.visibleCount)
        assertFalse(canScrollBannerStrip(1, single))
    }

    @Test
    fun invalidWindowsAndImagesHaveNoStrip() {
        assertNull(homeBannerStripLayout(0f, 800f, 2))
        assertNull(homeBannerStripLayout(1200f, 0f, 2))
        assertNull(homeBannerStripLayout(Float.NaN, 800f, 2))
        assertNull(homeBannerStripLayout(1200f, 800f, 0))
        assertNull(homeBannerStripLayout(1200f, 800f, 2, Float.NaN))
        assertNull(homeBannerStripLayout(1200f, 800f, 2, 0f))
    }

    @Test
    fun completeCardsAreCenteredAcrossWindowSizes() {
        for (width in listOf(320f, 360f, 412f, 720f, 1046f, 1280f, 1600f)) {
            for (height in listOf(120f, 300f, 555f, 818f, 1308f)) {
                for (count in listOf(1, 2, 3, 8)) {
                    val layout = requireNotNull(homeBannerStripLayout(width, height, count))
                    val strip = layout.cardWidth * layout.visibleCount + HOME_BANNER_GAP * (layout.visibleCount - 1)
                    assertTrue(layout.visibleCount in 1..count)
                    assertEquals(width, strip + layout.horizontalPadding * 2, 0.02f)
                    assertEquals(900f / 435f, layout.cardWidth / layout.cardHeight, 0.01f)
                    assertTrue(layout.cardHeight <= height)
                    assertEquals(count > layout.visibleCount, canScrollBannerStrip(count, layout))
                }
            }
        }
    }

    @Test
    fun phoneShowsOneCompleteBannerAndWideWindowsShowSeveral() {
        val phone = requireNotNull(homeBannerStripLayout(360f, 800f, 8))
        val wide = requireNotNull(homeBannerStripLayout(1280f, 818f, 8))
        val single = requireNotNull(homeBannerStripLayout(1280f, 818f, 1))
        assertEquals(1, phone.visibleCount)
        assertEquals(2, wide.visibleCount)
        assertFalse(canScrollBannerStrip(1, single))
        assertTrue(single.cardWidth > wide.cardWidth)
        assertTrue(canScrollBannerStrip(8, wide))
        val pair = requireNotNull(homeBannerStripLayout(600f, 800f, 2))
        assertEquals(2, pair.visibleCount)
        assertFalse(canScrollBannerStrip(2, pair))
        val shortWide = requireNotNull(homeBannerStripLayout(1600f, 120f, 20))
        assertTrue(shortWide.visibleCount > 3)
        assertTrue(shortWide.cardHeight <= 120f)
        val floating = requireNotNull(homeBannerStripLayout(750f, 440f, 8))
        assertEquals(2, floating.visibleCount)
        assertTrue(floating.cardWidth >= 350f)
        val short = requireNotNull(homeBannerStripLayout(1046f, 120f, 8, 2.5f))
        assertTrue(short.cardHeight <= 120f)
        assertEquals(2.5f, short.cardWidth / short.cardHeight, 0.01f)
    }

    @Test
    fun pagePixelsNeverExposeAnotherCard() {
        for (space in 100..2000) {
            for (slots in 1..6) {
                val spacing = 12
                val page = bannerPageWidth(space, spacing, slots)
                val occupied = page * slots + spacing * (slots - 1)
                assertTrue(occupied <= space)
                assertTrue(space - occupied < spacing)
            }
        }
    }

    @Test
    fun scrollingTurnsAtActualEdgesWithMultipleVisiblePages() {
        assertNull(nextBannerStep(0, true, false, false, 1))
        assertEquals(BannerStep(1, true), nextBannerStep(0, true, true, false, 2))
        assertEquals(BannerStep(0, false), nextBannerStep(1, true, false, true, 2))
        assertEquals(BannerStep(0, false), nextBannerStep(0, true, false, true, 2))
        assertEquals(BannerStep(1, true), nextBannerStep(0, false, true, false, 8))
        assertEquals(BannerStep(2, true), nextBannerStep(1, true, true, true, 8))
        assertEquals(BannerStep(2, false), nextBannerStep(3, true, false, true, 8))
        assertEquals(BannerStep(1, false), nextBannerStep(2, false, true, true, 8))
    }

    @Test
    fun wideImagesKeepTheirRatioAndRespectWindowHeight() {
        val layout = requireNotNull(homeBannerStripLayout(1200f, 800f, 8, ratio = 2.5f))
        assertEquals(2.5f, layout.cardWidth / layout.cardHeight, 0.01f)
        val short = requireNotNull(homeBannerStripLayout(1200f, 300f, 2, ratio = 2.5f))
        assertTrue(short.cardHeight <= 300f * 0.46f)
        assertFalse(canScrollBannerStrip(2, short))
    }

    @Test
    fun posterWidthFitsThreeOnPhonesAndRespectsTextScale() {
        for (width in listOf(360f, 412f)) {
            val card = homePosterWidth(width, 1f)
            assertEquals(width - 2 * HOME_POSTER_PADDING, card * 3 + HOME_POSTER_GAP * 2, 0.01f)
        }
        assertEquals(48f, homePosterWidth(80f, 1f), 0.01f)
        assertEquals(0f, homePosterWidth(Float.NaN, 1f), 0.01f)
        assertEquals(homePosterWidth(800f, 1f), homePosterWidth(800f, Float.NaN), 0.01f)
        assertTrue(homePosterWidth(800f, 2f) > homePosterWidth(800f, 1f))
        assertTrue(homePosterWidth(1280f, 1f) > homePosterWidth(800f, 1f))
    }

    @Test
    fun loadingAndContentTopicsUseTheSameColumnBreakpoint() {
        assertEquals(1, homeTopicColumns(599f))
        assertEquals(2, homeTopicColumns(600f))
        assertEquals(2, homeTopicColumns(1200f))
    }
}
