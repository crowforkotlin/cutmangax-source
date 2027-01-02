package com.crow.module_book.reader.canvas

import android.content.Context
import androidx.compose.runtime.Stable
import com.crow.mangax.tools.extensions.getImageUrlByProxy
import com.crow.mangax.tools.extensions.getImageUrlByResolution
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderContent
import com.crow.module_book.model.resp.comic_page.Content
import com.crow.module_book.ui.viewmodel.ComicViewModel
import java.io.File
import com.crow.mangax.R as mangaR

/**
 * 漫画阅读器 Compose 画布的渲染条目。
 *
 * 每类条目都有稳定且唯一的 [key]，供 `LazyColumn`、`HorizontalPager` 和 `VerticalPager`
 * 复用节点并在向前插入上一章时保持当前阅读位置锚定。
 */
sealed interface ComicCanvasItem {
    val key: String
    val chapterId: Int
    val pagePos: Int

    data class SinglePage(
        override val chapterId: Int,
        override val pagePos: Int,
        val content: Content,
    ) : ComicCanvasItem {
        override val key: String = "page_${chapterId}_${pagePos}_${content.mImageUrl}"
    }

    data class DoubleSpread(
        override val chapterId: Int,
        override val pagePos: Int,
        val pages: List<Content>,
        val reverse: Boolean,
    ) : ComicCanvasItem {
        override val key: String = "double_${chapterId}_${pagePos}_${pages.size}_$reverse"
    }

    data class StripBanner(
        override val key: String,
        override val chapterId: Int,
        override val pagePos: Int,
        val message: String,
        val isLoading: Boolean,
        val isError: Boolean,
        val retryUuid: String?,
        val retryIsNext: Boolean,
    ) : ComicCanvasItem

    data class StandardNavCard(
        override val key: String,
        override val chapterId: Int,
        override val pagePos: Int,
        val label: String,
        val targetUuid: String,
        val isNext: Boolean,
    ) : ComicCanvasItem

    data class PagerTransition(
        override val key: String,
        override val chapterId: Int,
        override val pagePos: Int,
        val firstLabel: String,
        val secondLabel: String,
        val firstIsLoading: Boolean,
        val secondIsLoading: Boolean,
        val firstRetryUuid: String?,
        val secondRetryUuid: String?,
        val firstRetryIsNext: Boolean,
        val secondRetryIsNext: Boolean,
        val isVertical: Boolean,
    ) : ComicCanvasItem
}

/**
 * 画布向宿主页暴露的翻页与跳转句柄。
 *
 * 用普通引用持有函数而不是走 FragmentResult，Activity 音量键与进度条拖动
 * 可直接驱动当前 Compose 滚动状态或 Pager 状态。
 */
@Stable
class ComicCanvasActions {
    var seekToPage: ((chapterId: Int, page1Based: Int) -> Unit)? = null
    var turnPage: ((forward: Boolean) -> Unit)? = null
}

/**
 * 把原始图片地址转成 Coil 可读取的 model。
 *
 * 本地离线章节的路径以 `/`、`file://` 或 `content://` 开头；必须跳过分辨率档位
 * 与图片代理改写，否则开启代理后 `toHttpUrl()` 会抛出异常并导致离线图加载失败。
 */
fun resolveComicImageData(rawUrl: String): Any {
    val trimmed = rawUrl.trim()
    return when {
        trimmed.startsWith("/") -> File(trimmed)
        trimmed.startsWith("file://") -> File(trimmed.removePrefix("file://"))
        trimmed.startsWith("content://") -> trimmed
        else -> getImageUrlByProxy(getImageUrlByResolution(trimmed))
    }
}

/**
 * 把原始图片地址转成适用于控件预览条与进度工厂的 URL 字符串。
 */
fun resolveComicThumbnailUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    return if (
        trimmed.startsWith("/") ||
        trimmed.startsWith("file://") ||
        trimmed.startsWith("content://")
    ) {
        trimmed
    } else {
        getImageUrlByProxy(getImageUrlByResolution(trimmed))
    }
}

/** 返回 null 表示正文尚未测量。用户已翻页时放弃恢复，旧尺寸下的偏移不能跨越目标图。 */
internal fun stripRestoreOffset(
    savedOffset: Int,
    imageHeight: Int,
    navigated: Boolean,
): Int? =
    when {
        navigated || savedOffset >= 0 -> 0
        imageHeight <= 0 -> null
        else -> minOf(-savedOffset.toLong(), imageHeight - 1L).toInt()
    }

// 手动选页必须精确命中工具栏所属章节，不能像旧进度恢复那样回退到相邻章节或页码。
internal fun resolveComicSeekIndex(
    items: List<ComicCanvasItem>,
    chapterId: Int,
    page: Int,
): Int? {
    if (page < 1) return null
    return items
        .indexOfFirst { item ->
            item.chapterId == chapterId &&
                when (item) {
                    is ComicCanvasItem.SinglePage -> item.pagePos == page
                    is ComicCanvasItem.DoubleSpread -> item.pages.any { it.mChapterPagePos == page - 1 }
                    else -> false
                }
        }.takeIf { it >= 0 }
}

// 旧进度可能超出当前章节的有效范围，恢复时仍允许落到邻近正文。
fun resolveTargetIndex(
    items: List<ComicCanvasItem>,
    chapterId: Int,
    pagePos1Based: Int,
): Int {
    if (items.isEmpty()) return 0
    val chapterPages =
        items.withIndex().filter { (_, item) ->
            item.chapterId == chapterId &&
                (item is ComicCanvasItem.SinglePage || item is ComicCanvasItem.DoubleSpread)
        }
    if (chapterPages.isEmpty()) {
        return items
            .indexOfFirst {
                it is ComicCanvasItem.SinglePage || it is ComicCanvasItem.DoubleSpread
            }.coerceAtLeast(0)
    }
    if (pagePos1Based <= 1) {
        return chapterPages.first().index
    }
    resolveComicSeekIndex(items, chapterId, pagePos1Based)?.let { return it }
    return chapterPages.minByOrNull { (_, item) -> kotlin.math.abs(item.pagePos - pagePos1Based) }?.index
        ?: chapterPages.first().index
}

fun buildStripItems(
    context: Context,
    chapters: List<Pair<Int, ReaderContent>>,
    adjacentError: ComicViewModel.AdjacentChapterError?,
): List<ComicCanvasItem> {
    if (chapters.isEmpty()) return emptyList()
    val out = ArrayList<ComicCanvasItem>()
    val noNext = context.getString(R.string.book_no_next)
    val noPrev = context.getString(R.string.book_no_prev)
    val loading = context.getString(mangaR.string.mangax_loading)
    val lastIndex = chapters.lastIndex

    chapters.forEachIndexed { index, (chapterId, content) ->
        val info = content.mChapterInfo
        val prevUuid = info.mPrevUUID.orEmpty()
        val nextUuid = info.mNextUUID
        val pages = content.mPages
        val pageSize = pages.size.coerceAtLeast(1)

        if (index == 0) {
            val prevError = adjacentError?.takeIf { !it.isNext }
            val hasPrev = prevUuid.isNotEmpty()
            out.add(
                ComicCanvasItem.StripBanner(
                    key = "strip_head_$chapterId",
                    chapterId = chapterId,
                    pagePos = 1,
                    message = if (hasPrev) loading else noPrev,
                    isLoading = hasPrev && prevError == null,
                    isError = hasPrev && prevError != null,
                    retryUuid = prevError?.uuid?.ifBlank { prevUuid } ?: prevUuid.ifBlank { null },
                    retryIsNext = false,
                ),
            )
        }

        out.add(
            ComicCanvasItem.StripBanner(
                key = "strip_start_$chapterId",
                chapterId = chapterId,
                pagePos = 1,
                message = context.getString(R.string.book_next_val, info.mChapterName),
                isLoading = false,
                isError = false,
                retryUuid = null,
                retryIsNext = false,
            ),
        )

        pages.forEach { page ->
            out.add(
                ComicCanvasItem.SinglePage(
                    chapterId = chapterId,
                    pagePos = page.mChapterPagePos + 1,
                    content = page,
                ),
            )
        }

        out.add(
            ComicCanvasItem.StripBanner(
                key = "strip_end_$chapterId",
                chapterId = chapterId,
                pagePos = pageSize,
                message = context.getString(R.string.book_prev_val, info.mChapterName),
                isLoading = false,
                isError = false,
                retryUuid = null,
                retryIsNext = false,
            ),
        )

        if (index == lastIndex) {
            val nextError = adjacentError?.takeIf { it.isNext }
            val hasNext = nextUuid.isNotEmpty()
            out.add(
                ComicCanvasItem.StripBanner(
                    key = "strip_tail_$chapterId",
                    chapterId = chapterId,
                    pagePos = pageSize,
                    message = if (hasNext) loading else noNext,
                    isLoading = hasNext && nextError == null,
                    isError = hasNext && nextError != null,
                    retryUuid = nextError?.uuid?.ifBlank { nextUuid } ?: nextUuid.ifBlank { null },
                    retryIsNext = true,
                ),
            )
        }
    }
    return out
}

fun buildStandardItems(
    context: Context,
    chapters: List<Pair<Int, ReaderContent>>,
    activeChapterId: Int,
): List<ComicCanvasItem> {
    if (chapters.isEmpty()) return emptyList()
    val (chapterId, content) = chapters.firstOrNull { it.first == activeChapterId } ?: chapters.last()
    val info = content.mChapterInfo
    val prevUuid = info.mPrevUUID.orEmpty()
    val nextUuid = info.mNextUUID
    val pages = content.mPages
    val pageSize = pages.size.coerceAtLeast(1)

    val out = ArrayList<ComicCanvasItem>(pages.size + 2)
    out.add(
        ComicCanvasItem.StandardNavCard(
            key = "std_prev_$chapterId",
            chapterId = chapterId,
            pagePos = 1,
            label = if (prevUuid.isEmpty()) context.getString(R.string.book_no_prev) else context.getString(R.string.book_prev),
            targetUuid = prevUuid,
            isNext = false,
        ),
    )
    pages.forEach { page ->
        out.add(
            ComicCanvasItem.SinglePage(
                chapterId = chapterId,
                pagePos = page.mChapterPagePos + 1,
                content = page,
            ),
        )
    }
    out.add(
        ComicCanvasItem.StandardNavCard(
            key = "std_next_$chapterId",
            chapterId = chapterId,
            pagePos = pageSize,
            label = if (nextUuid.isEmpty()) context.getString(R.string.book_no_next) else context.getString(R.string.book_next),
            targetUuid = nextUuid,
            isNext = true,
        ),
    )
    return out
}

fun buildPagerItems(
    context: Context,
    chapters: List<Pair<Int, ReaderContent>>,
    reverse: Boolean,
    isVertical: Boolean,
    adjacentError: ComicViewModel.AdjacentChapterError?,
): List<ComicCanvasItem> =
    buildPagedCollection(
        context = context,
        chapters = chapters,
        reverse = reverse,
        isVertical = isVertical,
        adjacentError = adjacentError,
    ) { chapterId, content ->
        content.mPages.map { page ->
            ComicCanvasItem.SinglePage(
                chapterId = chapterId,
                pagePos = page.mChapterPagePos + 1,
                content = page,
            )
        }
    }

fun buildDoubleItems(
    context: Context,
    chapters: List<Pair<Int, ReaderContent>>,
    reverse: Boolean,
    firstPageAlone: Boolean,
    adjacentError: ComicViewModel.AdjacentChapterError?,
): List<ComicCanvasItem> =
    buildPagedCollection(
        context = context,
        chapters = chapters,
        reverse = reverse,
        isVertical = false,
        adjacentError = adjacentError,
    ) { chapterId, content ->
        groupIntoDoubleSpreads(chapterId, content.mPages, reverse, firstPageAlone)
    }

private fun buildPagedCollection(
    context: Context,
    chapters: List<Pair<Int, ReaderContent>>,
    reverse: Boolean,
    isVertical: Boolean,
    adjacentError: ComicViewModel.AdjacentChapterError?,
    buildBody: (chapterId: Int, ReaderContent) -> List<ComicCanvasItem>,
): List<ComicCanvasItem> {
    if (chapters.isEmpty()) return emptyList()
    val noNext = context.getString(R.string.book_no_next)
    val noPrev = context.getString(R.string.book_no_prev)
    val loading = context.getString(mangaR.string.mangax_loading)
    val out = ArrayList<ComicCanvasItem>()

    chapters.forEachIndexed { index, (chapterId, content) ->
        val info = content.mChapterInfo
        val prevUuid = info.mPrevUUID.orEmpty()
        val nextUuid = info.mNextUUID
        val pageSize = content.mPages.size.coerceAtLeast(1)

        if (index == 0) {
            val prevError = adjacentError?.takeIf { !it.isNext }
            val hasPrev = prevUuid.isNotEmpty()
            val prevText =
                when {
                    !hasPrev -> noPrev
                    prevError != null -> ""
                    else -> loading
                }
            val prevRetry = if (hasPrev && prevError != null) prevError.uuid.ifBlank { prevUuid } else null
            out.add(
                makePagerTransition(
                    key = "trans_head_$chapterId",
                    chapterId = chapterId,
                    pagePos = 1,
                    logicalStartLabel = prevText,
                    logicalEndLabel = info.mChapterName,
                    logicalStartLoading = hasPrev && prevError == null,
                    logicalEndLoading = false,
                    logicalStartRetry = prevRetry,
                    logicalEndRetry = null,
                    logicalStartRetryIsNext = false,
                    logicalEndRetryIsNext = false,
                    reverse = reverse,
                    isVertical = isVertical,
                ),
            )
        } else {
            val prevName = chapters[index - 1].second.mChapterInfo.mChapterName
            out.removeAt(out.lastIndex)
            out.add(
                makePagerTransition(
                    key = "trans_between_${chapters[index - 1].first}_$chapterId",
                    chapterId = chapterId,
                    pagePos = 1,
                    logicalStartLabel = context.getString(R.string.book_prev_val, prevName),
                    logicalEndLabel = context.getString(R.string.book_next_val, info.mChapterName),
                    logicalStartLoading = false,
                    logicalEndLoading = false,
                    logicalStartRetry = null,
                    logicalEndRetry = null,
                    logicalStartRetryIsNext = false,
                    logicalEndRetryIsNext = false,
                    reverse = reverse,
                    isVertical = isVertical,
                ),
            )
        }

        out.addAll(buildBody(chapterId, content))

        val nextError = adjacentError?.takeIf { it.isNext }
        val hasNext = nextUuid.isNotEmpty()
        val nextText =
            when {
                !hasNext -> noNext
                nextError != null -> ""
                else -> loading
            }
        val nextRetry = if (hasNext && nextError != null) nextError.uuid.ifBlank { nextUuid } else null
        out.add(
            makePagerTransition(
                key = "trans_tail_$chapterId",
                chapterId = chapterId,
                pagePos = pageSize,
                logicalStartLabel = context.getString(R.string.book_prev_val, info.mChapterName),
                logicalEndLabel = nextText,
                logicalStartLoading = false,
                logicalEndLoading = hasNext && nextError == null,
                logicalStartRetry = null,
                logicalEndRetry = nextRetry,
                logicalStartRetryIsNext = false,
                logicalEndRetryIsNext = true,
                reverse = reverse,
                isVertical = isVertical,
            ),
        )
    }
    return out
}

/**
 * 右到左 / 下到上翻页时，同一页内前后两栏在屏幕上的左右/上下顺序与正序相反，
 * 与 `Pager(reverseLayout = reverse)` 的翻页方向对齐。
 */
private fun makePagerTransition(
    key: String,
    chapterId: Int,
    pagePos: Int,
    logicalStartLabel: String,
    logicalEndLabel: String,
    logicalStartLoading: Boolean,
    logicalEndLoading: Boolean,
    logicalStartRetry: String?,
    logicalEndRetry: String?,
    logicalStartRetryIsNext: Boolean,
    logicalEndRetryIsNext: Boolean,
    reverse: Boolean,
    isVertical: Boolean,
): ComicCanvasItem.PagerTransition =
    if (reverse) {
        ComicCanvasItem.PagerTransition(
            key = key,
            chapterId = chapterId,
            pagePos = pagePos,
            firstLabel = logicalEndLabel,
            secondLabel = logicalStartLabel,
            firstIsLoading = logicalEndLoading,
            secondIsLoading = logicalStartLoading,
            firstRetryUuid = logicalEndRetry,
            secondRetryUuid = logicalStartRetry,
            firstRetryIsNext = logicalEndRetryIsNext,
            secondRetryIsNext = logicalStartRetryIsNext,
            isVertical = isVertical,
        )
    } else {
        ComicCanvasItem.PagerTransition(
            key = key,
            chapterId = chapterId,
            pagePos = pagePos,
            firstLabel = logicalStartLabel,
            secondLabel = logicalEndLabel,
            firstIsLoading = logicalStartLoading,
            secondIsLoading = logicalEndLoading,
            firstRetryUuid = logicalStartRetry,
            secondRetryUuid = logicalEndRetry,
            firstRetryIsNext = logicalStartRetryIsNext,
            secondRetryIsNext = logicalEndRetryIsNext,
            isVertical = isVertical,
        )
    }

private fun groupIntoDoubleSpreads(
    chapterId: Int,
    pages: List<Content>,
    reverse: Boolean,
    firstPageAlone: Boolean,
): List<ComicCanvasItem.DoubleSpread> {
    if (pages.isEmpty()) return emptyList()
    val out = ArrayList<ComicCanvasItem.DoubleSpread>(pages.size / 2 + 1)
    var index = 0
    if (firstPageAlone) {
        out.add(
            ComicCanvasItem.DoubleSpread(
                chapterId = chapterId,
                pagePos = pages[0].mChapterPagePos + 1,
                pages = listOf(pages[0]),
                reverse = reverse,
            ),
        )
        index = 1
    }
    while (index < pages.size) {
        val first = pages[index]
        val second = pages.getOrNull(index + 1)
        out.add(
            ComicCanvasItem.DoubleSpread(
                chapterId = chapterId,
                pagePos = first.mChapterPagePos + 1,
                pages = if (second != null) listOf(first, second) else listOf(first),
                reverse = reverse,
            ),
        )
        index += 2
    }
    return out
}
