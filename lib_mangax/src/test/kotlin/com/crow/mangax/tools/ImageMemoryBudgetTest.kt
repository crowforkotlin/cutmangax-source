package com.crow.mangax.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMemoryBudgetTest {
    private val mib = 1024L * 1024L

    private fun profile(
        isLowRamDevice: Boolean = false,
        memoryClassMb: Int = 512,
        maxHeapBytes: Long = 512L * mib,
    ): ImageMemoryProfile =
        ImageMemoryBudget.resolveProfile(
            isLowRamDevice = isLowRamDevice,
            memoryClassMb = memoryClassMb,
            maxHeapBytes = maxHeapBytes,
        )

    @Test
    fun lowMemoryClassificationMatchesOriginalBoundaries() {
        assertTrue(ImageMemoryBudget.isLowMemory(isLowRamDevice = true, memoryClassMb = 512))
        assertTrue(ImageMemoryBudget.isLowMemory(isLowRamDevice = false, memoryClassMb = 192))
        assertFalse(ImageMemoryBudget.isLowMemory(isLowRamDevice = false, memoryClassMb = 193))
        // 异常或缺失的内存等级按保守口径归入低内存。
        assertTrue(ImageMemoryBudget.isLowMemory(isLowRamDevice = false, memoryClassMb = 0))
        assertTrue(ImageMemoryBudget.isLowMemory(isLowRamDevice = false, memoryClassMb = Int.MIN_VALUE))

        assertTrue(profile(isLowRamDevice = true, memoryClassMb = 512).isLowMemory)
        assertTrue(profile(memoryClassMb = 192).isLowMemory)
        assertFalse(profile(memoryClassMb = 193).isLowMemory)
    }

    @Test
    fun normalCacheBudgetKeepsHeapEighthAndSixtyFourMibCap() {
        assertEquals(64L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 512L * mib)))
        assertEquals(64L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 1024L * mib)))
        assertEquals(32L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 256L * mib)))
        assertEquals(16L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 128L * mib)))
        assertEquals(8L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 64L * mib)))
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 8L)))
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 7L)))
        assertEquals(64L * mib, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = Long.MAX_VALUE)))
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = 0L)))
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(profile(maxHeapBytes = -1L)))
    }

    @Test
    fun lowMemoryCacheBudgetKeepsHeapEighthAndSixteenMibCap() {
        val lowClass = 192
        assertEquals(
            16L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(memoryClassMb = lowClass, maxHeapBytes = 512L * mib)),
        )
        assertEquals(
            16L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(memoryClassMb = lowClass, maxHeapBytes = 256L * mib)),
        )
        assertEquals(
            16L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(memoryClassMb = lowClass, maxHeapBytes = 128L * mib)),
        )
        assertEquals(
            8L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(memoryClassMb = lowClass, maxHeapBytes = 64L * mib)),
        )
        assertEquals(
            2L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(memoryClassMb = lowClass, maxHeapBytes = 16L * mib)),
        )
        assertEquals(
            16L * mib,
            ImageMemoryBudget.memoryCacheBytes(profile(isLowRamDevice = true, maxHeapBytes = Long.MAX_VALUE)),
        )
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(profile(isLowRamDevice = true, maxHeapBytes = 0L)))
    }

    @Test
    fun normalComicDecodeBudgetKeepsOriginalWidthHeightAndPixelBudget() {
        val normal = profile(memoryClassMb = 512, maxHeapBytes = 512L * mib)
        assertEquals(12_000_000L, ImageMemoryBudget.comicPixelBudget(normal))

        assertEquals(ComicDecodeBudget(720, 8192, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 0))
        assertEquals(ComicDecodeBudget(720, 8192, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 719))
        assertEquals(ComicDecodeBudget(720, 8192, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 720))
        assertEquals(ComicDecodeBudget(1200, 8192, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 1200))
        assertEquals(ComicDecodeBudget(1500, 8000, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 1500))
        assertEquals(ComicDecodeBudget(2048, 5859, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 2048))
        assertEquals(ComicDecodeBudget(2048, 5859, 12_000_000L), ImageMemoryBudget.comicDecodeBudget(normal, 4096))
        assertEquals(
            ComicDecodeBudget(2048, 5859, 12_000_000L),
            ImageMemoryBudget.comicDecodeBudget(normal, Int.MAX_VALUE),
        )
        assertEquals(
            ComicDecodeBudget(720, 8192, 12_000_000L),
            ImageMemoryBudget.comicDecodeBudget(normal, Int.MIN_VALUE),
        )
    }

    @Test
    fun lowMemoryComicDecodeBudgetClampsWidthAndUsesHeapAreaBudget() {
        val low = profile(memoryClassMb = 192, maxHeapBytes = 128L * mib)
        val expectedPixels = (128L * mib / 8L) / 4L
        assertEquals(4_194_304L, expectedPixels)
        assertEquals(expectedPixels, ImageMemoryBudget.comicPixelBudget(low))

        assertEquals(ComicDecodeBudget(720, 5825, expectedPixels), ImageMemoryBudget.comicDecodeBudget(low, 0))
        assertEquals(ComicDecodeBudget(720, 5825, expectedPixels), ImageMemoryBudget.comicDecodeBudget(low, 500))
        assertEquals(ComicDecodeBudget(720, 5825, expectedPixels), ImageMemoryBudget.comicDecodeBudget(low, 720))
        assertEquals(ComicDecodeBudget(1440, 2912, expectedPixels), ImageMemoryBudget.comicDecodeBudget(low, 1440))
        assertEquals(ComicDecodeBudget(1440, 2912, expectedPixels), ImageMemoryBudget.comicDecodeBudget(low, 2048))
        assertEquals(
            ComicDecodeBudget(1440, 2912, expectedPixels),
            ImageMemoryBudget.comicDecodeBudget(low, Int.MAX_VALUE),
        )
        assertEquals(
            ComicDecodeBudget(720, 5825, expectedPixels),
            ImageMemoryBudget.comicDecodeBudget(low, Int.MIN_VALUE),
        )
    }

    @Test
    fun lowMemoryComicPixelBudgetHonorsFloorAndCap() {
        val lowClass = 192
        // 64MiB 堆换算约 209 万像素，低于保底时抬到 300 万像素。
        val tinyHeap = profile(memoryClassMb = lowClass, maxHeapBytes = 64L * mib)
        assertEquals(3_000_000L, ImageMemoryBudget.comicPixelBudget(tinyHeap))
        assertEquals(4166, ImageMemoryBudget.comicDecodeBudget(tinyHeap, 720).heightPx)

        // 堆 / 8 / 4 恰为 300 万与 600 万像素的临界点。
        val floorBoundary = profile(memoryClassMb = lowClass, maxHeapBytes = 96_000_000L)
        assertEquals(3_000_000L, ImageMemoryBudget.comicPixelBudget(floorBoundary))
        val belowFloor = profile(memoryClassMb = lowClass, maxHeapBytes = 95_999_999L)
        assertEquals(3_000_000L, ImageMemoryBudget.comicPixelBudget(belowFloor))

        val capBoundary = profile(memoryClassMb = lowClass, maxHeapBytes = 192_000_000L)
        assertEquals(6_000_000L, ImageMemoryBudget.comicPixelBudget(capBoundary))
        assertEquals(8192, ImageMemoryBudget.comicDecodeBudget(capBoundary, 720).heightPx)
        assertEquals(4166, ImageMemoryBudget.comicDecodeBudget(capBoundary, 1440).heightPx)

        val aboveCap = profile(memoryClassMb = lowClass, maxHeapBytes = 192_000_032L)
        assertEquals(6_000_000L, ImageMemoryBudget.comicPixelBudget(aboveCap))
        assertEquals(
            6_000_000L,
            ImageMemoryBudget.comicPixelBudget(profile(isLowRamDevice = true, maxHeapBytes = Long.MAX_VALUE)),
        )
    }

    @Test
    fun ultraWideAndAbnormalInputsStayPositiveAndBounded() {
        val normal = profile(memoryClassMb = 512, maxHeapBytes = 512L * mib)
        val low = profile(isLowRamDevice = true, maxHeapBytes = 512L * mib)

        assertEquals(2048, ImageMemoryBudget.comicDecodeBudget(normal, 10_000).widthPx)
        assertEquals(1440, ImageMemoryBudget.comicDecodeBudget(low, 10_000).widthPx)

        listOf(Int.MIN_VALUE, -1, 0, 720, 2048, 10_000, Int.MAX_VALUE).forEach { screenWidth ->
            listOf(normal, low).forEach { current ->
                val budget = ImageMemoryBudget.comicDecodeBudget(current, screenWidth)
                assertTrue(budget.widthPx in 720..(if (current.isLowMemory) 1440 else 2048))
                assertTrue(budget.heightPx in 1..8192)
                assertTrue(budget.widthPx.toLong() * budget.heightPx <= budget.pixelBudget)
            }
        }

        val invalidHeap = profile(memoryClassMb = 512, maxHeapBytes = Long.MIN_VALUE)
        assertEquals(1L, invalidHeap.maxHeapBytes)
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(invalidHeap))
        assertEquals(12_000_000L, ImageMemoryBudget.comicPixelBudget(invalidHeap))
        assertEquals(5859, ImageMemoryBudget.comicDecodeBudget(invalidHeap, Int.MAX_VALUE).heightPx)

        val negativeHeapLow = profile(isLowRamDevice = true, maxHeapBytes = -100L)
        assertEquals(1L, negativeHeapLow.maxHeapBytes)
        assertEquals(1L, ImageMemoryBudget.memoryCacheBytes(negativeHeapLow))
        assertEquals(3_000_000L, ImageMemoryBudget.comicPixelBudget(negativeHeapLow))
    }
}
