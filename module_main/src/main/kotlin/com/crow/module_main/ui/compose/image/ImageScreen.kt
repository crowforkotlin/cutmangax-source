package com.crow.module_main.ui.compose.image

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.module_main.R
import com.crow.mangax.R as mangaR

private class PreviewLoad {
    @Volatile
    var active = true
    var progress by mutableIntStateOf(0)
    var failed by mutableStateOf(false)
    var imageSize by mutableStateOf(IntSize.Zero)
    var factory: MangaXProgressFactory? = null

    fun stopProgress() {
        factory?.removeProgressListener()?.remove()
        factory = null
    }
}

/** 图片请求按地址和重试次数隔离，过期回调不能更新当前预览。 */
@Composable
fun ImageScreen(
    url: String,
    isSaving: Boolean,
    canSave: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onImageLoaded: (Bitmap?) -> Unit,
) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    val load = remember(url, attempt) { PreviewLoad() }
    val context = LocalContext.current
    val request =
        remember(context, url, attempt) {
            if (url.isBlank()) {
                null
            } else {
                ImageRequest
                    .Builder(context)
                    .data(url)
                    // 保存需要可读取的位图。
                    .allowHardware(false)
                    .build()
            }
        }
    DisposableEffect(load) {
        val factory =
            if (request != null) {
                MangaXProgressFactory.createProgressListener(url) { _, _, percentage, _, _ ->
                    if (load.active) load.progress = percentage
                }
            } else {
                null
            }
        load.factory = factory
        onDispose {
            load.active = false
            load.stopProgress()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (request != null) {
            key(url, attempt) {
                ZoomablePreview(load) {
                    AsyncImage(
                        model = request,
                        imageLoader = app.imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { state ->
                            if (load.active) {
                                load.stopProgress()
                                val bitmap = runCatching { state.result.image.toBitmap() }.getOrNull()
                                if (bitmap == null) {
                                    load.failed = true
                                    onImageLoaded(null)
                                } else {
                                    load.imageSize = IntSize(bitmap.width, bitmap.height)
                                    onImageLoaded(bitmap)
                                }
                            }
                        },
                        onError = {
                            if (load.active) {
                                load.stopProgress()
                                load.failed = true
                                onImageLoaded(null)
                            }
                        },
                    )
                }
            }
        }

        if (url.isBlank() || load.failed) {
            Column(
                modifier =
                    Modifier
                        .align(
                            Alignment.Center,
                        ).padding(horizontal = 16.dp, vertical = 72.dp)
                        .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(if (url.isBlank()) R.string.main_preview_empty else mangaR.string.mangax_loading_error),
                    color = Color.White,
                )
                if (url.isNotBlank()) {
                    Button(
                        onClick = {
                            onImageLoaded(null)
                            attempt++
                        },
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                    ) {
                        Text(stringResource(mangaR.string.mangax_retry))
                    }
                }
            }
        } else if (load.imageSize == IntSize.Zero) {
            PreviewProgress(load, Modifier.align(Alignment.Center))
        }

        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
            IconButton(
                onClick = onBack,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape),
                colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(com.crow.base.R.string.base_action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Button(
                onClick = onSave,
                enabled = canSave && !isSaving && !load.failed && load.imageSize != IntSize.Zero,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(R.string.main_save_local))
                }
            }
        }
    }
}

@Composable
private fun PreviewProgress(
    load: PreviewLoad,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val progress = load.progress.coerceIn(0, 100)
        if (progress > 0) {
            CircularProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.size(48.dp),
                color = Color.White,
                strokeWidth = 3.dp,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = Color.White,
                strokeWidth = 3.dp,
            )
        }
        if (progress > 0) {
            Text(
                text = MangaXProgressFactory.formateProgress(progress),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun ZoomablePreview(
    load: PreviewLoad,
    content: @Composable () -> Unit,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember(viewport, load.imageSize) { mutableStateOf(PreviewTransform()) }
    val bounds =
        remember(viewport, load.imageSize) {
            PreviewBounds(
                viewport.width.toFloat(),
                viewport.height.toFloat(),
                load.imageSize.width.toFloat(),
                load.imageSize.height.toFloat(),
            )
        }
    val zoomLabel = stringResource(R.string.main_preview_zoom)
    val resetLabel = stringResource(R.string.main_preview_reset_zoom)
    val imageLabel = stringResource(R.string.main_preview_image)

    fun toggleZoom(
        x: Float,
        y: Float,
    ) {
        transform =
            if (transform.scale > 1f) {
                PreviewTransform()
            } else {
                bounds.transform(transform, 2.5f, 0f, 0f, x, y)
            }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .semantics {
                if (load.imageSize != IntSize.Zero) {
                    contentDescription = imageLabel
                    customActions =
                        listOf(
                            CustomAccessibilityAction(if (transform.scale > 1f) resetLabel else zoomLabel) {
                                toggleZoom(bounds.width / 2f, bounds.height / 2f)
                                true
                            },
                        )
                }
            }.pointerInput(bounds, load.imageSize) {
                if (load.imageSize == IntSize.Zero) return@pointerInput
                detectTapGestures(onDoubleTap = { tap ->
                    toggleZoom(tap.x, tap.y)
                })
            }.pointerInput(bounds, load.imageSize) {
                if (load.imageSize == IntSize.Zero) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (zoom != 1f || transform.scale > 1f) {
                        transform = bounds.transform(transform, zoom, pan.x, pan.y, centroid.x, centroid.y)
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = transform.scale
                scaleY = transform.scale
                translationX = transform.x
                translationY = transform.y
            },
        ) {
            content()
        }
    }
}
