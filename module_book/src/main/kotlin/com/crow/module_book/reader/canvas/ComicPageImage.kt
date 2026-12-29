package com.crow.module_book.reader.canvas

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.Disposable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Dimension
import coil3.size.Size
import coil3.toBitmap
import com.crow.base.application.app
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.tools.download.ComicDownloader
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.module_book.R
import com.crow.module_book.model.resp.comic_page.Content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.lang.ref.WeakReference
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_TILE_DIMENSION = 2048
private const val PREFETCH_HISTORY_LIMIT = 256
private const val LOW_RAM_MEMORY_CLASS_MB = 192
private const val MAX_PREFETCH_IN_FLIGHT = 2
private const val LOW_RAM_PREFETCH_IN_FLIGHT = 1

/**
 * 全局图片加载器禁用了内存缓存，预取只需让网络层把原始字节落入磁盘缓存；
 * 用 1x1 占位解码结果跳过预取阶段的整图解码，避免提前分配大图后立即被丢弃。
 */
private val prefetchStubImage by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8).asImage()
}

private val prefetchTracker = PrefetchTracker<Disposable>(PREFETCH_HISTORY_LIMIT) { it.dispose() }

// 仅主线程读写：记录最近 onResume 的阅读页，使用弱引用避免持有 Activity。
private var prefetchOwnerRef: WeakReference<Context>? = null

/**
 * 仅保留给单测校验方向优先的下标语义，直接复用策略候选算法，避免维护两套窗口遍历逻辑。
 */
internal fun resolvePrefetchIndices(
    totalItems: Int,
    currentIndex: Int,
    prefetchCount: Int,
    isForward: Boolean,
): List<Int> {
    if (prefetchCount <= 0) return emptyList()
    return resolveComicPrefetchCandidates(
        totalItems = totalItems,
        currentIndex = currentIndex,
        plan = ComicPrefetchPlan(isForward = isForward, ahead = prefetchCount, behind = 1),
    )
}

internal fun isLocalComicImagePath(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    return trimmed.startsWith("/") || trimmed.startsWith("file://") || trimmed.startsWith("content://")
}

private fun isLowMemoryDevice(context: Context): Boolean {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    return am.isLowRamDevice || am.memoryClass <= LOW_RAM_MEMORY_CLASS_MB
}

private fun resolveMaxDecodeWidthPx(context: Context): Int {
    val metrics = context.resources.displayMetrics
    val screenWidth = metrics.widthPixels.coerceAtLeast(720)
    return screenWidth.coerceAtMost(if (isLowMemoryDevice(context)) 1440 else MAX_TILE_DIMENSION)
}

fun clearComicImagePrefetches() {
    prefetchTracker.clearAll()
}

/**
 * 记录最近恢复的阅读页；仅主线程调用，只保存弱引用。
 */
fun resumeComicImagePrefetches(owner: Context) {
    prefetchOwnerRef = WeakReference(owner)
}

/**
 * 仅当停止的页面仍是当前 owner 时才释放队列并清空 owner，
 * 避免旧页面晚到的停止回调清掉新页面刚获得的预取资格。
 */
fun pauseComicImagePrefetches(owner: Context) {
    if (prefetchOwnerRef?.get() !== owner) return
    prefetchOwnerRef = null
    clearComicImagePrefetches()
}

/**
 * 缓存单页图片的宽高比，条漫向上回滑重进入视口时立即按原比例占位，避免条目高度突变导致滚动条跳动。
 */
private object ComicAspectRatioCache {
    private val cache = LruCache<String, Float>(512)

    fun get(key: String): Float? = cache.get(key)

    fun put(
        key: String,
        ratio: Float,
    ) {
        if (ratio > 0f && ratio.isFinite()) {
            cache.put(key, ratio)
        }
    }
}

private data class DecodedComicImage(
    val aspectRatio: Float,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val tiles: List<ImageBitmap>,
    val regions: LongComicRegions? = null,
)

private sealed interface ComicImageLoadState {
    data object Loading : ComicImageLoadState

    data class Ready(
        val decoded: DecodedComicImage,
    ) : ComicImageLoadState

    data class Failed(
        val failure: ComicImageFailure,
    ) : ComicImageLoadState
}

/**
 * 画布持有独立策略实例，列表切换时保留最近方向并重置中心页时间基准，模式重建时整体重置。
 */
internal fun prefetchComicImages(
    context: Context,
    items: List<ComicCanvasItem>,
    currentIndex: Int,
    prefetchCount: Int,
    isForward: Boolean,
    policy: ComicAdaptivePrefetchPolicy,
) {
    // Compose 提供的 context 可能是包装对象，只判断 owner 是否存在，不与传入 context 直接比较。
    if (prefetchOwnerRef?.get() == null) {
        // 后台只重置中心页基准，恢复后当前页仍可重新预取，但不会在后台入队。
        policy.resetForListRestart()
        return
    }
    val appContext: Context = context.applicationContext ?: context
    if (prefetchCount <= 0) {
        policy.reset()
        prefetchTracker.clearAll()
        return
    }
    val lowMemory = isLowMemoryDevice(appContext)
    // 低内存上限统一由策略在计算预算时收敛一次，避免调用侧与策略重复截断导致语义分歧。
    val limit = DownloadNetwork.prefetchLimit(prefetchCount)
    if (limit <= 0) {
        policy.reset()
        prefetchTracker.clearAll()
        return
    }
    if (currentIndex !in items.indices) {
        policy.reset()
        // 空窗口走同一三参队列：取消在途并丢弃等待，保留成功历史。
        prefetchTracker.reserveWindow(emptySet(), MAX_PREFETCH_IN_FLIGHT) { _, _ -> }
        return
    }
    val plan = policy.onCenterChanged(items.size, currentIndex, limit, isForward, lowMemory)
    if (plan.isEmpty) return
    val targetUrls =
        collectComicPrefetchWindowUrls(
            items = items,
            currentIndex = currentIndex,
            plan = plan,
            limit = min(limit, plan.total),
            normalize = ::resolveComicThumbnailUrl,
        )
    if (targetUrls.isEmpty()) {
        // 空窗口走同一三参队列：取消在途并丢弃等待，保留成功历史。
        prefetchTracker.reserveWindow(emptySet(), MAX_PREFETCH_IN_FLIGHT) { _, _ -> }
        return
    }
    val maxInFlight =
        if (lowMemory || limit <= 1) {
            LOW_RAM_PREFETCH_IN_FLIGHT
        } else {
            MAX_PREFETCH_IN_FLIGHT
        }
    val loader = app.imageLoader
    // 排队只保留最新窗口的未完成 URL；请求使用 applicationContext，避免队列持有 Activity。
    prefetchTracker.reserveWindow(targetUrls, maxInFlight) { resolvedUrl, ticket ->
        val request =
            ImageRequest
                .Builder(appContext)
                .data(resolvedUrl)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .decoderFactory { _, _, _ ->
                    Decoder { DecodeResult(image = prefetchStubImage, isSampled = false) }
                }.listener(
                    onCancel = { prefetchTracker.onFinished(resolvedUrl, ticket, succeeded = false) },
                    onError = { _, _ -> prefetchTracker.onFinished(resolvedUrl, ticket, succeeded = false) },
                    onSuccess = { _, _ -> prefetchTracker.onFinished(resolvedUrl, ticket, succeeded = true) },
                ).build()
        prefetchTracker.register(resolvedUrl, ticket, loader.enqueue(request))
    }
}

/**
 * 单页漫画面板。
 *
 * [fitWidth] 为 true（条漫/经典模式）时按整屏宽与真实宽高比自适应高度，并对超过 2048px
 * 的长图垂直分片，避免 Compose Hardware Canvas 绘制超大单张位图触发纹理上限裁剪或异常。
 * [fitWidth] 为 false（单页/翻页模式）时铺满页面视口并居中 `Fit`。
 */
@Composable
fun ComicSinglePageView(
    rawUrl: String,
    fitWidth: Boolean,
    modifier: Modifier = Modifier,
    onImageHeight: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val resolvedKey = remember(rawUrl) { resolveComicThumbnailUrl(rawUrl) }
    var retryTick by remember(resolvedKey) { mutableIntStateOf(0) }
    val (state, progress) =
        rememberComicImageState(
            context = context,
            rawUrl = rawUrl,
            resolvedKey = resolvedKey,
            retryTick = retryTick,
            sliceLongImage = fitWidth,
        )

    val placeholderHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    val cachedRatio = ComicAspectRatioCache.get(resolvedKey)

    val containerModifier =
        when {
            !fitWidth -> modifier.fillMaxSize()
            state is ComicImageLoadState.Ready ->
                modifier
                    .fillMaxWidth()
                    .aspectRatio(state.decoded.aspectRatio)
            cachedRatio != null ->
                modifier
                    .fillMaxWidth()
                    .aspectRatio(cachedRatio)
            else ->
                modifier
                    .fillMaxWidth()
                    .height(placeholderHeight)
        }

    Box(
        modifier =
            if (state is ComicImageLoadState.Ready && onImageHeight != null) {
                containerModifier.onSizeChanged { onImageHeight(it.height) }
            } else {
                containerModifier
            },
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            is ComicImageLoadState.Ready -> {
                val tiles = current.decoded.tiles
                if (tiles.size <= 1) {
                    val bitmap = tiles.firstOrNull()
                    if (bitmap != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = if (fitWidth) ContentScale.FillWidth else ContentScale.Fit,
                            modifier = if (fitWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        tiles.forEach { tile ->
                            androidx.compose.foundation.Image(
                                bitmap = tile,
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(tile.height.toFloat()),
                            )
                        }
                    }
                }
                current.decoded.regions?.let { LongComicOverlay(it, Modifier.matchParentSize()) }
            }
            ComicImageLoadState.Loading -> {
                ComicImageLoading(
                    progress = progress,
                )
            }
            is ComicImageLoadState.Failed -> {
                ComicImageFailureBox(
                    failure = current.failure,
                    rawUrl = rawUrl,
                    onRetry = { retryTick++ },
                )
            }
        }
    }
}

/**
 * 双列模式「一面两页」画布。
 *
 * 两页在同一 Compose [Canvas] 中紧贴居中绘制，左图右缘多铺 1px 并由后画的右图盖住，
 * 消除双线性采样在 1px 交界处产生的暗缝；单页（首页单独显示 / 末页奇数）按阅读方向
 * 对齐或居中显示。
 */
@Composable
fun ComicDoubleSpreadView(
    pages: List<Content>,
    reverse: Boolean,
    pagePos: Int,
    modifier: Modifier = Modifier,
) {
    if (pages.isEmpty()) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    if (pages.size == 1) {
        val singleOnLeft = !reverse || pagePos == 1
        Row(modifier = modifier.fillMaxSize()) {
            if (singleOnLeft) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ComicSinglePageView(rawUrl = pages[0].mImageUrl, fitWidth = false)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight())
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxHeight())
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ComicSinglePageView(rawUrl = pages[0].mImageUrl, fitWidth = false)
                }
            }
        }
        return
    }

    val leftPage = if (reverse) pages[1] else pages[0]
    val rightPage = if (reverse) pages[0] else pages[1]
    val context = LocalContext.current

    val leftKey = remember(leftPage.mImageUrl) { resolveComicThumbnailUrl(leftPage.mImageUrl) }
    val rightKey = remember(rightPage.mImageUrl) { resolveComicThumbnailUrl(rightPage.mImageUrl) }
    var leftRetryTick by remember(leftKey) { mutableIntStateOf(0) }
    var rightRetryTick by remember(rightKey) { mutableIntStateOf(0) }

    val (leftState, leftProgress) =
        rememberComicImageState(
            context = context,
            rawUrl = leftPage.mImageUrl,
            resolvedKey = leftKey,
            retryTick = leftRetryTick,
            sliceLongImage = false,
        )
    val (rightState, rightProgress) =
        rememberComicImageState(
            context = context,
            rawUrl = rightPage.mImageUrl,
            resolvedKey = rightKey,
            retryTick = rightRetryTick,
            sliceLongImage = false,
        )

    if (leftState is ComicImageLoadState.Ready && rightState is ComicImageLoadState.Ready) {
        val leftBmp = leftState.decoded.tiles.firstOrNull()
        val rightBmp = rightState.decoded.tiles.firstOrNull()
        Canvas(modifier = modifier.fillMaxSize()) {
            if (leftBmp != null && rightBmp != null) {
                val availableWidth = size.width
                val availableHeight = size.height
                if (availableWidth > 0f && availableHeight > 0f) {
                    val boxWidth = availableWidth / 2f
                    val leftScale = min(boxWidth / leftBmp.width, availableHeight / leftBmp.height)
                    val rightScale = min(boxWidth / rightBmp.width, availableHeight / rightBmp.height)
                    val leftW = (leftBmp.width * leftScale).roundToInt().coerceAtLeast(1)
                    val leftH = (leftBmp.height * leftScale).roundToInt().coerceAtLeast(1)
                    val rightW = (rightBmp.width * rightScale).roundToInt().coerceAtLeast(1)
                    val rightH = (rightBmp.height * rightScale).roundToInt().coerceAtLeast(1)
                    val startX = ((availableWidth - leftW - rightW) / 2f).roundToInt()
                    val leftTop = ((availableHeight - leftH) / 2f).roundToInt()
                    val rightTop = ((availableHeight - rightH) / 2f).roundToInt()

                    // 左图右缘多铺 1px 压在右图下层，避免双线性采样在接缝处透出背景线
                    drawImage(
                        image = leftBmp,
                        dstOffset = IntOffset(startX, leftTop),
                        dstSize = IntSize(leftW + 1, leftH),
                    )
                    drawImage(
                        image = rightBmp,
                        dstOffset = IntOffset(startX + leftW, rightTop),
                        dstSize = IntSize(rightW, rightH),
                    )
                }
            }
        }
    } else {
        Row(modifier = modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                when (leftState) {
                    is ComicImageLoadState.Ready ->
                        leftState.decoded.tiles.firstOrNull()?.let { bmp ->
                            androidx.compose.foundation.Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    ComicImageLoadState.Loading -> ComicImageLoading(progress = leftProgress)
                    is ComicImageLoadState.Failed ->
                        ComicImageFailureBox(
                            failure = leftState.failure,
                            rawUrl = leftPage.mImageUrl,
                            onRetry = { leftRetryTick++ },
                        )
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                when (rightState) {
                    is ComicImageLoadState.Ready ->
                        rightState.decoded.tiles.firstOrNull()?.let { bmp ->
                            androidx.compose.foundation.Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    ComicImageLoadState.Loading -> ComicImageLoading(progress = rightProgress)
                    is ComicImageLoadState.Failed ->
                        ComicImageFailureBox(
                            failure = rightState.failure,
                            rawUrl = rightPage.mImageUrl,
                            onRetry = { rightRetryTick++ },
                        )
                }
            }
        }
    }
}

private data class ComicImageProgressUiState(
    val text: String? = null,
    val fraction: Float? = null,
)

private data class ComicImageLoadUiState(
    val state: ComicImageLoadState,
    val progress: ComicImageProgressUiState,
)

@Composable
private fun rememberComicImageState(
    context: Context,
    rawUrl: String,
    resolvedKey: String,
    retryTick: Int,
    sliceLongImage: Boolean,
): ComicImageLoadUiState {
    var state by remember(resolvedKey, retryTick, sliceLongImage) {
        mutableStateOf<ComicImageLoadState>(ComicImageLoadState.Loading)
    }
    var progress by remember(resolvedKey, retryTick, sliceLongImage) {
        mutableStateOf(ComicImageProgressUiState())
    }

    val progressKey =
        remember(resolvedKey) {
            if (resolvedKey.startsWith("http://") || resolvedKey.startsWith("https://")) {
                try {
                    resolvedKey.toHttpUrl().toString()
                } catch (_: IllegalArgumentException) {
                    resolvedKey
                }
            } else {
                null
            }
        }

    val isLoading = state is ComicImageLoadState.Loading
    // 仅加载中的远程页保留监听器；离开组合或进入终态立即释放，且只移除本页句柄。
    DisposableEffect(progressKey, retryTick, sliceLongImage, isLoading) {
        val factory =
            if (!isLoading || progressKey == null) {
                null
            } else {
                // 每次实际注册监听器都新建策略，旧回调随 onDispose 移除，避免跨请求串用进度状态。
                val progressPolicy = ComicImageProgressPolicy()
                MangaXProgressFactory.createProgressListener(progressKey) { _, _, percentage, bytesRead, totalBytes ->
                    val update = progressPolicy.onProgress(percentage, bytesRead, totalBytes)
                    if (update != null) {
                        progress =
                            when (update) {
                                is ComicImageProgressUpdate.KnownPercentage ->
                                    ComicImageProgressUiState(
                                        text = MangaXProgressFactory.formateProgress(update.percentage),
                                        fraction = update.fraction,
                                    )
                                is ComicImageProgressUpdate.UnknownBytes ->
                                    ComicImageProgressUiState(
                                        text = formatComicReceivedBytes(update.bytesRead),
                                        fraction = null,
                                    )
                            }
                    }
                }
            }
        onDispose {
            factory?.removeProgressListener()?.remove()
        }
    }

    var handledRetry by remember(resolvedKey) { mutableIntStateOf(0) }
    LaunchedEffect(resolvedKey, retryTick, sliceLongImage) {
        val repair = canRepairComicPage(rawUrl) && retryTick > handledRetry
        handledRetry = retryTick
        val maxDecodeWidthPx = resolveMaxDecodeWidthPx(context)
        val result =
            withContext(Dispatchers.IO) {
                try {
                    if (repair) {
                        if (!DownloadNetwork.canDownload()) {
                            return@withContext ComicImageLoadState.Failed(ComicImageFailure.REPAIR_RESTRICTED)
                        }
                        if (!ComicDownloader(context).repairPage(File(rawUrl))) {
                            return@withContext ComicImageLoadState.Failed(ComicImageFailure.REPAIR_FAILED)
                        }
                    }
                    // 按宽高共同采样，避免超长页在切片前分配过大的位图。
                    val data = resolveComicImageData(rawUrl)
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(data)
                            .apply { if (repair) memoryCachePolicy(CachePolicy.WRITE_ONLY) }
                            .size(Size(Dimension(maxDecodeWidthPx), Dimension(minOf(8192, 12_000_000 / maxDecodeWidthPx))))
                            .scale(coil3.size.Scale.FIT)
                            .precision(coil3.size.Precision.EXACT)
                            .allowHardware(false)
                            .build()
                    when (val imgResult = app.imageLoader.execute(request)) {
                        is SuccessResult -> {
                            val rawBitmap = imgResult.image.toBitmap()
                            val safeBitmap =
                                if (rawBitmap.config == Bitmap.Config.HARDWARE) {
                                    rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                } else {
                                    rawBitmap
                                }
                            val decoded =
                                withContext(Dispatchers.Default) {
                                    sliceBitmapIfNeeded(safeBitmap, sliceLongImage)
                                }
                            ComicAspectRatioCache.put(resolvedKey, decoded.aspectRatio)
                            val regions =
                                if (sliceLongImage && !isLowMemoryDevice(context)) {
                                    try {
                                        LongComicRegions.inspect(
                                            RegionSource(data as? File, imgResult.diskCacheKey ?: (data as? String)),
                                            decoded.aspectRatio,
                                            decoded.sourceWidth,
                                            maxDecodeWidthPx,
                                        )
                                    } catch (cancellation: CancellationException) {
                                        throw cancellation
                                    } catch (_: Exception) {
                                        null
                                    }
                                } else {
                                    null
                                }
                            ComicImageLoadState.Ready(decoded.copy(regions = regions))
                        }
                        is ErrorResult ->
                            ComicImageLoadState.Failed(
                                classifyComicImageFailure(
                                    rawUrl = rawUrl,
                                    throwable = imgResult.throwable,
                                    canDownload = DownloadNetwork.canDownload(),
                                    repairAttempted = repair,
                                ),
                            )
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: OutOfMemoryError) {
                    // 原图解码内存不足时单独降级，其余 Error 不在此吞掉。
                    ComicImageLoadState.Failed(ComicImageFailure.IMAGE_UNREADABLE)
                } catch (exception: Exception) {
                    ComicImageLoadState.Failed(
                        classifyComicImageFailure(
                            rawUrl = rawUrl,
                            throwable = exception,
                            canDownload = DownloadNetwork.canDownload(),
                            repairAttempted = repair,
                        ),
                    )
                }
            }
        state = result
    }

    return ComicImageLoadUiState(state, progress)
}

private fun sliceBitmapIfNeeded(
    bitmap: Bitmap,
    sliceLongImage: Boolean,
): DecodedComicImage {
    val w = bitmap.width.coerceAtLeast(1)
    val h = bitmap.height.coerceAtLeast(1)
    val ratio = w.toFloat() / h.toFloat()

    // 若宽度超出单纹理安全阈值先等比缩窄，避免绘制时触发硬件层裁剪
    val normalized =
        if (w > MAX_TILE_DIMENSION * 2) {
            val targetW = MAX_TILE_DIMENSION * 2
            val targetH = ((h.toLong() * targetW) / w).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

    val nw = normalized.width.coerceAtLeast(1)
    val nh = normalized.height.coerceAtLeast(1)
    if (!sliceLongImage || nh <= MAX_TILE_DIMENSION) {
        return DecodedComicImage(
            aspectRatio = ratio,
            sourceWidth = w,
            sourceHeight = h,
            tiles = listOf(normalized.asImageBitmap()),
        )
    }

    val tiles = ArrayList<ImageBitmap>((nh / MAX_TILE_DIMENSION) + 1)
    var y = 0
    while (y < nh) {
        val sliceH = min(MAX_TILE_DIMENSION, nh - y)
        val tile = Bitmap.createBitmap(normalized, 0, y, nw, sliceH)
        tiles.add(tile.asImageBitmap())
        y += sliceH
    }
    return DecodedComicImage(
        aspectRatio = ratio,
        sourceWidth = w,
        sourceHeight = h,
        tiles = tiles,
    )
}

@Composable
private fun ComicImageLoading(
    progress: ComicImageProgressUiState,
    modifier: Modifier = Modifier,
) {
    val fraction = progress.fraction
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        if (fraction != null) {
            CircularProgressIndicator(
                progress = { fraction },
                modifier = Modifier.size(44.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = progress.text ?: stringResource(R.string.comic_image_loading),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ComicImageFailureBox(
    failure: ComicImageFailure,
    rawUrl: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val messageRes =
        when (failure) {
            ComicImageFailure.TIMEOUT -> R.string.comic_image_failure_timeout
            ComicImageFailure.NETWORK -> R.string.comic_image_failure_network
            ComicImageFailure.IMAGE_UNREADABLE -> R.string.comic_image_failure_unreadable
            ComicImageFailure.LOCAL_FILE_ERROR -> R.string.comic_image_failure_local_file
            ComicImageFailure.REPAIR_RESTRICTED -> R.string.comic_image_failure_repair_restricted
            ComicImageFailure.REPAIR_FAILED -> R.string.comic_image_failure_repair_failed
        }
    val actionRes =
        if (canRepairComicPage(rawUrl)) {
            R.string.comic_image_action_repair
        } else {
            R.string.comic_image_action_retry
        }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        FilledTonalButton(
            onClick = onRetry,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(actionRes),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
