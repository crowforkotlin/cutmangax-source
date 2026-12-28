package com.crow.module_book.reader.canvas

import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.imageLoader
import com.crow.base.application.app
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TILE_SIZE = 1024
private const val MAX_WINDOW_TILES = 4
private const val PIXEL_BUDGET = 5L * 1024L * 1024L
private const val MAX_SAMPLE_WIDTH = 2048
private const val MAX_DECODE_HEIGHT = 250_000

// 全局串行化局部解码，避免窗口切换时旧的非协作解码与新任务重叠占用内存。
@OptIn(ExperimentalCoroutinesApi::class)
private val regionDecodeDispatcher = Dispatchers.IO.limitedParallelism(1)

private fun sampledWidthOf(
    width: Int,
    sample: Int,
): Int {
    if (width <= 0) return 0
    return ((width.toLong() + sample - 1L) / sample).toInt()
}

private fun maxTilesFor(sampledWidth: Int): Int {
    if (sampledWidth <= 0) return 1
    val tilePixels = sampledWidth.toLong() * TILE_SIZE
    return (PIXEL_BUDGET / tilePixels).coerceIn(1L, MAX_WINDOW_TILES.toLong()).toInt()
}

private fun tileCountOf(
    height: Int,
    step: Int,
): Int {
    if (height <= 0 || step <= 0) return 0
    return ((height.toLong() - 1L) / step + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

/** 原图留在磁盘，局部解码失败或被回收时继续显示已有预览。 */
internal data class RegionSource(
    val file: File?,
    val cacheKey: String?,
) {
    // 内联后块内可直接调用挂起函数，仍由 use 在读取结束时立即关闭磁盘快照。
    inline fun <T> read(block: (File) -> T): T? {
        if (file != null) return block(file)
        val key = cacheKey ?: return null
        return app.imageLoader.diskCache
            ?.openSnapshot(key)
            ?.use { snapshot -> block(snapshot.data.toFile()) }
    }
}

internal data class LongComicRegions(
    val source: RegionSource,
    val width: Int,
    val height: Int,
    val sample: Int,
) {
    private val safeSample = sample.coerceAtLeast(1)
    val step = (safeSample.toLong() * TILE_SIZE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    // 采样后的实际宽度用于估算每块像素数，宽图自动减少同屏分块数。
    val sampledWidth = sampledWidthOf(width, safeSample)

    val maxTiles = maxTilesFor(sampledWidth)

    private val tileCount = tileCountOf(height, step)

    fun visible(
        top: Float,
        bottom: Float,
    ): IntRange {
        if (bottom <= 0f || top >= 1f || top >= bottom) return IntRange.EMPTY
        if (top.isNaN() || bottom.isNaN()) return IntRange.EMPTY
        val lastIndex = tileCount - 1
        if (width <= 0 || lastIndex < 0) return IntRange.EMPTY
        val heightPixels = height.toLong()
        val firstPixel = (top.coerceAtLeast(0f).toDouble() * heightPixels).toLong().coerceIn(0L, heightPixels)
        val endPixel = (bottom.coerceAtMost(1f).toDouble() * heightPixels).toLong().coerceIn(0L, heightPixels)
        val first = (firstPixel / step).coerceAtMost(lastIndex.toLong()).toInt()
        val lastVisible = ((endPixel - 1L).coerceAtLeast(0L) / step).coerceAtMost(lastIndex.toLong()).toInt()
        val end = minOf(lastVisible + 1, first + maxTiles - 1, lastIndex)
        return first..end
    }

    // 同一批缺失分块共享一次解码器与选项对象；回调支持挂起以便切回主线程写入，结束时在 finally 释放解码器。
    suspend fun decodeBatch(
        indices: Collection<Int>,
        onDecoded: suspend (Int, ImageBitmap) -> Unit,
    ) {
        if (indices.isEmpty()) return
        source.read { file ->
            val decoder = openDecoder(file) ?: return@read
            try {
                if (width != decoder.width || height != decoder.height) return@read
                val rect = Rect()
                val options = BitmapFactory.Options().apply { inSampleSize = safeSample }
                for (index in indices) {
                    currentCoroutineContext().ensureActive()
                    val bitmap =
                        try {
                            decodeTile(decoder, rect, options, index)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            null
                        }
                    if (bitmap == null) continue
                    // 旧分块刚解完时若窗口已变化，立即停止且不再写入界面。
                    currentCoroutineContext().ensureActive()
                    onDecoded(index, bitmap)
                }
            } finally {
                decoder.recycle()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun openDecoder(file: File): BitmapRegionDecoder? =
        if (Build.VERSION.SDK_INT >= 31) {
            BitmapRegionDecoder.newInstance(file.path)
        } else {
            BitmapRegionDecoder.newInstance(file.path, false)
        }

    private fun decodeTile(
        decoder: BitmapRegionDecoder,
        rect: Rect,
        options: BitmapFactory.Options,
        index: Int,
    ): ImageBitmap? {
        if (index !in 0 until tileCount) return null
        val heightPixels = height.toLong()
        val top = (index.toLong() * step).coerceAtMost(heightPixels).toInt()
        val bottom = ((index + 1L) * step).coerceAtMost(heightPixels).toInt()
        if (bottom <= top) return null
        rect.set(0, top, width, bottom)
        return decoder.decodeRegion(rect, options)?.asImageBitmap()
    }

    companion object {
        fun inspect(
            source: RegionSource,
            ratio: Float,
            previewWidth: Int,
            desiredWidth: Int,
        ): LongComicRegions? {
            if (ratio >= 0.25f || previewWidth >= desiredWidth) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            source.read { BitmapFactory.decodeFile(it.path, bounds) }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (height <= 8192 || width <= previewWidth || width > 65_535 || height > MAX_DECODE_HEIGHT) {
                return null
            }
            if (abs(width / height.toFloat() - ratio) > ratio * 0.01f) return null
            var sample = 1
            while (sample < width && (width / sample > MAX_SAMPLE_WIDTH || width / sample / 2 >= desiredWidth)) {
                sample *= 2
            }
            return if (width / sample > previewWidth) LongComicRegions(source, width, height, sample) else null
        }
    }
}

@Composable
internal fun LongComicOverlay(
    regions: LongComicRegions,
    modifier: Modifier = Modifier,
) {
    var window by remember(regions) { mutableStateOf(IntRange.EMPTY) }
    val images = remember(regions) { mutableStateMapOf<Int, ImageBitmap>() }
    LaunchedEffect(regions) {
        snapshotFlow { window }
            .collectLatest { target ->
                // 等待旧分块解码期间窗口可能已继续变化，直接跳过已过期的目标。
                if (target != window) return@collectLatest
                images.keys.toList().forEach { index ->
                    if (index !in target) {
                        // 仅移除引用交给垃圾回收，不回收可能仍在绘制的位图。
                        images.remove(index)
                    }
                }
                if (target.isEmpty()) return@collectLatest
                val missing = ArrayList<Int>(target.last - target.first + 1)
                for (index in target) {
                    if (index !in images) missing.add(index)
                }
                if (missing.isEmpty()) return@collectLatest
                try {
                    withContext(regionDecodeDispatcher) {
                        regions.decodeBatch(missing) { index, bitmap ->
                            // IO 线程只负责解码，写回界面状态切到主线程并复核当前窗口。
                            withContext(Dispatchers.Main.immediate) {
                                if (index in window) {
                                    images[index] = bitmap
                                }
                            }
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // 解码失败保留已有分块与底图，等待后续窗口变化再重试。
                }
            }
    }
    Canvas(
        modifier.onGloballyPositioned { coordinates ->
            val height = coordinates.size.height
            if (height > 0) {
                val viewport = coordinates.localBoundingBoxOf(coordinates.findRootCoordinates(), clipBounds = false)
                val next = regions.visible(viewport.top / height, viewport.bottom / height)
                if (next != window) window = next
            }
        },
    ) {
        if (regions.height <= 0 || size.height <= 0f || size.width <= 0f) return@Canvas
        val scale = size.height / regions.height
        val targetWidth = size.width.roundToInt().coerceAtLeast(1)
        for ((index, tile) in images) {
            val top = (index.toLong() * regions.step * scale).roundToInt()
            val bottom = (minOf(regions.height.toLong(), (index + 1L) * regions.step) * scale).roundToInt()
            if (bottom > top) {
                drawImage(
                    image = tile,
                    dstOffset = IntOffset(0, top),
                    dstSize = IntSize(targetWidth, bottom - top),
                )
            }
        }
    }
}
