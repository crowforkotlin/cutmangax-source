@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.chrome

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.crow.base.R as baseR

/** 读屏的微小调节也必须跨过至少一个整数刻度。 */
internal fun readerSeekTarget(
    requested: Float,
    current: Int,
    first: Int,
    last: Int,
    enabled: Boolean,
): Int? {
    if (!enabled || first >= last || current !in first..last || !requested.isFinite()) return null
    val clamped = requested.coerceIn(first.toFloat(), last.toFloat())
    val rounded = clamped.roundToInt().coerceIn(first, last)
    val target =
        if (rounded != current) {
            rounded
        } else {
            when {
                clamped > current.toFloat() && current < last -> current + 1
                clamped < current.toFloat() && current > first -> current - 1
                else -> current
            }
        }
    return target.takeIf { it != current }
}

internal fun Modifier.readerSeekAccessibility(
    description: String,
    state: String,
    current: Int,
    first: Int,
    last: Int,
    enabled: Boolean,
    onSeek: (Int) -> Unit,
): Modifier =
    semantics {
        contentDescription = description
        stateDescription = state
        if (enabled && first < last && current in first..last) {
            progressBarRangeInfo =
                ProgressBarRangeInfo(
                    current = current.toFloat(),
                    range = first.toFloat()..last.toFloat(),
                    steps = (last.toLong() - first - 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                )
            setProgress { requested ->
                val target = readerSeekTarget(requested, current, first, last, enabled)
                if (target == null) {
                    false
                } else {
                    onSeek(target)
                    true
                }
            }
        }
    }

/** 缩略图尺寸：按常见单页的 3:2 比例，并相对屏幕高度收窄一档，保证一屏能排下十来张。 */
private val ThumbnailWidth = 64.dp
private val ThumbnailHeight = 96.dp
private const val PREVIEW_SCROLL_DELAY_MS = 80L

/**
 * 把滑块原始值换算为整页目标；单页或非有限值不产生可拖动目标。
 * 越界值收拢到 1..总页数，避免滑块边界产生 0 页跳转。
 */
internal fun previewTargetPage(
    value: Float,
    totalPages: Int,
): Int? {
    if (totalPages <= 1 || !value.isFinite()) return null
    return value.toInt().coerceIn(1, totalPages)
}

/**
 * 结束拖动时只返回真正需要跳转的页码：目标有效、非单页且与当前页不同。
 */
internal fun resolveSeekPage(
    targetPage: Int?,
    currentPage: Int,
    totalPages: Int,
): Int? {
    if (totalPages <= 1 || targetPage == null) return null
    if (targetPage !in 1..totalPages || targetPage == currentPage) return null
    return targetPage
}

/**
 * 拖动预览的本地目标状态。
 *
 * 滑块原始值让滑块与浮标平滑跟随；整页目标单独存一份，缩略条只在整页变化时响应。
 * 状态写入是同步的，快速点按在 onValueChangeFinished 里能立刻读到最新目标，
 * 不依赖重组时机；结束或取消都会一次性清空预览。
 */
internal class ReaderSeekPreviewState(
    private val totalPages: Int,
) {
    var dragValue by mutableStateOf<Float?>(null)
        private set
    var targetPage by mutableStateOf<Int?>(null)
        private set

    fun onValueChange(value: Float): Int? {
        val target = previewTargetPage(value, totalPages) ?: return null
        dragValue = value.coerceIn(1f, totalPages.toFloat())
        targetPage = target
        return target
    }

    fun cancel() {
        dragValue = null
        targetPage = null
    }

    fun takeSeekPage(currentPage: Int): Int? {
        val target = targetPage
        cancel()
        return resolveSeekPage(target, currentPage, totalPages)
    }
}

/**
 * 阅读器底栏：页码预览条 + 页码滑块。
 *
 * 预览条放在滑块上方、只在控件可见时显示，点任意一页直接跳过去——这与滑块
 * 走同一条 `SLIDE` 通道，所以各阅读模式的定位逻辑都不用改。
 *
 * 动作按钮（旋转 / 评论 / 亮度 / 溢出）已移到顶栏右上角，这里不再放。
 */
@Composable
fun ReaderBottomBar(
    page: Float,
    total: Float,
    pageUrls: List<String>,
    /** 右到左阅读：预览条与滑块都要反向，与纸书翻页方向一致。 */
    reverse: Boolean,
    onSeek: (Int) -> Unit,
    onPositioned: (androidx.compose.ui.geometry.Rect) -> Unit,
    modifier: Modifier = Modifier,
    /** 当前章节标识：换章时重置本地预览状态，但不重建缩略条列表。 */
    chapterKey: String = "",
    /** 控件是否处于可见交互期：退出动画期间禁用提交与自动定位。 */
    active: Boolean = true,
) {
    val totalPages = total.toInt().coerceAtLeast(1)
    // 章节、总数、方向或显隐变化时换一份预览状态，丢弃旧手势残留；不包住整栏，避免重建 LazyRow。
    val preview =
        remember(chapterKey, total, reverse, active) {
            ReaderSeekPreviewState(totalPages)
        }
    // 底栏被移除时同步清掉本地预览，避免旧手势状态残留。
    DisposableEffect(preview) {
        onDispose { preview.cancel() }
    }
    Surface(
        color = MangaXThemeDefaults.pageBackground,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .onGloballyPositioned { onPositioned(it.boundsInWindow()) }
                    .padding(bottom = dimensionResource(baseR.dimen.base_dp2_5)),
        ) {
            if (pageUrls.isNotEmpty()) {
                ReaderPageThumbnails(
                    pageUrls = pageUrls,
                    currentPage = page.toInt(),
                    preview = preview,
                    reverse = reverse,
                    chapterKey = chapterKey,
                    active = active,
                    onPick = { target -> if (active) onSeek(target) },
                )
            }

            // 仅重置滑块子树，缩略条保留原 ListState，避免退出动画期间重复加载缩略图。
            key(preview) {
                ReaderPageSlider(
                    page = page,
                    total = total,
                    totalPages = totalPages,
                    reverse = reverse,
                    preview = preview,
                    onSeek = { target -> if (active) onSeek(target) },
                )
            }
        }
    }
}

/**
 * 页码预览条。
 *
 * 每个条目是「缩略图 + 页码」，当前页的页码带一层高亮底色。点缩略图直接跳页：
 * 一次点击就把阅读位置挪到那一页，不需要先选中再确认。
 *
 * 当前页变化时把列表滚到可见位置——否则翻过几页之后，预览条还停在开头，
 * 用户看不到自己现在在哪一页。
 */
@Composable
private fun ReaderPageThumbnails(
    pageUrls: List<String>,
    currentPage: Int,
    preview: ReaderSeekPreviewState,
    reverse: Boolean,
    chapterKey: String,
    active: Boolean,
    onPick: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val previewPage = preview.targetPage
    val displayPage = previewPage ?: currentPage

    // 正常阅读平滑定位，拖动预览按整页变化短防抖后直接定位；换章或退出期不自动滚动。
    LaunchedEffect(chapterKey, active, pageUrls.size, currentPage, previewPage) {
        if (!active || pageUrls.isEmpty()) return@LaunchedEffect
        val targetPage = previewPage ?: currentPage
        val index = (targetPage - 1).coerceIn(0, pageUrls.size - 1)
        if (previewPage != null) {
            delay(PREVIEW_SCROLL_DELAY_MS)
            listState.scrollToItem(index)
        } else {
            listState.animateScrollToItem(index)
        }
    }

    LazyRow(
        state = listState,
        // 右到左阅读时整条反向排布：第 1 页在最右，向右滑是"往后翻"
        reverseLayout = reverse,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        contentPadding = PaddingValues(horizontal = dimensionResource(baseR.dimen.base_dp10)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        itemsIndexed(pageUrls) { index, url ->
            val pageDescription = stringResource(R.string.book_recent_page, index + 1)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        .selectable(
                            selected = displayPage == index + 1,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onPick(index + 1) },
                        ).semantics { contentDescription = pageDescription },
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(ThumbnailWidth)
                            .height(ThumbnailHeight)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .padding(top = dimensionResource(baseR.dimen.base_dp2_5))
                            .widthIn(min = 20.dp, max = ThumbnailWidth)
                            .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp2_5)))
                            .background(
                                if (displayPage == index + 1) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    androidx.compose.ui.graphics.Color.Transparent
                                },
                            ),
                ) {
                    Text(
                        text = (index + 1).toString(),
                        modifier = Modifier.clearAndSetSemantics {}.padding(horizontal = 3.dp),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color =
                            if (displayPage == index + 1) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}

/**
 * 页码滑块。
 *
 * 取值范围与旧 `updateSliderValue` 一致：总页数 <= 1 时用 0..1，否则 1..总页数，步长 1 页。
 * 两端各显示一个页码（左当前、右总数），把滑块夹在中间，读数不必来回找。
 * 拖动中的页码用浮标显示——旧布局是 `app:labelBehavior="floating"`，Compose 的 Slider
 * 没有内置浮标，所以用 `collectIsDraggedAsState` 自己判断拖动状态再画一个。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReaderPageSlider(
    page: Float,
    total: Float,
    totalPages: Int,
    reverse: Boolean,
    preview: ReaderSeekPreviewState,
    onSeek: (Int) -> Unit,
) {
    val end = total.coerceAtLeast(1f)
    val start = if (end <= 1f) 0f else 1f
    val canDrag = totalPages > 1
    val value = page.coerceIn(start, end)

    val interactionSource = remember { MutableInteractionSource() }
    val dragging by interactionSource.collectIsDraggedAsState()
    val dragValue = preview.dragValue
    val targetPage = preview.targetPage
    val displayValue = dragValue ?: value
    val displayPage = targetPage ?: page.toInt()

    val description = stringResource(R.string.book_reader_info_progress)
    val progressState = stringResource(R.string.book_reader_progress, displayPage, totalPages)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
    ) {
        Text(
            text = if (reverse) end.toInt().toString() else displayPage.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .widthIn(min = 40.dp)
                    .clearAndSetSemantics {}
                    .padding(horizontal = 4.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            Slider(
                value = displayValue,
                onValueChange = { raw -> preview.onValueChange(raw) },
                onValueChangeFinished = {
                    preview.takeSeekPage(page.toInt())?.let { onSeek(it) }
                },
                enabled = canDrag,
                valueRange = start..end,
                interactionSource = interactionSource,
                thumb = { ReaderSliderThumb() },
                modifier =
                    Modifier
                        .motionEventSpy { event ->
                            if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                                preview.cancel()
                            }
                        }.readerSeekAccessibility(
                            description = description,
                            state = progressState,
                            current = displayPage.coerceIn(1, totalPages),
                            first = 1,
                            last = totalPages,
                            enabled = canDrag,
                            onSeek = { target ->
                                preview.cancel()
                                onSeek(target)
                            },
                        )
                        // 右到左：滑块整体翻转 180°，拖动方向与翻页方向一致
                        .graphicsLayer { if (reverse) rotationZ = 180f }
                        .fillMaxWidth()
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp2_5)),
            )
            if (dragging && targetPage != null) {
                // 浮标：拖动时在滑块上方显示目标页，替代旧 Material Slider 的 labelBehavior
                Surface(
                    shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp5)),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Text(
                        text = "$displayPage / ${end.toInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier =
                            Modifier.padding(
                                horizontal = dimensionResource(baseR.dimen.base_dp5),
                                vertical = dimensionResource(baseR.dimen.base_dp1),
                            ),
                    )
                }
            }
        }
        Text(
            text = if (reverse) displayPage.toString() else end.toInt().toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .widthIn(min = 40.dp)
                    .clearAndSetSemantics {}
                    .padding(horizontal = 4.dp),
        )
    }
}

/**
 * 滑块把手。
 *
 * 比 Material 默认的细长条更短更宽：默认是 4dp × 44dp，这里 6dp × 22dp
 * （长度减半、厚度加 50%），在深色底与密集的阅读界面上更好按、也更显眼。
 */
@Composable
fun ReaderSliderThumb(color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier =
            Modifier
                .size(width = 6.dp, height = 22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
    )
}
