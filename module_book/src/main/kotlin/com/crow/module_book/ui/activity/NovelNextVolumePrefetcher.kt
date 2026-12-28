package com.crow.module_book.ui.activity

import com.crow.module_book.model.resp.novel_catelogue.Volume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NOVEL_PREFETCH_MIN_FREE_BYTES: Long = 32L * 1024L * 1024L
private const val NOVEL_PREFETCH_SINGLE_CHAPTER_TAIL_NUMERATOR = 2
private const val NOVEL_PREFETCH_SINGLE_CHAPTER_TAIL_DENOMINATOR = 3
private const val NOVEL_PREFETCH_DEBOUNCE_MS = 300L

/** 预取决策所需的前台落位快照；只含纯数据，便于边界单测。 */
internal data class NovelPrefetchRequest(
    val account: String,
    val pathword: String,
    val volumeId: String,
    val volumeIds: List<String>,
    val chapterIndex: Int,
    val chapterCount: Int,
    val singleChapterTail: Boolean,
    val foreground: Boolean,
    val offlineOnly: Boolean,
    val busy: Boolean,
)

internal enum class NovelPrefetchAction {
    KEEP,
    CANCEL_RELEASE,
    START,
    SKIP,
}

/** 预取去重与消费校验使用的类型安全键，避免字符串拼接分隔符冲突。 */
internal data class NovelPrefetchKey(
    val account: String,
    val pathword: String,
    val volumeId: String,
    val nextVolumeId: String,
)

/** 目录中紧邻当前卷的下一卷；卷尾、未知卷或空 id 返回 null。 */
internal fun resolveNextNovelVolumeId(
    volumeIds: List<String>,
    currentVolumeId: String,
): String? {
    if (currentVolumeId.isBlank()) return null
    val index = volumeIds.indexOf(currentVolumeId)
    if (index < 0 || index >= volumeIds.lastIndex) return null
    return volumeIds[index + 1].takeIf { it.isNotBlank() && it != currentVolumeId }
}

/** 只有末章（单章卷还需正文后段）才视为接近卷尾。 */
internal fun isNovelPrefetchBoundary(
    chapterIndex: Int,
    chapterCount: Int,
    singleChapterTail: Boolean,
): Boolean {
    if (chapterCount <= 0 || chapterIndex != chapterCount - 1) return false
    return chapterCount > 1 || singleChapterTail
}

/**
 * 单章卷是否进入正文后段：优先按统一位置的 0 起段落下标与总段数后 1/3 比较；
 * 无位置时仅滚动模式可退回旧条目下标，分页模式无位置保守不预取。
 */
internal fun isNovelSingleChapterTail(
    paragraphCount: Int,
    paragraphIndex: Int?,
    legacyIndex: Int,
    paged: Boolean,
): Boolean {
    if (paragraphCount <= 0) return false
    val index: Long =
        when {
            paragraphIndex != null && paragraphIndex >= 0 -> paragraphIndex.toLong()
            paged || legacyIndex <= 0 -> return false
            else -> legacyIndex.toLong()
        }
    return index * NOVEL_PREFETCH_SINGLE_CHAPTER_TAIL_DENOMINATOR >=
        paragraphCount.toLong() * NOVEL_PREFETCH_SINGLE_CHAPTER_TAIL_NUMERATOR
}

/** 无统一位置时按旧条目下标判断；分页模式缺少位置保守返回 false。 */
internal fun isNovelSingleChapterTail(
    paragraphCount: Int,
    legacyIndex: Int,
    paged: Boolean,
): Boolean = isNovelSingleChapterTail(paragraphCount, null, legacyIndex, paged)

/** 仅非离线、系统确认非计费联网且有内存余量才允许后台匿名取正文。 */
internal fun canFetchNovelPrefetchOverNetwork(
    offlineOnly: Boolean,
    nonMeteredNetwork: Boolean,
    hasMemoryHeadroom: Boolean,
): Boolean = !offlineOnly && nonMeteredNetwork && hasMemoryHeadroom

/** 低内存或可用内存不足（固定下限与总内存 5% 取大）时放弃预取。 */
internal fun hasNovelPrefetchMemoryHeadroom(
    availableBytes: Long,
    totalBytes: Long,
    lowMemory: Boolean,
): Boolean {
    if (lowMemory || availableBytes <= 0L || totalBytes <= 0L) return false
    val minimum = maxOf(NOVEL_PREFETCH_MIN_FREE_BYTES, totalBytes / 20L)
    return availableBytes >= minimum
}

internal fun novelPrefetchKey(
    account: String,
    pathword: String,
    volumeId: String,
    nextVolumeId: String,
): NovelPrefetchKey = NovelPrefetchKey(account, pathword, volumeId, nextVolumeId)

/** 根据前台落位与当前状态决定保留、取消释放或开始一次预取。 */
internal fun decideNovelPrefetchAction(
    request: NovelPrefetchRequest,
    accountCurrent: Boolean,
    activeKey: NovelPrefetchKey?,
    candidateKey: NovelPrefetchKey?,
    handledKey: NovelPrefetchKey?,
): NovelPrefetchAction {
    val nextVolumeId =
        resolveNextNovelVolumeId(request.volumeIds, request.volumeId)
            ?: return NovelPrefetchAction.CANCEL_RELEASE
    val valid =
        request.foreground &&
            !request.offlineOnly &&
            accountCurrent &&
            !request.busy &&
            request.pathword.isNotBlank() &&
            isNovelPrefetchBoundary(
                chapterIndex = request.chapterIndex,
                chapterCount = request.chapterCount,
                singleChapterTail = request.singleChapterTail,
            )
    if (!valid) return NovelPrefetchAction.CANCEL_RELEASE
    val key = novelPrefetchKey(request.account, request.pathword, request.volumeId, nextVolumeId)
    if (activeKey == key || candidateKey == key) return NovelPrefetchAction.KEEP
    if (handledKey == key) return NovelPrefetchAction.SKIP
    return NovelPrefetchAction.START
}

/** 切入时只接受键内账号、作品与目标卷匹配，且非离线、本机尚无更新缓存的候选。 */
internal fun canUseNovelPrefetchCandidate(
    candidateAccount: String,
    candidatePathword: String,
    candidateVolumeId: String,
    account: String,
    pathword: String,
    volumeId: String,
    offlineOnly: Boolean,
    accountCurrent: Boolean,
    localCachePresent: Boolean,
): Boolean =
    !offlineOnly &&
        accountCurrent &&
        !localCachePresent &&
        candidateAccount == account &&
        candidatePathword == pathword &&
        candidateVolumeId == volumeId

internal data class NovelPrefetchCandidate(
    val key: NovelPrefetchKey,
    val volume: Volume,
    val text: String,
) {
    val account: String get() = key.account
    val pathword: String get() = key.pathword
    val volumeId: String get() = key.nextVolumeId
}

/**
 * 小说下一卷预取器：只保留一个内存候选，不写缓存/进度、不触发同步与界面。
 * 公开方法在主线程调用；读盘与网络切到 IO，取消时释放候选与在途协程。
 */
internal class NovelNextVolumePrefetcher(
    private val scope: CoroutineScope,
    private val isAccountCurrent: () -> Boolean,
    private val fetchCatalogue: suspend (pathword: String, volumeId: String) -> Volume?,
    private val fetchText: suspend (address: String) -> String?,
    private val hasCachedText: (pathword: String, volumeId: String) -> Boolean,
    private val canUseNetwork: () -> Boolean,
    private val hasMemoryHeadroom: () -> Boolean,
    private val debounceMillis: Long = NOVEL_PREFETCH_DEBOUNCE_MS,
) {
    private var generation = 0
    private var job: Job? = null
    private var activeKey: NovelPrefetchKey? = null
    private var handledKey: NovelPrefetchKey? = null
    private var candidate: NovelPrefetchCandidate? = null

    fun evaluate(request: NovelPrefetchRequest) {
        val action =
            decideNovelPrefetchAction(
                request = request,
                accountCurrent = isAccountCurrent(),
                activeKey = activeKey,
                candidateKey = candidate?.key,
                handledKey = handledKey,
            )
        when (action) {
            NovelPrefetchAction.CANCEL_RELEASE -> onTargetChanged()
            NovelPrefetchAction.KEEP -> Unit
            NovelPrefetchAction.SKIP, NovelPrefetchAction.START -> {
                val nextVolumeId = resolveNextNovelVolumeId(request.volumeIds, request.volumeId)
                if (nextVolumeId == null) {
                    onTargetChanged()
                } else {
                    val key = novelPrefetchKey(request.account, request.pathword, request.volumeId, nextVolumeId)
                    if (activeKey != null && activeKey != key) cancelActive()
                    if (candidate?.key != key) candidate = null
                    if (action == NovelPrefetchAction.START) start(request, nextVolumeId, key)
                }
            }
        }
    }

    /** 前台开始加载某卷：取消在途预取；仅当目标正是已就绪候选卷时保留候选供切入消费。 */
    fun onLoadTarget(targetId: String?) {
        cancelActive()
        handledKey = null
        if (candidate?.volumeId != targetId) candidate = null
    }

    /** 退后台、离开卷尾、切换卷/书/账号或目录变化时取消并释放候选。 */
    fun onTargetChanged() {
        cancelActive()
        candidate = null
        handledKey = null
    }

    /** 用户真实切入目标卷时按卷 ID 与账号取走候选；离线或本地已有更新缓存时丢弃。 */
    fun consume(
        account: String,
        pathword: String,
        volumeId: String,
        offlineOnly: Boolean,
        accountCurrent: Boolean,
        localCachePresent: Boolean,
    ): NovelPrefetchCandidate? {
        val current = candidate ?: return null
        candidate = null
        val usable =
            canUseNovelPrefetchCandidate(
                candidateAccount = current.account,
                candidatePathword = current.pathword,
                candidateVolumeId = current.volumeId,
                account = account,
                pathword = pathword,
                volumeId = volumeId,
                offlineOnly = offlineOnly,
                accountCurrent = accountCurrent,
                localCachePresent = localCachePresent,
            )
        if (!usable) return null
        cancelActive()
        handledKey = null
        return current
    }

    private fun canFetchNow(offlineOnly: Boolean): Boolean =
        canFetchNovelPrefetchOverNetwork(offlineOnly, canUseNetwork(), hasMemoryHeadroom())

    private fun start(
        request: NovelPrefetchRequest,
        nextVolumeId: String,
        key: NovelPrefetchKey,
    ) {
        val token = ++generation
        activeKey = key
        handledKey = key
        job =
            scope.launch {
                try {
                    // 短延迟合并连续落位事件，避免滚动过程中立即读盘或发起请求。
                    if (debounceMillis > 0L) delay(debounceMillis)
                    if (!isCurrent(token, key)) return@launch
                    val cached =
                        withContext(Dispatchers.IO) {
                            runCatching { hasCachedText(request.pathword, nextVolumeId) }.getOrDefault(false)
                        }
                    if (!isCurrent(token, key)) return@launch
                    if (cached) return@launch
                    if (!canFetchNow(request.offlineOnly)) {
                        // 网络或内存条件暂不满足不记为已处理，后续稳定事件可重试。
                        if (isCurrent(token, key)) handledKey = null
                        return@launch
                    }
                    val volume = fetchCatalogue(request.pathword, nextVolumeId) ?: return@launch
                    if (!isCurrent(token, key)) return@launch
                    if (volume.contents.isEmpty()) return@launch
                    val address = volume.txtAddr?.takeIf { it.isNotBlank() } ?: return@launch
                    // 取正文前再次校验网络与内存，避免等待目录期间条件变化后继续下载。
                    if (!canFetchNow(request.offlineOnly)) {
                        if (isCurrent(token, key)) handledKey = null
                        return@launch
                    }
                    val text = fetchText(address)?.takeIf { it.isNotBlank() } ?: return@launch
                    if (!isCurrent(token, key)) return@launch
                    candidate = NovelPrefetchCandidate(key = key, volume = volume, text = text)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    // 预取失败静默放弃，切入时仍走原前台流程。
                } finally {
                    if (token == generation) {
                        job = null
                        activeKey = null
                    }
                }
            }
    }

    private fun isCurrent(
        token: Int,
        key: NovelPrefetchKey,
    ): Boolean = token == generation && activeKey == key && isAccountCurrent()

    private fun cancelActive() {
        generation++
        activeKey = null
        val previous = job
        job = null
        previous?.cancel()
    }
}
