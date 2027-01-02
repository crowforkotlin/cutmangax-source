package com.crow.module_main.network

import com.crow.base.tools.extensions.baseJson
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.module_main.model.config.Release
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseSourceTest {
    private val tag = "v1.10.0"
    private val hash = "a3".repeat(32)

    private fun asset(abi: String): ReleaseAsset {
        val name = "cutmangax-1.10.0-$abi.apk"
        return ReleaseAsset(name, URL.releaseAsset(tag, name), "uploaded", 123L, "sha256:$hash")
    }

    private val published =
        PublishedRelease(
            tag,
            URL.releasePage(tag),
            draft = false,
            prerelease = false,
            publishedAt = "2027-01-02T10:08:00Z",
            body = "## 这次更新了什么\n\n- **优化阅读**\n<!-- cutmangax-version-code: 16 -->\n## 选择安装包\n| 巨大的表格 |",
            assets = listOf(asset("universal"), asset("arm64-v8a"), asset("x86_64")),
        )

    private fun PublishedRelease.parse(abi: String = "arm64-v8a"): Release = toRelease(listOf(abi)) { error("unexpected lookup") }

    @Test
    fun stableReleaseSelectsCompatibleSignedAssetsAndCleansUpNotes() {
        val release = published.parse()
        assertEquals(16, release.versionCode)
        assertEquals("1.10.0", release.versionName)
        assertEquals("2027-01-02", release.time)
        assertEquals("- 优化阅读", release.content)
        assertEquals(listOf(asset("arm64-v8a").url, asset("universal").url, published.page), release.urls.map { it.url })
        assertTrue(release.urls.take(2).all { it.online && it.sha256 == hash })
        assertFalse(release.urls.last().online)
        assertEquals(
            asset("x86_64").url,
            published
                .parse("x86_64")
                .urls
                .first()
                .url,
        )
        assertEquals(
            asset("universal").url,
            published
                .parse("unknown")
                .urls
                .first()
                .url,
        )
    }

    @Test
    fun previousReleaseFormatAndStandardGradleArtifactAreRecognized() {
        val name = "app-arm64-v8a-release.apk"
        val entry = asset("arm64-v8a").copy(name = name, url = URL.releaseAsset(tag, name))
        val release = published.copy(body = "内部版本号为 \u006016\u0060。", assets = listOf(entry)).parse()
        assertEquals(16, release.versionCode)
        assertEquals(entry.url, release.urls.first().url)
    }

    @Test
    fun noVersionCodeLooksUpTheMatchingTagOnlyAndNeverGuesses() {
        val item = published.copy(body = null)
        val build = "    const val version_code_release = 16\r\n    const val version_name_release = \"1.10.0\"\r\n"
        val result =
            item.toRelease(emptyList()) {
                assertEquals(URL.releaseConfig(tag), it)
                build
            }
        assertEquals(16, result.versionCode)
        listOf("", build + build, build.replace("1.10.0", "1.9.9"), build.replace("16", "0")).forEach { text ->
            assertTrue(runCatching { item.toRelease(emptyList()) { text } }.isFailure)
        }
    }

    @Test
    fun rejectsUnpublishedAmbiguousOrUntrustedMetadata() {
        listOf(
            published.copy(draft = true),
            published.copy(prerelease = true),
            published.copy(prerelease = null),
            published.copy(draft = null),
            published.copy(publishedAt = null),
            published.copy(tag = "v1.10.0-beta", page = URL.releasePage("v1.10.0-beta")),
            published.copy(tag = "../main", page = URL.releasePage("../main")),
            published.copy(page = published.page + "?other"),
            published.copy(body = "<!-- cutmangax-version-code: 0 -->"),
            published.copy(body = "<!-- cutmangax-version-code: 2147483648 -->"),
            published.copy(body = published.body + "<!-- cutmangax-version-code: 17 -->"),
            published.copy(assets = emptyList()),
        ).forEach { item -> assertTrue(runCatching { item.parse() }.isFailure) }
    }

    @Test
    fun neverTrustsOtherRepositoriesPartialUploadsOrBadDigests() {
        val valid = asset("arm64-v8a")
        listOf(
            valid.copy(url = valid.url.replace("github.com", "github.com.invalid")),
            valid.copy(url = valid.url.replace("crowforkotlin", "fake")),
            valid.copy(url = valid.url.replace("https:", "http:")),
            valid.copy(url = valid.url.replace(tag, "v1.9.0")),
            valid.copy(url = valid.url + "#/"),
            valid.copy(state = "starter"),
            valid.copy(size = 0),
            valid.copy(digest = null),
            valid.copy(digest = "sha256:bad"),
            valid.copy(digest = hash),
            valid.copy(digest = "sha512:$hash"),
        ).forEach { bad ->
            assertTrue(runCatching { published.copy(assets = listOf(bad)).parse() }.isFailure)
            assertEquals(
                asset("universal").url,
                published
                    .copy(assets = listOf(bad, asset("universal")))
                    .parse()
                    .urls
                    .first()
                    .url,
            )
        }
    }

    private fun source(reply: (Request) -> Response.Builder): GitHubReleaseSource {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    assertNull(request.header("Authorization"))
                    assertNull(request.header("Cookie"))
                    reply(request)
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .message("test")
                        .build()
                }.build()
        return GitHubReleaseSource(client, listOf("arm64-v8a"))
    }

    private fun response(
        code: Int,
        text: String = "",
    ) = Response.Builder().code(code).body(text.toResponseBody())

    @Test
    fun onlySuccessfulResponsesCanSatisfyConditionalRequests() =
        runBlocking {
            var calls = 0
            val source =
                source { req ->
                    assertEquals(URL.LATEST_RELEASE, req.url.toString())
                    val etag = req.header("If-None-Match")
                    when (++calls) {
                        1 -> {
                            assertNull(etag)
                            response(200, baseJson.encodeToString(PublishedRelease.serializer(), published)).header("ETag", "W/\"1\"")
                        }
                        2 -> {
                            assertEquals("W/\"1\"", etag)
                            response(304).header("Cache-Control", "no-store")
                        }
                        else -> {
                            assertNull(etag)
                            response(304)
                        }
                    }
                }
            assertEquals(published.parse(), source.latest().getOrThrow())
            assertEquals(published.parse(), source.latest().getOrThrow())
            assertTrue(source.latest().isFailure)
        }

    @Test
    fun releaseWithNoNotesReadsTaggedBuildOverHttps() =
        runBlocking {
            val source =
                source { req ->
                    when (req.url.toString()) {
                        URL.LATEST_RELEASE ->
                            response(
                                200,
                                baseJson.encodeToString(PublishedRelease.serializer(), published.copy(body = null)),
                            )
                        URL.releaseConfig(
                            tag,
                        ),
                        -> response(200, "const val version_code_release = 16\nconst val version_name_release = \"1.10.0\"")
                        else -> error("unexpected origin")
                    }
                }
            assertEquals(16, source.latest().getOrThrow().versionCode)
        }

    @Test
    fun rateLimitPausesSubsequentPublicRequests() =
        runBlocking {
            val requests = mutableListOf<String>()
            val source =
                source {
                    requests.add(it.url.toString())
                    response(429).header("Retry-After", "60")
                }
            assertTrue(source.latest().isFailure)
            assertTrue(source.latest().isFailure)
            assertEquals(listOf(URL.LATEST_RELEASE, URL.LATEST_CHECKSUMS), requests)
        }

    @Test
    fun rateLimitedApiUsesOfficialTaggedChecksumsWithoutDownloadingAnApk() =
        runBlocking {
            var apiCalls = 0
            val tagged = URL.releaseAsset(tag, URL.RELEASE_CHECKSUMS)
            val link = "https://release-assets.githubusercontent.com/sums"
            val build = "const val version_code_release = 16\nconst val version_name_release = \"1.10.0\""
            val source =
                source { req ->
                    when (req.url.toString()) {
                        URL.LATEST_RELEASE -> {
                            apiCalls++
                            response(403).header("X-RateLimit-Remaining", "0")
                        }
                        URL.LATEST_CHECKSUMS -> response(302).header("Location", tagged)
                        tagged -> response(302).header("Location", link)
                        link -> response(200, "$hash  cutmangax-1.10.0-arm64-v8a.apk\n$hash *cutmangax-1.10.0-universal.apk\n")
                        URL.releaseConfig(tag) -> response(200, build)
                        else -> error("unexpected request")
                    }
                }
            val release = source.latest().getOrThrow()
            assertEquals(16, release.versionCode)
            assertEquals(published.parse().urls, release.urls)
            assertEquals(release, source.latest().getOrThrow())
            assertEquals(1, apiCalls)
        }

    @Test
    fun untrustedRedirectsNeverBecomeAnUpdateSource() =
        runBlocking {
            val tagged = URL.releaseAsset(tag, URL.RELEASE_CHECKSUMS)
            listOf(
                "https://release-assets.githubusercontent.com.evil.invalid/file",
                "http://release-assets.githubusercontent.com/file",
                "https://user@release-assets.githubusercontent.com/file",
                "https://release-assets.githubusercontent.com:8443/file",
            ).forEach { link ->
                val source =
                    source { req ->
                        when (req.url.toString()) {
                            URL.LATEST_RELEASE -> response(429)
                            URL.LATEST_CHECKSUMS -> response(302).header("Location", tagged)
                            tagged -> response(302).header("Location", link)
                            else -> error("unexpected request")
                        }
                    }
                assertTrue(source.latest().isFailure)
            }
        }

    @Test
    fun ignoresOversizedMalformedAndRedirectedMetadata() =
        runBlocking {
            assertTrue(source { response(200, " ".repeat(524289)) }.latest().isFailure)
            assertTrue(source { response(200, "{}") }.latest().isFailure)
            assertTrue(source { response(302).header("Location", "https://other.invalid") }.latest().isFailure)
        }
}
