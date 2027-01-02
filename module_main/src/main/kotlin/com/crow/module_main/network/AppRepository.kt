package com.crow.module_main.network

import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.config.ConfigTransportUnavailable
import com.crow.mangax.model.MangaXStrings.Repository
import com.crow.module_main.model.config.Changelog
import com.crow.module_main.model.config.GroupLink
import com.crow.module_main.model.config.HeaderPatch
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.SiteList
import com.crow.module_main.model.config.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.serializer
import java.io.File

internal const val NOTICE_FRESH_MAX_AGE_MS = 60_000L
internal const val NOTICE_STALE_MAX_AGE_MS = 300_000L
internal const val NOTICE_RETRY_DELAY_MS = 250L

data class NoticeDisplay(
    val notice: Notice,
    val cached: Boolean = false,
)

/**
 * 远程配置入口。
 *
 * 所有方法都在 IO 线程上执行，失败一律返回 `Result.failure`，不抛异常给调用方：
 * 配置拿不到不是致命错误，界面应该退回内置默认值而不是崩溃或空白。
 */
class AppRepository(
    private val config: ConfigRepository,
    private val noticeCache: File? = null,
) {
    suspend fun site(): Result<SiteList> = read(Repository.SITE, serializer<SiteList>())

    private val noticeRequest = SingleFlight<Result<Notice>>()
    private val updateRequest = SingleFlight<Result<UpdateInfo>>()

    suspend fun notice(): Result<Notice> =
        noticeRequest.await {
            read(Repository.NOTICE, serializer<Notice>(), noticeCache)
        }

    suspend fun noticeForDisplay(): NoticeDisplay? {
        val cache = noticeCache
        val readCached: (suspend (Long) -> Result<Notice>)? =
            if (cache == null) {
                null
            } else {
                { maxAgeMillis -> readCachedNotice(cache, maxAgeMillis) }
            }
        return loadNoticeForDisplay(
            readCached = readCached,
            loadOnline = { notice() },
        )
    }

    // 自动轮询和手动检查只合并同时发生的请求，不缓存旧版本结果。
    suspend fun update(): Result<UpdateInfo> =
        updateRequest.await {
            read(Repository.UPDATE, serializer<UpdateInfo>())
        }

    suspend fun changelog(): Result<Changelog> = read(Repository.CHANGELOG, serializer<Changelog>())

    suspend fun headerCopy(): Result<HeaderPatch> = read(Repository.HEADER_COPY, serializer<HeaderPatch>())

    suspend fun headerHot(): Result<HeaderPatch> = read(Repository.HEADER_HOT, serializer<HeaderPatch>())

    suspend fun group(): Result<GroupLink> = read(Repository.GROUP, serializer<GroupLink>())

    private suspend fun readCachedNotice(
        cache: File,
        maxAgeMillis: Long,
    ): Result<Notice> =
        withContext(Dispatchers.IO) {
            config.readCached(Repository.NOTICE, serializer<Notice>(), cache, maxAgeMillis)
        }

    private suspend fun <T> read(
        file: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        cacheFile: File? = null,
    ): Result<T> = withContext(Dispatchers.IO) { config.read(file, serializer, cacheFile) }
}

internal suspend fun loadNoticeForDisplay(
    readCached: (suspend (Long) -> Result<Notice>)?,
    loadOnline: suspend () -> Result<Notice>,
    retryDelayMillis: Long = NOTICE_RETRY_DELAY_MS,
): NoticeDisplay? {
    if (readCached != null) {
        val fresh = readCached(NOTICE_FRESH_MAX_AGE_MS).rethrowCancellation()
        if (fresh.isSuccess) return NoticeDisplay(fresh.getOrThrow())
    }
    val online = loadOnline().rethrowCancellation()
    if (online.isSuccess) return NoticeDisplay(online.getOrThrow())
    if (online.exceptionOrNull() !is ConfigTransportUnavailable) return null
    // 仅临时传输失败才允许回退到仍在校验有效期内的可信快照。
    if (readCached != null) {
        val stale = readCached(NOTICE_STALE_MAX_AGE_MS).rethrowCancellation()
        if (stale.isSuccess) return NoticeDisplay(stale.getOrThrow(), cached = true)
    }
    // 没有可用快照时最多重试一次，避免断网时持续发起请求。
    delay(retryDelayMillis)
    return loadOnline()
        .rethrowCancellation()
        .getOrNull()
        ?.let { NoticeDisplay(it) }
}

private fun <T> Result<T>.rethrowCancellation(): Result<T> {
    val error = exceptionOrNull()
    if (error is CancellationException) throw error
    return this
}

// 前台回调和轮询服务可能同时发起请求。等待者取消不影响其他调用方。
internal class SingleFlight<T> {
    private var pending: CompletableDeferred<T>? = null

    suspend fun await(load: suspend () -> T): T {
        var retried = false
        while (true) {
            val leader = CompletableDeferred<T>()
            val active = synchronized(this) { pending ?: leader.also { pending = it } }
            if (active !== leader) {
                try {
                    return active.await()
                } catch (error: CancellationException) {
                    // 等待者自身被取消时原样传播；仅领头失败允许其合并重试一轮。
                    if (!currentCoroutineContext().isActive || retried) throw error
                    retried = true
                    continue
                }
            }
            try {
                val result = load()
                synchronized(this) { if (pending === leader) pending = null }
                leader.complete(result)
                return result
            } catch (error: Throwable) {
                // 先清理 pending 再唤醒等待者，避免旧领头覆盖重试建立的新请求。
                synchronized(this) { if (pending === leader) pending = null }
                leader.completeExceptionally(error)
                throw error
            }
        }
    }
}
