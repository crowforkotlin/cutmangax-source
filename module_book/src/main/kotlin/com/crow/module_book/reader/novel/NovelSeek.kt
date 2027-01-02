package com.crow.module_book.reader.novel

import com.crow.module_book.ui.helper.NovelProgressStore
import kotlin.math.roundToInt

/** 拖动条范围：章内按逐页页号或滚动段落，全卷按章节。 */
enum class NovelSeekScope {
    CHAPTER,
    VOLUME,
}

/** 松手后提交的统一目标；[originChapterIndex] 丢弃跨章迟到拖动，章内逐页带 [pageIndex]、滚动带 [itemIndex]，全卷带 [chapterIndex]。 */
data class NovelSeekTarget(
    val scope: NovelSeekScope,
    val originChapterIndex: Int,
    val chapterIndex: Int,
    val pageIndex: Int? = null,
    val itemIndex: Int? = null,
)

/** 拖动停靠点预览：统一表示页码、段落序号或章节序号及整章进度百分比。 */
internal data class NovelSeekPreview(
    val stop: Int,
    val stopCount: Int,
    val percent: Int,
)

/** 章首统一带位置，避免旧版页号在切换阅读模式时影响定位。 */
internal fun novelChapterStart(
    chapter: Int,
    mode: Int,
): NovelProgressStore.Progress = NovelProgressStore.Progress(chapter, 0, 0, mode, NovelLocation(chapter, 0, 0))

/** 恢复请求只有在正文消费并落到目标章后才允许写入进度。 */
internal fun acceptNovelSettledChapter(
    chapter: Int,
    pending: NovelProgressStore.Progress?,
    consumed: NovelProgressStore.Progress?,
): Boolean = pending == null || (pending === consumed && pending.chapterIndex == chapter)

/** 正文向前退页时落在上一章末尾，目录和上下章按钮始终落在章首。 */
internal fun novelChapterStep(
    current: Int,
    chapterCount: Int,
    delta: Int,
    pageTurn: Boolean,
    mode: Int,
): NovelProgressStore.Progress? {
    if (delta != -1 && delta != 1) return null
    val chapter = current + delta
    if (chapter !in 0 until chapterCount) return null
    return if (delta < 0 && pageTurn) {
        NovelProgressStore.Progress(chapter, NovelProgressStore.AT_END, 0, mode)
    } else {
        novelChapterStart(chapter, mode)
    }
}

/** 拖动目标在落位前按当前模式和正文范围校验，滚动末端使用章尾哨兵。 */
internal fun novelSeekProgress(
    target: NovelSeekTarget,
    currentChapter: Int,
    chapterCount: Int,
    paged: Boolean,
    paragraphCount: Int,
): NovelProgressStore.Progress? {
    val chapter = target.chapterIndex
    if (target.originChapterIndex != currentChapter || chapter !in 0 until chapterCount) return null
    val mode = if (paged) NovelProgressStore.MODE_PAGED else NovelProgressStore.MODE_SCROLL
    if (target.scope == NovelSeekScope.VOLUME) return novelChapterStart(chapter, mode)
    if (chapter != currentChapter) return null
    val page = target.pageIndex
    if (page != null) {
        if (!paged || page < 0) return null
        return NovelProgressStore.Progress(chapter, page, 0, mode)
    }
    val item = target.itemIndex ?: return null
    if (paged || paragraphCount <= 0) return null
    return when {
        item <= 0 -> novelChapterStart(chapter, mode)
        item >= paragraphCount -> NovelProgressStore.Progress(chapter, NovelProgressStore.AT_END, 0, mode)
        else ->
            NovelProgressStore.Progress(
                chapter,
                item,
                0,
                mode,
                if (item == 1) null else NovelLocation(chapter, item - 1, 0),
            )
    }
}

/** 拖动条停靠点总数；空内容返回 0，滚动章内额外包含章首与章尾停靠点。 */
internal fun novelSeekStopCount(
    scope: NovelSeekScope,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): Int =
    when (scope) {
        NovelSeekScope.CHAPTER ->
            if (paged) {
                pageCount.coerceAtLeast(0)
            } else if (paragraphCount > 0) {
                paragraphCount + 1
            } else {
                0
            }
        NovelSeekScope.VOLUME -> chapterCount.coerceAtLeast(0)
    }

/** 预览与提交共用的停靠点换算：连续值归一到最近整数停靠点，NaN 回落起点、越界夹到两端，首停靠点 0、末停靠点 100。 */
internal fun novelSeekPreview(
    scope: NovelSeekScope,
    raw: Float,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): NovelSeekPreview? {
    val stopCount = novelSeekStopCount(scope, paged, pageCount, paragraphCount, chapterCount)
    if (stopCount <= 0) return null
    val maxStop = stopCount - 1
    val stop =
        when {
            maxStop <= 0 || raw.isNaN() || raw <= 0f -> 0
            raw >= maxStop.toFloat() -> maxStop
            else -> raw.roundToInt().coerceIn(0, maxStop)
        }
    val percent = if (stopCount == 1) 100 else ((stop.toLong() * 100L) / maxStop.toLong()).toInt()
    return NovelSeekPreview(stop, stopCount, percent)
}

/** 松手提交目标换算：与预览共用停靠点规则，单章、空内容与越界值都返回安全结果。 */
internal fun novelSeekTarget(
    scope: NovelSeekScope,
    raw: Float,
    originChapterIndex: Int,
    paged: Boolean,
    pageCount: Int,
    paragraphCount: Int,
    chapterCount: Int,
): NovelSeekTarget? {
    if (scope == NovelSeekScope.VOLUME && chapterCount <= 1) return null
    val preview = novelSeekPreview(scope, raw, paged, pageCount, paragraphCount, chapterCount) ?: return null
    val chapter = originChapterIndex
    return when (scope) {
        NovelSeekScope.VOLUME -> NovelSeekTarget(scope, chapter, preview.stop)
        NovelSeekScope.CHAPTER ->
            NovelSeekTarget(
                scope = scope,
                originChapterIndex = chapter,
                chapterIndex = chapter,
                pageIndex = preview.stop.takeIf { paged },
                itemIndex = preview.stop.takeIf { !paged },
            )
    }
}

/** 跳转来源快照：卷标识与最后一次实际落位的进度，仅保存在阅读器内存中。 */
internal data class NovelReturnSource(
    val volumeId: String,
    val progress: NovelProgressStore.Progress,
)

/** 翻页跨卷时的目标边界，需等目标卷章节加载后才能解析。 */
internal enum class NovelVolumePageEdge {
    START,
    END,
}

/** 跨卷跳转请求：只有目标卷匹配时才应用进度，返回来源只在真正落位时消费。 */
internal data class NovelVolumeJump(
    val volumeId: String,
    val progress: NovelProgressStore.Progress? = null,
    val consumeReturn: Boolean = false,
    /** 记录型跨卷跳转的来源快照，仅在目标卷实际渲染成功后写入，避免失败或覆盖时丢失旧返回点。 */
    val origin: NovelReturnSource? = null,
    val pageEdge: NovelVolumePageEdge? = null,
)

/** 普通翻页不记录或消费返回点。 */
internal fun novelVolumePageTurnJump(
    volumeId: String,
    direction: Int,
): NovelVolumeJump? =
    when (direction) {
        -1 -> NovelVolumeJump(volumeId, pageEdge = NovelVolumePageEdge.END)
        1 -> NovelVolumeJump(volumeId, pageEdge = NovelVolumePageEdge.START)
        else -> null
    }

/** 只有正文跨卷翻页可以用反向点击撤销，目录和书签加载沿用各自的跳转请求。 */
internal fun reversesNovelVolumeTurn(
    jump: NovelVolumeJump?,
    direction: Int,
): Boolean =
    when (jump?.pageEdge) {
        NovelVolumePageEdge.START -> direction == -1
        NovelVolumePageEdge.END -> direction == 1
        null -> false
    }

/** 目标卷章节就绪后，将翻页意图转换为章内恢复进度。 */
internal fun resolveNovelVolumePageTurnProgress(
    jump: NovelVolumeJump?,
    targetVolumeId: String,
    chapterCount: Int,
    mode: Int,
): NovelProgressStore.Progress? {
    val edge = jump?.takeIf { it.volumeId == targetVolumeId }?.pageEdge ?: return null
    if (chapterCount <= 0) return null
    return when (edge) {
        NovelVolumePageEdge.START -> novelChapterStart(0, mode)
        NovelVolumePageEdge.END -> NovelProgressStore.Progress(chapterCount - 1, NovelProgressStore.AT_END, 0, mode)
    }
}

/** 生成有效且位置变化的跳转来源；无效、同位置或账号不匹配时返回 null。 */
internal fun novelReturnOrigin(
    settled: NovelProgressStore.Progress?,
    volumeId: String,
    accountMatches: Boolean,
    samePlace: Boolean,
): NovelReturnSource? =
    if (accountMatches && !samePlace && settled != null && volumeId.isNotBlank()) {
        NovelReturnSource(volumeId, settled)
    } else {
        null
    }

/** 有效且位置变化的跳转前才更新来源；正常翻页、上下章、原地或无效跳转保持原来源。 */
internal fun updateNovelReturnSource(
    current: NovelReturnSource?,
    settled: NovelProgressStore.Progress?,
    volumeId: String,
    accountMatches: Boolean,
    samePlace: Boolean,
): NovelReturnSource? = novelReturnOrigin(settled, volumeId, accountMatches, samePlace) ?: current

/**
 * 目标卷实际渲染成功后的来源处理：记录型请求写入携带的 origin，返回请求仅在进度有效且匹配时消费；
 * 普通换卷、目标不匹配、无效进度或失败覆盖都保持原来源。
 */
internal fun resolveNovelReturnSourceAfterRender(
    current: NovelReturnSource?,
    jump: NovelVolumeJump?,
    targetVolumeId: String,
    progressValid: Boolean = true,
): NovelReturnSource? {
    val matched = jump?.takeIf { it.volumeId == targetVolumeId } ?: return current
    return when {
        matched.consumeReturn ->
            if (progressValid) {
                consumeNovelReturnSource(current, targetVolumeId, matched.progress)
            } else {
                current
            }
        else -> matched.origin ?: current
    }
}

/** 返回来源必须同时匹配卷标识与完整进度，避免覆盖后的旧请求误消费新来源。 */
internal fun matchesNovelReturnSource(
    current: NovelReturnSource?,
    volumeId: String,
    progress: NovelProgressStore.Progress?,
): Boolean =
    current != null &&
        progress != null &&
        current.volumeId == volumeId &&
        current.progress == progress

/** 仅在来源匹配时清空返回点；取消、失败或被覆盖的请求不消费来源。 */
internal fun consumeNovelReturnSource(
    current: NovelReturnSource?,
    volumeId: String,
    progress: NovelProgressStore.Progress?,
): NovelReturnSource? = if (matchesNovelReturnSource(current, volumeId, progress)) null else current

/**
 * 跨卷跳转恢复进度解析：命中目标卷的内存请求优先，其次保留切卷从卷首开始的既有行为，
 * 同卷加载才读取落盘进度，避免切卷或命中请求时产生额外 IO。
 */
internal fun resolveNovelJumpProgress(
    jump: NovelVolumeJump?,
    targetVolumeId: String,
    switching: Boolean,
    loadSaved: () -> NovelProgressStore.Progress?,
): NovelProgressStore.Progress? {
    val matched = jump?.takeIf { it.volumeId == targetVolumeId }?.progress
    return when {
        matched != null -> matched
        switching -> null
        else -> loadSaved()
    }
}

/** 位置失效时退回旧页号或条目偏移，与现有恢复规则保持一致。 */
internal fun normalizeNovelJumpProgress(
    progress: NovelProgressStore.Progress,
    paragraphs: List<String>,
): NovelProgressStore.Progress {
    val location =
        progress.location
            ?.takeIf { it.chapterIndex == progress.chapterIndex }
            ?.validIn(paragraphs)
    return if (location == progress.location) progress else progress.copy(location = location)
}

/** 滚动目标缺少统一位置时，按旧条目下标换算段首位置用于原地判断。 */
private fun scrollTargetLocation(
    progress: NovelProgressStore.Progress,
    paragraphCount: Int,
): NovelLocation? {
    progress.location?.takeIf { it.chapterIndex == progress.chapterIndex }?.let { return it }
    if (progress.mode != NovelProgressStore.MODE_SCROLL) return null
    if (progress.index <= 0) return NovelLocation(progress.chapterIndex, 0, 0)
    if (paragraphCount > 0 && progress.index in 1..paragraphCount) {
        return NovelLocation(progress.chapterIndex, progress.index - 1, 0)
    }
    return null
}

/**
 * 判断跳转是否落在当前原地：逐页比较页号，滚动比较统一位置与偏移；
 * 章尾哨兵额外识别已落在末段末尾的快照，避免无效拖动覆盖已有来源。
 */
internal fun isNovelJumpSamePlace(
    current: NovelProgressStore.Progress?,
    target: NovelProgressStore.Progress,
    sameVolume: Boolean,
    paragraphCount: Int = 0,
    lastParagraphLength: Int = 0,
): Boolean {
    if (!sameVolume || current == null) return false
    if (current.chapterIndex != target.chapterIndex) return false
    if (current.mode != target.mode) return false
    if (target.mode == NovelProgressStore.MODE_PAGED) {
        return current.index == target.index
    }
    if (target.index == NovelProgressStore.AT_END) {
        val location = current.location
        return current.index == NovelProgressStore.AT_END ||
            (
                location != null &&
                    paragraphCount > 0 &&
                    location.chapterIndex == target.chapterIndex &&
                    location.paragraphIndex == paragraphCount - 1 &&
                    location.charOffset == lastParagraphLength
            )
    }
    val targetLocation = scrollTargetLocation(target, paragraphCount)
    val currentLocation = current.location
    if (targetLocation != null && currentLocation != null) {
        return currentLocation == targetLocation && current.offset == 0
    }
    return current.index == target.index && current.offset == target.offset
}
