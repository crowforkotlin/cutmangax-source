package com.crow.module_main.network

import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.model.MangaXStrings.Repository
import com.crow.module_main.model.config.DownloadUrl
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.model.config.isForceUpdate
import com.crow.module_main.model.config.validUpdateUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException

data class UpdateCheck(
    val info: UpdateInfo,
    val partial: Boolean,
    val hasUpdate: Boolean,
)

class UpdateRepository(
    private val config: ConfigRepository,
    private val github: GitHubReleaseSource,
    private val installedVersion: Long,
) {
    private val requests = SingleFlight<Result<UpdateCheck>>()

    suspend fun check(): Result<UpdateCheck> =
        requests.await {
            coroutineScope {
                val published = async { github.latest() }
                val signed = withContext(Dispatchers.IO) { config.read(Repository.UPDATE, UpdateInfo.serializer()) }
                resolveUpdate(installedVersion, signed, published.await())
            }
        }
}

internal fun resolveUpdate(
    installedVersion: Long,
    signed: Result<UpdateInfo>,
    published: Result<Release>,
): Result<UpdateCheck> {
    signed.exceptionOrNull()?.let { if (it is CancellationException) throw it }
    published.exceptionOrNull()?.let { if (it is CancellationException) throw it }
    val metadata =
        signed.getOrNull()?.takeIf { it.latest.versionCode > 0 }?.let { info ->
            info.copy(latest = info.latest.copy(urls = validUpdateUrls(info.latest.urls)))
        }
    val config = metadata?.takeIf { it.latest.urls.isNotEmpty() }
    val release = published.getOrNull()
    // 发布过程中可能先有版本号再有渠道。保留状态供设置页展示，不能让空渠道阻塞可下载的正式版。
    val missingChannels = metadata != null && metadata.latest.versionCode > installedVersion && config == null
    val selected =
        when {
            release == null -> metadata ?: return Result.failure(IOException("No usable update source"))
            missingChannels && release.versionCode <= installedVersion -> requireNotNull(metadata)
            config == null -> UpdateInfo(latest = release)
            release.versionCode < config.latest.versionCode -> config
            release.versionCode == config.latest.versionCode -> config.withReleaseAssets(release)
            // 强制策略只能指向签名配置实际发布的版本，不能转嫁给更高的公开版本。
            installedVersion < config.latest.versionCode && isForceUpdate(installedVersion, config.force, config.forceVersionCode) -> config
            else -> UpdateInfo(latest = release)
        }
    return Result.success(
        UpdateCheck(
            info = selected,
            partial = metadata == null || release == null || missingChannels,
            hasUpdate = selected.latest.versionCode > installedVersion && selected.latest.urls.isNotEmpty(),
        ),
    )
}

private fun UpdateInfo.withReleaseAssets(release: Release): UpdateInfo {
    if (latest.versionName.isNotBlank() && latest.versionName.trim() != release.versionName) return this
    // 旧直链的片段只用于标记在线安装，实际下载路径相同。已签名的摘要和打开方式始终优先。
    val remaining = latest.urls.groupBy { it.url.removeSuffix("#/") }.toMutableMap()
    val urls =
        release.urls.flatMap { node ->
            val configured = remaining.remove(node.url) ?: return@flatMap listOf(node)
            val digest = configured.firstNotNullOfOrNull(DownloadUrl::sha256) ?: node.sha256
            configured.distinctBy(DownloadUrl::online).map { channel ->
                if (channel.online && channel.sha256 == null) channel.copy(sha256 = digest) else channel
            }
        } + remaining.values.flatten()
    return copy(
        latest =
            latest.copy(
                versionName = latest.versionName.ifBlank { release.versionName },
                urls = urls.sortedByDescending(DownloadUrl::online),
            ),
    )
}
