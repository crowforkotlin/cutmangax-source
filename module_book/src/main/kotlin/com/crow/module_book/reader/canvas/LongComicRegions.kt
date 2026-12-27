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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.imageLoader
import com.crow.base.application.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** 原图留在磁盘，局部解码失败或被回收时继续显示已有预览。 */
internal data class RegionSource(
    val file: File?,
    val cacheKey: String?,
) {
    fun <T> read(block: (File) -> T): T? {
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
    val step = sample * 1024

    fun visible(
        top: Float,
        bottom: Float,
    ): IntRange {
        if (bottom <= 0f || top >= 1f || top >= bottom) return IntRange.EMPTY
        val first = (top.coerceAtLeast(0f) * height).toInt() / step
        val last = ((bottom.coerceAtMost(1f) * height).toInt() - 1).coerceAtLeast(0) / step
        return first..minOf(last + 1, first + 3, (height - 1) / step)
    }

    @Suppress("DEPRECATION")
    fun decode(index: Int): ImageBitmap? =
        source.read { file ->
            val decoder =
                if (Build.VERSION.SDK_INT >= 31) {
                    BitmapRegionDecoder.newInstance(file.path)
                } else {
                    BitmapRegionDecoder.newInstance(file.path, false)
                }
            try {
                if (width != decoder.width || height != decoder.height) return@read null
                val rect = Rect(0, index * step, width, minOf(height, (index + 1) * step))
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                decoder.decodeRegion(rect, options)?.asImageBitmap()
            } finally {
                decoder.recycle()
            }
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
            if (height <= 8192 || width <= previewWidth || width > 65_535 || height > 250_000) return null
            if (abs(width / height.toFloat() - ratio) > ratio * 0.01f) return null
            var sample = 1
            while (width / sample > 2048 || width / sample / 2 >= desiredWidth) sample *= 2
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
    LaunchedEffect(regions, window) {
        val visible = window
        images.keys
            .toList()
            .filterNot { it in visible }
            .forEach { images.remove(it) }
        for (index in visible) {
            if (index in images) continue
            val bitmap = withContext(Dispatchers.IO) { runCatching { regions.decode(index) }.getOrNull() }
            if (bitmap != null) images[index] = bitmap
        }
    }
    Canvas(
        modifier.onGloballyPositioned { coordinates ->
            val height = coordinates.size.height
            if (height > 0) {
                val viewport = coordinates.localBoundingBoxOf(coordinates.findRootCoordinates(), clipBounds = false)
                window = regions.visible(viewport.top / height, viewport.bottom / height)
            }
        },
    ) {
        val scale = size.height / regions.height
        for ((index, tile) in images) {
            val top = (index * regions.step * scale).roundToInt()
            val bottom = (minOf(regions.height, (index + 1) * regions.step) * scale).roundToInt()
            if (bottom > top) {
                drawImage(
                    image = tile,
                    dstOffset = IntOffset(0, top),
                    dstSize = IntSize(size.width.roundToInt(), bottom - top),
                )
            }
        }
    }
}
