package com.crow.module_main.ui.view

import com.crow.module_main.model.config.DownloadUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class UpdateDownloadTest {
    @get:Rule val folder = TemporaryFolder()
    private val url = "https://example.invalid/app.apk"
    private val data = ByteArray(100_000) { (it % 251).toByte() }
    private val requests = mutableListOf<Request>()

    private fun task(respond: (Request) -> Response): UpdateDownload {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    requests.add(chain.request())
                    respond(chain.request())
                }.build()
        return UpdateDownload(folder.root, client) { file, _ -> file.readBytes().contentEquals(data) }
    }

    private fun Request.reply(
        status: Int,
        bytes: ByteArray = data,
        range: String? = null,
    ): Response =
        Response
            .Builder()
            .request(this)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("test")
            .header("ETag", "\"v5\"")
            .apply { if (range != null) header("Content-Range", range) }
            .body(bytes.toResponseBody())
            .build()

    private fun partial(count: Int) {
        val task = task { it.reply(200) }
        runCatching { task.download(url, 5) { _, _ -> throw IOException() } }
        File(folder.root, "update.apk.part").writeBytes(data.copyOf(count))
        requests.clear()
    }

    @Test fun resumedTailShorterThanPrefix() {
        partial(60_000)
        val result = task { it.reply(206, data.copyOfRange(60_000, data.size), "bytes 60000-99999/100000") }.download(url, 5)
        assertEquals("bytes=60000-", requests.single().header("Range"))
        assertEquals("\"v5\"", requests.single().header("If-Range"))
        assertArrayEquals(data, result.readBytes())
    }

    @Test fun resumesMultipleValidatedRangesThroughTheSharedTransfer() {
        partial(30_000)
        val completed =
            task {
                when (it.header("Range")) {
                    "bytes=30000-" -> it.reply(206, data.copyOfRange(30_000, 60_000), "bytes 30000-59999/100000")
                    "bytes=60000-" -> it.reply(206, data.copyOfRange(60_000, data.size), "bytes 60000-99999/100000")
                    else -> error("unexpected request")
                }
            }.download(url, 5)
        assertEquals(2, requests.size)
        assertArrayEquals(data, completed.readBytes())
    }

    @Test fun lastModifiedCanReplaceAnUnavailableStrongTag() {
        val modified = "Wed, 21 Oct 2015 07:28:00 GMT"

        fun Response.dated() = newBuilder().removeHeader("ETag").header("Last-Modified", modified).build()

        val interrupted = task { it.reply(200).dated() }
        runCatching { interrupted.download(url, 5) { _, _ -> interrupted.cancel() } }
        val offset = File(folder.root, "update.apk.part").length().toInt()
        assertTrue(offset in 1 until data.size)
        val result =
            task {
                assertEquals(modified, it.header("If-Range"))
                assertEquals("bytes=$offset-", it.header("Range"))
                it.reply(206, data.copyOfRange(offset, data.size), "bytes $offset-99999/100000").dated()
            }.download(url, 5)
        assertArrayEquals(data, result.readBytes())
    }

    @Test fun fullResponseOverwritesPartial() {
        partial(30_000)
        assertArrayEquals(data, task { it.reply(200) }.download(url, 5).readBytes())
        assertEquals(1, requests.size)
    }

    @Test fun malformedOrRejectedRangeRetriesOnceWithoutRange() {
        for (code in listOf(206, 416)) {
            partial(30_000)
            val result =
                task {
                    if (it.header("Range") != null) it.reply(code, byteArrayOf(0), "bytes 2-2/3") else it.reply(200)
                }.download(url, 5)
            assertEquals(2, requests.size)
            assertNull(requests.last().header("Range"))
            assertArrayEquals(data, result.readBytes())
            result.delete()
        }
    }

    @Test fun changedResourceNeverMixesTwoVersionsOfSameLength() {
        partial(60_000)
        val result =
            task {
                if (it.header("Range") == null) {
                    it.reply(200)
                } else {
                    it
                        .reply(206, ByteArray(40_000), "bytes 60000-99999/100000")
                        .newBuilder()
                        .header("ETag", "\"different\"")
                        .build()
                }
            }.download(url, 5)
        assertEquals(2, requests.size)
        assertNull(requests.last().header("Range"))
        assertArrayEquals(data, result.readBytes())
    }

    @Test fun aDifferentUrlAlwaysRestartsAndVerifiedCacheNeedsNoRequest() {
        partial(30_000)
        val replacement = "$url?mirror=2"
        val result = task { it.reply(200) }.download(replacement, 5)
        assertNull(requests.single().header("Range"))
        val cached = task { error("already downloaded") }.download(replacement, 5)
        assertEquals(result, cached)
        assertEquals(1, requests.size)
        assertArrayEquals(data, result.readBytes())
    }

    @Test fun cancelLeavesAResumablePrefixButNeverPublishes() {
        val interrupted = task { it.reply(200) }
        val result = runCatching { interrupted.download(url, 5) { _, _ -> interrupted.cancel() } }
        assertTrue(result.exceptionOrNull() is IOException)
        assertFalse(File(folder.root, "cutmangax.apk").exists())
        val offset = File(folder.root, "update.apk.part").length().toInt()
        assertTrue(offset in 1 until data.size)
        val complete =
            task {
                assertEquals("bytes=$offset-", it.header("Range"))
                it.reply(206, data.copyOfRange(offset, data.size), "bytes $offset-99999/100000")
            }.download(url, 5)
        assertArrayEquals(data, complete.readBytes())
    }

    @Test fun errorsAndUnexpectedPackagesAreNeverPublished() {
        for (code in listOf(500, 404, 200)) {
            val result = runCatching { task { it.reply(code, "error".toByteArray()) }.download(url, 5) }
            assertFalse(result.isSuccess)
            assertFalse(File(folder.root, "cutmangax.apk").exists())
        }
    }

    @Test fun changeOfVersionDiscardsPartialAndBrokenMetadataIsTolerated() {
        partial(60_000)
        val target = task { it.reply(200) }.download(url, 6)
        assertNull(requests.single().header("Range"))
        target.delete()
        File(folder.root, "update.properties").writeText("broken")
        assertArrayEquals(data, task { it.reply(200) }.download(url, 6).readBytes())
        assertNull(requests.last().header("Range"))
    }

    private val digest = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    @Test
    fun digestIsCheckedForFreshAndCachedFilesIncludingReplacementAtSameUrl() {
        val completed = task { it.reply(200) }.download(url, 5, digest.uppercase())
        assertArrayEquals(data, completed.readBytes())
        assertEquals(completed, task { error("cached") }.download(url, 5, digest))
        val response = runCatching { task { it.reply(200) }.download(url, 5, "0".repeat(64)) }
        assertTrue(response.exceptionOrNull() is InvalidUpdatePackage)
        assertFalse(completed.exists())
        assertEquals(2, requests.size)
    }

    @Test
    fun validDigestNeverSubstitutesForTheInstalledPackageSignature() {
        val client = OkHttpClient.Builder().addInterceptor { chain -> chain.request().reply(200) }.build()
        val wrongSigner = UpdateDownload(folder.root, client) { _, _ -> false }
        val result = runCatching { wrongSigner.download(url, 5, digest) }
        assertTrue(result.exceptionOrNull() is InvalidUpdatePackage)
        assertFalse(File(folder.root, UPDATE_APK_NAME).exists())
    }

    @Test
    fun interruptedPrefixWithSameLengthAndValidatorIsRecheckedAgainstTheSignedDigest() {
        partial(30_000)
        File(folder.root, "update.apk.part").writeBytes(ByteArray(30_000))
        val result =
            task {
                if (it.header("Range") != null) {
                    it.reply(206, data.copyOfRange(30_000, data.size), "bytes 30000-99999/100000")
                } else {
                    it.reply(200)
                }
            }.download(url, 5, digest)
        assertEquals(listOf("bytes=30000-", null), requests.map { it.header("Range") })
        assertArrayEquals(data, result.readBytes())
    }

    @Test
    fun networkFailureAndProcessRestartResumeUsingTheSavedValidator() {
        val first = task { it.reply(200) }
        val failure =
            runCatching {
                first.download(url, 5, digest) { _, _ -> throw IOException("connection dropped") }
            }
        assertTrue(failure.exceptionOrNull() is IOException)
        val offset = File(folder.root, "update.apk.part").length().toInt()
        assertTrue(offset in 1 until data.size)
        val retry = task { it.reply(503, ByteArray(0)) }
        assertTrue(runCatching { retry.download(url, 5, digest) }.isFailure)
        assertEquals(offset.toLong(), File(folder.root, "update.apk.part").length())
        val restored =
            task {
                assertEquals("bytes=$offset-", it.header("Range"))
                assertEquals("\"v5\"", it.header("If-Range"))
                it.reply(206, data.copyOfRange(offset, data.size), "bytes $offset-99999/100000")
            }.download(url, 5, digest)
        assertArrayEquals(data, restored.readBytes())
    }

    @Test
    fun invalidDigestAndCleartextCannotReadTheCacheOrStartARequest() {
        val fresh = task { it.reply(200) }
        assertTrue(runCatching { fresh.download(url, 5, "123") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { fresh.download("http://example.com/file.apk", 5) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun rejectsADowngradedResponseAndUnsolicitedRangesBeforePublishing() {
        val downgraded =
            task {
                it
                    .reply(200)
                    .newBuilder()
                    .request(it.newBuilder().url("http://example.com/app.apk").build())
                    .build()
            }
        assertTrue(runCatching { downgraded.download(url, 5, digest) }.exceptionOrNull() is IOException)
        val unexpected = task { it.reply(206, data, "bytes 0-99999/100000") }
        assertTrue(runCatching { unexpected.download(url, 5, digest) }.exceptionOrNull() is IOException)
        assertFalse(File(folder.root, UPDATE_APK_NAME).exists())
    }

    @Test
    fun staleNotificationsAndOtherDownloadTargetsDoNotOwnThisUpdate() {
        val target = UpdateTarget(url, 5, digest)
        val node = DownloadUrl(url = url, online = true, sha256 = digest.uppercase())
        assertTrue(target.canStart(4, enabled = true))
        assertFalse(target.canStart(4, enabled = false))
        assertFalse(target.canStart(5, enabled = true))
        assertFalse(target.copy(version = Long.MAX_VALUE).canStart(4, enabled = true))
        assertFalse(target.copy(sha256 = "").canStart(4, enabled = true))
        assertFalse(target.copy(url = "http://example.com/app.apk").canStart(4, enabled = true))
        assertTrue(target.matches(5, node))
        assertFalse(target.matches(6, node))
        assertFalse(target.matches(5, node.copy(sha256 = null)))
        assertFalse(target.matches(5, node.copy(url = "$url?other")))
    }

    @Test
    fun progressDoesNotInventAnUnknownSizeAndUsesTheFullResumedLength() {
        val running = UpdateStatus(UpdateTarget(url, 5, null), UpdateStage.DOWNLOADING)
        assertNull(running.percent)
        assertNull(running.copy(total = 0, bytes = 129).percent)
        assertEquals(67, running.copy(total = 100_000, bytes = 67_001).percent)
        assertEquals(100, running.copy(total = 100_000, bytes = 100_001).percent)
    }
}
