package com.crow.module_book.reader.novel

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.math.roundToInt

@Serializable
internal data class NovelBackgroundEdit(
    val zoom: Int = 100,
    val horizontal: Int = 0,
    val vertical: Int = 0,
    val brightness: Int = 100,
    val blur: Int = 0,
) {
    fun normalized(): NovelBackgroundEdit =
        copy(
            zoom = zoom.coerceIn(100, 300),
            horizontal = horizontal.coerceIn(-100, 100),
            vertical = vertical.coerceIn(-100, 100),
            brightness = brightness.coerceIn(50, 150),
            blur = blur.coerceIn(0, 20),
        )
}

@Composable
internal fun NovelBackgroundImage(
    uri: String,
    dim: Int,
    edit: NovelBackgroundEdit,
    modifier: Modifier = Modifier,
) {
    val settings = remember(edit) { edit.normalized() }
    val context = LocalPlatformContext.current
    val request =
        remember(context, uri, settings.blur) {
            val parsed = Uri.parse(uri)
            val model =
                when (parsed.scheme?.lowercase()) {
                    "content", "file" -> parsed
                    else -> File(uri)
                }
            val builder = ImageRequest.Builder(context).data(model)
            if (settings.blur > 0) {
                builder.allowHardware(false).transformations(NovelBackgroundBlur(settings.blur))
            }
            builder.build()
        }
    val filter =
        remember(settings.brightness) {
            if (settings.brightness == 100) {
                null
            } else {
                val factor = settings.brightness / 100f
                ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(factor, factor, factor, 1f) })
            }
        }
    val zoom = settings.zoom / 100f
    val panX = settings.horizontal / 100f
    val panY = settings.vertical / 100f
    Box(
        modifier =
            modifier.clipToBounds().drawWithContent {
                drawContent()
                if (dim > 0) drawRect(Color.Black, alpha = dim.coerceIn(0, 80) / 100f)
            },
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    // 窗口缩放产生的余量也参与平移，避免露出底色。
                    translationX = panX * size.width * (zoom - 1f) / 2f
                    translationY = panY * size.height * (zoom - 1f) / 2f
                },
            alignment = BiasAbsoluteAlignment(-panX, -panY),
            contentScale = ContentScale.Crop,
            colorFilter = filter,
            clipToBounds = false,
        )
    }
}

private class NovelBackgroundBlur(
    private val radius: Int,
) : Transformation() {
    override val cacheKey: String = "novel-background-blur-v1-$radius"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap =
        withContext(Dispatchers.Default) {
            val edge = maxOf(input.width, input.height)
            val sample =
                if (edge > 1024) {
                    val scale = 1024f / edge
                    Bitmap.createScaledBitmap(
                        input,
                        (input.width * scale).roundToInt().coerceAtLeast(1),
                        (input.height * scale).roundToInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    input
                }
            try {
                val width = sample.width
                val height = sample.height
                val pixels = IntArray(width * height)
                sample.getPixels(pixels, 0, width, 0, 0, width, height)
                val horizontal = IntArray(pixels.size)
                blurLines(pixels, horizontal, width, height, radius, true)
                blurLines(horizontal, pixels, width, height, radius, false)
                Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            } finally {
                if (sample !== input) sample.recycle()
            }
        }
}

internal fun blurLines(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val length = if (horizontal) width else height
    val lines = if (horizontal) height else width
    val step = if (horizontal) 1 else width
    val window = radius * 2 + 1
    for (line in 0 until lines) {
        val start = if (horizontal) line * width else line
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (offset in -radius..radius) {
            val pixel = source[start + offset.coerceIn(0, length - 1) * step]
            a += pixel ushr 24
            r += pixel shr 16 and 255
            g += pixel shr 8 and 255
            b += pixel and 255
        }
        for (position in 0 until length) {
            target[start + position * step] =
                ((a / window) shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            val leaving = source[start + (position - radius).coerceIn(0, length - 1) * step]
            val entering = source[start + (position + radius + 1).coerceIn(0, length - 1) * step]
            a += (entering ushr 24) - (leaving ushr 24)
            r += (entering shr 16 and 255) - (leaving shr 16 and 255)
            g += (entering shr 8 and 255) - (leaving shr 8 and 255)
            b += (entering and 255) - (leaving and 255)
        }
    }
}
