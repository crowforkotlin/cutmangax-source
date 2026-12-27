package com.crow.module_main.ui.view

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
}
