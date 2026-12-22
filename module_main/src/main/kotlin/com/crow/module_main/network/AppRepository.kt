package com.crow.module_main.network

import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.model.MangaXStrings.Repository
import com.crow.module_main.model.config.Changelog
import com.crow.module_main.model.config.GroupLink
import com.crow.module_main.model.config.HeaderPatch
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.SiteList
import com.crow.module_main.model.config.UpdateInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.serializer

/**
 * 远程配置入口。
 *
 * 所有方法都在 IO 线程上执行，失败一律返回 `Result.failure`，不抛异常给调用方：
 * 配置拿不到不是致命错误，界面应该退回内置默认值而不是崩溃或空白。
 */
class AppRepository(
    private val config: ConfigRepository,
) {
    suspend fun site(): Result<SiteList> = read(Repository.SITE, serializer<SiteList>())

    private val noticeRequest = SingleFlight<Result<Notice>>()

    suspend fun notice(): Result<Notice> =
        noticeRequest.await {
            read(Repository.NOTICE, serializer<Notice>())
        }

    suspend fun update(): Result<UpdateInfo> = read(Repository.UPDATE, serializer<UpdateInfo>())

    suspend fun changelog(): Result<Changelog> = read(Repository.CHANGELOG, serializer<Changelog>())

    suspend fun headerCopy(): Result<HeaderPatch> = read(Repository.HEADER_COPY, serializer<HeaderPatch>())

    suspend fun headerHot(): Result<HeaderPatch> = read(Repository.HEADER_HOT, serializer<HeaderPatch>())

    suspend fun group(): Result<GroupLink> = read(Repository.GROUP, serializer<GroupLink>())

    private suspend fun <T> read(
        file: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): Result<T> = withContext(Dispatchers.IO) { config.read(file, serializer) }
}

// 前台回调和轮询服务可能同时发起请求。等待者取消不影响其他调用方。
internal class SingleFlight<T> {
    private var pending: CompletableDeferred<T>? = null

    suspend fun await(load: suspend () -> T): T {
        val leader = CompletableDeferred<T>()
        val active = synchronized(this) { pending ?: leader.also { pending = it } }
        if (active !== leader) return active.await()
        try {
            return load().also { leader.complete(it) }
        } catch (error: Throwable) {
            leader.completeExceptionally(error)
            throw error
        } finally {
            synchronized(this) { pending = null }
        }
    }
}
