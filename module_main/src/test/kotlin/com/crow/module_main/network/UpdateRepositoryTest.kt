package com.crow.module_main.network

import com.crow.base.tools.extensions.baseJson
import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.module_main.model.config.DownloadUrl
import com.crow.module_main.model.config.Release
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.model.config.shouldPromptUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class UpdateRepositoryTest {
    private val page = URL.releasePage("v1.1.0")
    private val direct = URL.releaseAsset("v1.1.0", "cutmangax-1.1.0-universal.apk")
    private val digest = "01".repeat(32)
    private val universal = DownloadUrl("universal", direct, true, digest)
    private val github =
        Release(
            versionCode = 5,
            versionName = "1.1.0",
            urls = listOf(universal, DownloadUrl("GitHub", page)),
        )
    private val signed =
        UpdateInfo(
            latest =
                github.copy(
                    title = "配置标题",
                    content = "更新说明",
                    urls = listOf(DownloadUrl("发布页", page), DownloadUrl("直链", "$direct#/", true)),
                ),
        )

    private fun choose(
        config: UpdateInfo? = signed,
        release: Release? = github,
        installed: Long = 4L,
    ) = resolveUpdate(
        installed,
        config?.let { Result.success(it) } ?: Result.failure(IOException()),
        release?.let { Result.success(it) } ?: Result.failure(IOException()),
    )

    @Test
    fun eitherSourceCanAnnounceAReleaseAndBothUnavailableIsAnError() {
        val publicOnly = choose(config = null).getOrThrow()
        assertTrue(publicOnly.partial)
        assertFalse(publicOnly.info.force)
        assertEquals(0, publicOnly.info.forceVersionCode)
        assertEquals(github, publicOnly.info.latest)
        assertEquals(UpdateCheck(signed, partial = true, hasUpdate = true), choose(release = null).getOrThrow())
        assertFalse(choose(installed = 5).getOrThrow().hasUpdate)
        assertFalse(choose(installed = 6).getOrThrow().hasUpdate)
        assertTrue(choose(null, null).isFailure)
        assertTrue(choose(UpdateInfo(), null).isFailure)
        assertFalse(choose(UpdateInfo(force = true)).getOrThrow().info.force)
    }

    @Test
    fun signedVersionWithoutChannelsRemainsVisibleButCannotOpenAnAutomaticPrompt() {
        val publishing = signed.copy(force = true, latest = signed.latest.copy(versionCode = 6, urls = emptyList()))
        for (release in listOf(null, github)) {
            val result = choose(publishing, release, installed = 5).getOrThrow()
            assertEquals(publishing, result.info)
            assertTrue(result.partial)
            assertFalse(result.hasUpdate)
        }
        val current = choose(publishing, null, installed = 6).getOrThrow()
        assertFalse(current.hasUpdate)
        assertTrue(current.partial)
    }

    @Test
    fun unusableSignedChannelsCannotBlockOrForceAnAvailablePublicUpgrade() {
        val invalid = DownloadUrl("bad", "file:///invalid.apk", true)
        val publishing = signed.copy(force = true, latest = signed.latest.copy(versionCode = 6, urls = listOf(invalid)))
        val result = choose(publishing, installed = 4).getOrThrow()
        assertTrue(result.hasUpdate)
        assertTrue(result.partial)
        assertEquals(UpdateInfo(latest = github), result.info)
        assertTrue(
            choose(publishing, null)
                .getOrThrow()
                .info.latest.urls
                .isEmpty(),
        )
    }

    @Test
    fun identicalVersionRetainsSignedCopyAndEnrichesLegacyDirectLinkWithoutDuplicatingIt() {
        val result = choose(signed.copy(forceVersionCode = 5)).getOrThrow()
        assertFalse(result.partial)
        val info = result.info
        assertEquals(5, info.forceVersionCode)
        assertEquals(signed.latest.content, info.latest.content)
        assertEquals(signed.latest.title, info.latest.title)
        assertEquals(2, info.latest.urls.size)
        assertEquals(DownloadUrl("直链", "$direct#/", true, digest), info.latest.urls.first())
        assertEquals(DownloadUrl("发布页", page), info.latest.urls.last())
    }

    @Test
    fun signedDigestAndBrowserOnlyPolicyCannotBeOverwritten() {
        val pinned = universal.copy(sha256 = "ab".repeat(32), online = false)
        val source = signed.copy(latest = signed.latest.copy(urls = listOf(pinned)))
        assertEquals(
            pinned,
            choose(source)
                .getOrThrow()
                .info.latest.urls
                .first(),
        )
        assertEquals(signed, choose(release = github.copy(versionName = "1.1.1")).getOrThrow().info)
    }

    @Test
    fun sameFileCanKeepAnExplicitBrowserChoiceAndASignedDigest() {
        val pin = "ba".repeat(32)
        val online = DownloadUrl("在线", "$direct#/", true, pin)
        val browser = DownloadUrl("浏览器", direct, false)
        val config = signed.copy(latest = signed.latest.copy(versionName = "", urls = listOf(online, browser)))
        val release = choose(config).getOrThrow().info.latest
        assertEquals("1.1.0", release.versionName)
        assertEquals(online, release.urls.first())
        assertTrue(browser in release.urls)
        assertEquals(1, release.urls.count { it.online })
    }

    @Test
    fun higherCodeWinsButOnlyTheSignedTargetCanBeRequired() {
        val newer = github.copy(versionCode = 6, versionName = "1.2.0")
        assertEquals(newer, choose(release = newer).getOrThrow().info.latest)
        assertEquals(signed, choose(release = github.copy(versionCode = 4)).getOrThrow().info)
        listOf(signed.copy(force = true), signed.copy(forceVersionCode = 5)).forEach { required ->
            assertEquals(required, choose(required, newer, installed = 4).getOrThrow().info)
            assertEquals(UpdateInfo(latest = newer), choose(required, newer, installed = 5).getOrThrow().info)
        }
    }

    @Test
    fun cancellationIsNeverReportedAsAnUnavailableSource() {
        val failure = CancellationException("stopped")
        val result = runCatching { resolveUpdate(4, Result.failure(failure), Result.success(github)) }
        assertEquals(failure, result.exceptionOrNull())
    }

    @Test
    fun overlappingChecksUseOneRequestPerEndpointAndAnInvalidSignatureCannotEnableForce() =
        runBlocking {
            val calls = AtomicInteger()
            val opens = AtomicInteger()
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor { chain ->
                        val request = chain.request()
                        calls.incrementAndGet()
                        val text =
                            when (request.url.toString()) {
                                URL.LATEST_RELEASE ->
                                    """{"tag_name":"v1.1.0","html_url":"$page","draft":false,"prerelease":false,
                                    "published_at":"2027-01-02","body":"<!-- cutmangax-version-code: 5 -->",
                                    "assets":[{"name":"cutmangax-1.1.0-universal.apk","browser_download_url":"$direct",
                                    "size":100,"state":"uploaded","digest":"sha256:$digest"}]}"""
                                "https://test.invalid/update.json.sig" -> "00".repeat(64)
                                "https://test.invalid/update.json" -> "sealed"
                                else -> error("unexpected request")
                            }
                        Response
                            .Builder()
                            .request(request)
                            .code(200)
                            .protocol(Protocol.HTTP_1_1)
                            .message("ok")
                            .body(text.toResponseBody())
                            .build()
                    }.build()
            var verified = false
            val config =
                ConfigRepository(
                    client,
                    baseJson,
                    listOf("https://test.invalid/"),
                    ConfigRepository.Verifier { _, _, _ -> verified },
                    ConfigRepository.Opener { _, _ ->
                        opens.incrementAndGet()
                        baseJson.encodeToString(UpdateInfo.serializer(), signed.copy(force = true)).encodeToByteArray()
                    },
                )
            val repo = UpdateRepository(config, GitHubReleaseSource(client, listOf("arm64-v8a")), 4)
            val results = List(3) { async { repo.check().getOrThrow() } }.awaitAll()
            assertEquals(3, calls.get())
            assertEquals(0, opens.get())
            assertTrue(results.all { it.partial && !it.info.force })
            val latest = results.first().info.latest
            assertEquals(digest, latest.urls.first().sha256)
            assertTrue(shouldPromptUpdate(4, latest.versionCode, false, 0))
            assertFalse(shouldPromptUpdate(5, latest.versionCode, false, 0))
            verified = true
            val result = repo.check().getOrThrow()
            assertTrue(result.info.force)
            assertFalse(result.partial)
            assertEquals(1, opens.get())
            assertEquals(6, calls.get())
            assertNull(
                result.info.latest.urls
                    .last()
                    .sha256,
            )
        }
}
