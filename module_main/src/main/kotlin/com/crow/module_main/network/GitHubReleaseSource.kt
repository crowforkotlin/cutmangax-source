package com.crow.module_main.network

import com.crow.base.tools.extensions.toTypeEntity
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.module_main.model.config.DownloadUrl
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.isValidApkDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val MAX_RELEASE_BYTES = 512L * 1024
private const val MAX_BUILD_BYTES = 64L * 1024
private val checksumLine = Regex("""([a-fA-F0-9]{64}) [ *]([A-Za-z0-9._-]+)""")
private val entityTag = Regex("(?:W/)?\"[!#-~]*\"")
private val stableTag = Regex("""v?[0-9]{1,9}\.[0-9]{1,9}\.[0-9]{1,9}""")
private val versionMarker = Regex("""<!--\s*cutmangax-version-code\s*:\s*(\d+)\s*-->""")
private val legacyCode = Regex("""内部版本号为\s*\x60(\d+)\x60""")
private val buildCode = Regex("""(?m)^[ \t]*const val version_code_release\s*=\s*(\d+)[ \t]*\r?$""")
private val buildName = Regex("""(?m)^[ \t]*const val version_name_release\s*=\s*"([^"]+)"[ \t]*\r?$""")

@Serializable
internal data class PublishedRelease(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val page: String,
    val draft: Boolean? = null,
    val prerelease: Boolean? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val body: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    fun toRelease(
        supportedAbis: List<String>,
        loadBuild: (String) -> String,
    ): Release {
        require(draft == false && prerelease == false && !publishedAt.isNullOrBlank())
        return createRelease(tag, page, supportedAbis, body, publishedAt, loadBuild) { name ->
            val asset = assets.singleOrNull { it.name == name } ?: return@createRelease null
            if (asset.url != URL.releaseAsset(tag, name) || asset.state != "uploaded" || asset.size <= 0) return@createRelease null
            asset.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
        }
    }
}

@Serializable
internal data class ReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val url: String = "",
    val state: String = "",
    val size: Long = 0,
    val digest: String? = null,
)

private fun versionCode(
    tag: String,
    notes: String,
    loadBuild: (String) -> String,
): Int {
    val codes = (versionMarker.findAll(notes) + legacyCode.findAll(notes)).map { it.groupValues[1] }.distinct().toList()
    // 旧发布说明没有机器字段时只读同一标签，主分支的版本可能已领先安装包。
    if (codes.isNotEmpty()) return codes.single().toInt()
    val build = loadBuild(URL.releaseConfig(tag))
    val name = buildName.findAll(build).single().groupValues[1]
    require(name == tag.removePrefix("v"))
    return buildCode
        .findAll(build)
        .single()
        .groupValues[1]
        .toInt()
}

private fun createRelease(
    tag: String,
    page: String,
    supportedAbis: List<String>,
    body: String?,
    publishedAt: String?,
    loadBuild: (String) -> String,
    digest: (String) -> String?,
): Release {
    require(stableTag.matches(tag) && page == URL.releasePage(tag))
    val version = tag.removePrefix("v")
    val abi = supportedAbis.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
    val downloads =
        listOfNotNull(abi, "universal").mapNotNull { arch ->
            val names = listOf("cutmangax-$version-$arch.apk", "app-$arch-release.apk")
            names.firstNotNullOfOrNull { name ->
                val sha = digest(name) ?: return@firstNotNullOfOrNull null
                if (!isValidApkDigest(sha)) return@firstNotNullOfOrNull null
                DownloadUrl("GitHub · $arch", URL.releaseAsset(tag, name), online = true, sha256 = sha)
            }
        }
    // 发布页先于附件可见，等安装包和摘要都就绪再提示。
    require(downloads.isNotEmpty())
    val notes = body.orEmpty()
    val code = versionCode(tag, notes, loadBuild)
    require(code > 0)
    return Release(
        versionCode = code,
        versionName = version,
        time = publishedAt?.take(10),
        title = "CutmangaX $version",
        content =
            notes
                .substringBefore("## 选择安装包")
                .substringBefore("## SHA-256")
                .replace(versionMarker, "")
                .trim()
                .removePrefix("# CutmangaX $version")
                .trim()
                .removePrefix("## 这次更新了什么")
                .replace("**", "")
                .trim()
                .take(2500),
        urls = downloads + DownloadUrl("GitHub", page),
    )
}

/** 公开发布信息只提供可选升级，不能改变已验签的强制策略。 */
class GitHubReleaseSource(
    client: OkHttpClient,
    private val supportedAbis: List<String>,
) {
    private val http =
        client
            .newBuilder()
            .followRedirects(false)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    private var snapshot: Pair<String, Release>? = null
    private var retryAtSeconds = 0L
    private var checksumRetryAtSeconds = 0L

    internal suspend fun latest(): Result<Release> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(fetchRelease())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }

    private fun fetchRelease(): Release {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12)
        if (System.currentTimeMillis() / 1000 < retryAtSeconds) return fetchChecksums(deadline)
        val cached = snapshot
        val request =
            requestBuilder(URL.LATEST_RELEASE)
                .header("Accept", "application/vnd.github+json")
                .apply { cached?.let { header("If-None-Match", it.first) } }
                .build()
        val data =
            execute(request, deadline).use { response ->
                if (response.code == 403 || response.code == 429) {
                    rememberRateLimit(response)
                    return@use null
                }
                if (response.code == 304 && cached != null) {
                    if (response.cacheControl.noStore) snapshot = null
                    return cached.second
                }
                val etag = response.header("ETag")?.takeIf { !response.cacheControl.noStore && it.length <= 256 && entityTag.matches(it) }
                val release = response.readText(MAX_RELEASE_BYTES).toTypeEntity<PublishedRelease>() ?: throw IOException("Invalid release")
                etag to release
            } ?: return fetchChecksums(deadline)
        val release = data.second.toRelease(supportedAbis) { link -> readBuild(link, deadline) }
        snapshot = data.first?.let { it to release }
        return release
    }

    private fun rememberRateLimit(response: Response) {
        val now = System.currentTimeMillis() / 1000
        val retry = response.header("Retry-After")?.toLongOrNull()
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
        retryAtSeconds =
            when {
                retry != null -> now + retry.coerceIn(1, 86_400)
                response.header("X-RateLimit-Remaining") == "0" && reset != null -> reset.coerceIn(now + 1, now + 86_400)
                else -> now + 60
            }
    }

    // 接口限流时通过正式版随包发布的校验清单确认版本。只接受本仓标签和专用附件域名。
    private fun fetchChecksums(deadline: Long): Release {
        val now = System.currentTimeMillis() / 1000
        if (now < checksumRetryAtSeconds) throw IOException("Rate limited")
        // 接口冷却期间手动检查仍可查正式版。清单也不可用时避免连续请求。
        checksumRetryAtSeconds = now + 60
        val tagged = redirect(URL.LATEST_CHECKSUMS, deadline)
        val tag = tagged.substringBeforeLast('/').substringAfterLast('/')
        require(stableTag.matches(tag) && tagged == URL.releaseAsset(tag, URL.RELEASE_CHECKSUMS))
        val target = redirect(tagged, deadline).toHttpUrl()
        require(target.isHttps && target.host == URL.RELEASE_ASSET_HOST && target.port == 443)
        require(target.username.isEmpty() && target.password.isEmpty())
        val lines =
            execute(requestBuilder(target.toString()).build(), deadline).use { response ->
                response
                    .readText(8192)
                    .lineSequence()
                    .mapNotNull { checksumLine.matchEntire(it) }
                    .toList()
            }
        val release =
            createRelease(tag, URL.releasePage(tag), supportedAbis, null, null, { readBuild(it, deadline) }) { name ->
                lines.singleOrNull { it.groupValues[2] == name }?.groupValues?.get(1)
            }
        checksumRetryAtSeconds = 0L
        return release
    }

    private fun redirect(
        url: String,
        deadline: Long,
    ): String =
        execute(requestBuilder(url).build(), deadline).use { response ->
            if (response.code != 302) throw IOException("Missing release redirect")
            response.header("Location") ?: throw IOException("Missing release location")
        }

    private fun readBuild(
        link: String,
        deadline: Long,
    ): String = execute(requestBuilder(link).build(), deadline).use { it.readText(MAX_BUILD_BYTES) }

    private fun execute(
        request: Request,
        deadline: Long,
    ): Response {
        val remaining = deadline - System.nanoTime()
        if (remaining <= 0L) throw IOException("Update check timeout")
        val call = http.newCall(request)
        call.timeout().timeout(minOf(remaining, TimeUnit.SECONDS.toNanos(8)), TimeUnit.NANOSECONDS)
        return call.execute()
    }

    private fun requestBuilder(url: String) = Request.Builder().url(url).header("User-Agent", "CutmangaX-Android")

    private fun Response.readText(limit: Long): String {
        if (code != 200) throw IOException("HTTP $code")
        val source = body.source()
        if (body.contentLength() > limit || source.request(limit + 1)) throw IOException("Response too large")
        return source.readUtf8()
    }
}
