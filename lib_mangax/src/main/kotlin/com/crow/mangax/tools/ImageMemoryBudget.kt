package com.crow.mangax.tools

import android.app.ActivityManager
import android.content.Context

/**
 * 共享图片内存预算策略。
 *
 * 低内存判定沿用原有口径，实际堆上限同时约束缓存与解码面积，
 * 避免仅凭系统标记分配超出进程可用内存的位图。
 */
object ImageMemoryBudget {
    const val LOW_RAM_MEMORY_CLASS_MB = 192
    const val MIN_COMIC_WIDTH_PX = 720
    const val NORMAL_MAX_COMIC_WIDTH_PX = 2048
    const val LOW_RAM_MAX_COMIC_WIDTH_PX = 1440
    const val MAX_COMIC_HEIGHT_PX = 8192
    const val NORMAL_COMIC_PIXEL_BUDGET = 12_000_000L
    const val LOW_RAM_MIN_COMIC_PIXEL_BUDGET = 3_000_000L
    const val LOW_RAM_MAX_COMIC_PIXEL_BUDGET = 6_000_000L
    const val NORMAL_MAX_MEMORY_CACHE_BYTES = 64L * 1024 * 1024
    const val LOW_RAM_MAX_MEMORY_CACHE_BYTES = 16L * 1024 * 1024

    private const val HEAP_DIVISOR = 8L
    private const val BYTES_PER_PIXEL = 4L

    fun isLowMemory(
        isLowRamDevice: Boolean,
        memoryClassMb: Int,
    ): Boolean = isLowRamDevice || memoryClassMb <= LOW_RAM_MEMORY_CLASS_MB

    fun resolveProfile(
        isLowRamDevice: Boolean,
        memoryClassMb: Int,
        maxHeapBytes: Long,
    ): ImageMemoryProfile =
        ImageMemoryProfile(
            isLowMemory = isLowMemory(isLowRamDevice, memoryClassMb),
            // 异常堆值收敛为 1 字节，后续预算至少保留 1 字节，避免除零或负预算。
            maxHeapBytes = maxHeapBytes.coerceAtLeast(1L),
        )

    fun memoryCacheBytes(profile: ImageMemoryProfile): Long {
        val cap =
            if (profile.isLowMemory) {
                LOW_RAM_MAX_MEMORY_CACHE_BYTES
            } else {
                NORMAL_MAX_MEMORY_CACHE_BYTES
            }
        return (profile.maxHeapBytes / HEAP_DIVISOR).coerceIn(1L, cap)
    }

    fun comicPixelBudget(profile: ImageMemoryProfile): Long {
        if (!profile.isLowMemory) return NORMAL_COMIC_PIXEL_BUDGET
        // 低内存按堆的八分之一字节预算换算 ARGB_8888 像素数，并保留常规页清晰度下限。
        val heapAreaPixels = (profile.maxHeapBytes / HEAP_DIVISOR) / BYTES_PER_PIXEL
        return heapAreaPixels.coerceIn(
            LOW_RAM_MIN_COMIC_PIXEL_BUDGET,
            LOW_RAM_MAX_COMIC_PIXEL_BUDGET,
        )
    }

    fun comicDecodeBudget(
        profile: ImageMemoryProfile,
        screenWidthPx: Int,
    ): ComicDecodeBudget {
        val maxWidthPx =
            if (profile.isLowMemory) {
                LOW_RAM_MAX_COMIC_WIDTH_PX
            } else {
                NORMAL_MAX_COMIC_WIDTH_PX
            }
        val widthPx = screenWidthPx.coerceIn(MIN_COMIC_WIDTH_PX, maxWidthPx)
        val pixelBudget = comicPixelBudget(profile)
        val heightPx =
            minOf(MAX_COMIC_HEIGHT_PX.toLong(), pixelBudget / widthPx)
                .coerceAtLeast(1L)
                .toInt()
        return ComicDecodeBudget(
            widthPx = widthPx,
            heightPx = heightPx,
            pixelBudget = pixelBudget,
        )
    }

    /**
     * 单次读取设备内存信息并生成不可变快照；只保留基础类型，不持有上下文。
     */
    fun readProfile(context: Context): ImageMemoryProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return resolveProfile(
            isLowRamDevice = activityManager?.isLowRamDevice == true,
            // 取不到服务时沿用原判定，视为非低内存设备。
            memoryClassMb = activityManager?.memoryClass ?: Int.MAX_VALUE,
            maxHeapBytes = Runtime.getRuntime().maxMemory(),
        )
    }
}

data class ImageMemoryProfile(
    val isLowMemory: Boolean,
    val maxHeapBytes: Long,
)

data class ComicDecodeBudget(
    val widthPx: Int,
    val heightPx: Int,
    val pixelBudget: Long,
)
