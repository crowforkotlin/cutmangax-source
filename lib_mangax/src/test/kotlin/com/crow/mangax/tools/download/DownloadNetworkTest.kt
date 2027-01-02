package com.crow.mangax.tools.download

import com.crow.base.application.AppMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException

class DownloadNetworkTest {
    @get:Rule val temp = TemporaryFolder()

    @After fun reset() = DownloadQueue.resetForTest()

    private fun item(key: String) = DownloadQueueItem(key, DownloadKind.COMIC, "book", "Book", key, key, DownloadStatus.QUEUED)

    @Test fun lostDefaultWaitsOnResumeUntilWifiReturns() =
        runBlocking {
            val events =
                DefaultNetworkEvents<String, Boolean> { wireless ->
                    DownloadQueue.setNetworkWait(
                        when (wireless) {
                            null -> DownloadWait.OFFLINE
                            false -> DownloadWait.WIFI
                            true -> null
                        },
                    )
                }
            val calls = AtomicInteger()
            events.available("mobile")
            events.capabilities("mobile", false)
            DownloadQueue.enqueue(item("book")) {
                calls.incrementAndGet()
                null
            }
            DownloadQueue.pause("book")
            events.available("wifi")
            events.capabilities("wifi", true)
            events.lost("wifi")
            events.capabilities("wifi", true)
            DownloadQueue.resume("book")
            assertEquals(DownloadWait.OFFLINE, DownloadQueue.items.value["book"]?.waitFor)
            assertEquals(DownloadStatus.QUEUED, DownloadQueue.items.value["book"]?.status)

            events.available("mobile")
            events.capabilities("mobile", false)
            events.lost("wifi")
            events.capabilities("wifi", true)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value["book"]?.waitFor)
            assertEquals(0, calls.get())
            events.available("new-wifi")
            events.capabilities("new-wifi", true)
            withTimeout(5_000L) { DownloadQueue.items.first { it["book"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(1, calls.get())
        }

    @Test fun vpnRequiresAnInternetUpstreamAndKeepsTheWifiRestrictionDuringHandover() {
        val routes = DownloadRoutes<String>()

        fun waitForWifi() = routes.evaluate(internet = true, vpn = true, wireless = true, wifiOnly = true)

        assertEquals(DownloadWait.OFFLINE, waitForWifi())
        assertNull(routes.evaluate(internet = true, vpn = false, wireless = true, wifiOnly = true))
        routes.update("mobile", false)
        assertEquals(DownloadWait.WIFI, waitForWifi())
        routes.update("wifi", true)
        routes.update("mobile", null)
        assertNull(waitForWifi())
        assertEquals(DownloadWait.WIFI, routes.evaluate(internet = true, vpn = true, wireless = false, wifiOnly = true))
        assertEquals(DownloadWait.OFFLINE, routes.evaluate(internet = false, vpn = true, wireless = true, wifiOnly = false))
        routes.update("wifi", null)
        assertEquals(DownloadWait.OFFLINE, waitForWifi())
    }

    @Test fun onlyActualReconnectsAdvanceTheConnectionForShelfRetry() {
        val routes = DownloadRoutes<String>()

        fun update(wifiOnly: Boolean) = routes.evaluate(internet = true, vpn = true, wireless = false, wifiOnly = wifiOnly)

        update(false)
        assertNull(routes.activeConnection.value)
        routes.update("cell", false)
        assertEquals(DownloadWait.WIFI, update(true))
        assertEquals(1L, routes.activeConnection.value)
        assertNull(update(false))
        update(false)
        assertEquals(1L, routes.activeConnection.value)
        routes.update("cell", null)
        update(false)
        assertNull(routes.activeConnection.value)
        routes.update("new-cell", false)
        update(false)
        assertEquals(2L, routes.activeConnection.value)
    }

    @Test fun vpnStillAdvertisingInternetWaitsForMobileAndResumesTheSavedPrefixOnlyOnce() =
        runBlocking {
            val routes = DownloadRoutes<String>()

            fun mobile(available: Boolean) {
                routes.update("cell", if (available) false else null)
                DownloadQueue.setNetworkWait(routes.evaluate(internet = true, vpn = true, wireless = false, wifiOnly = false))
            }

            val interrupted = CompletableDeferred<Unit>()
            val attempts = AtomicInteger()
            mobile(true)
            DownloadQueue.enqueue(item("vpn")) { report ->
                if (attempts.incrementAndGet() == 1) {
                    report(1, 20, 0.05f)
                    interrupted.complete(Unit)
                    throw SSLHandshakeException("connection interrupted")
                } else {
                    report(20, 20, 1f)
                    null
                }
            }
            withTimeout(5_000L) { interrupted.await() }
            mobile(false)
            val waiting = DownloadQueue.items.value.getValue("vpn")
            assertEquals(DownloadStatus.QUEUED, waiting.status)
            assertEquals(DownloadWait.OFFLINE, waiting.waitFor)
            assertEquals(1, waiting.saved)
            assertNull(waiting.error)
            assertEquals(1, attempts.get())
            mobile(true)
            mobile(true)
            withTimeout(5_000L) { DownloadQueue.items.first { it["vpn"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(2, attempts.get())
            assertEquals(20, DownloadQueue.items.value["vpn"]?.saved)
        }

    @Test fun certificateFailureOnConnectedVpnIsNotSilentlyRetried() =
        runBlocking {
            val routes = DownloadRoutes<String>()
            routes.update("mobile", false)
            val wait = routes.evaluate(internet = true, vpn = true, wireless = false, wifiOnly = false)
            DownloadQueue.setNetworkWait(wait)
            val calls = AtomicInteger()
            DownloadQueue.enqueue(item("tls")) {
                calls.incrementAndGet()
                throw SSLHandshakeException("certificate rejected")
            }
            withTimeout(5_000L) { DownloadQueue.items.first { it["tls"]?.status == DownloadStatus.FAILED } }
            assertEquals(
                AppMessage.TLS(),
                DownloadQueue.items.value
                    .getValue("tls")
                    .error,
            )
            DownloadQueue.setNetworkWait(DownloadWait.OFFLINE)
            DownloadQueue.setNetworkWait(wait)
            assertEquals(
                DownloadStatus.FAILED,
                DownloadQueue.items.value
                    .getValue("tls")
                    .status,
            )
            assertEquals(1, calls.get())
        }

    @Test fun retryOfGenuineFailureWaitsOfflineWithoutCallingExecutorAgain() =
        runBlocking {
            val calls = AtomicInteger()
            DownloadQueue.enqueue(item("failed")) {
                if (calls.incrementAndGet() == 1) "server error" else null
            }
            withTimeout(5_000L) { DownloadQueue.items.first { it["failed"]?.status == DownloadStatus.FAILED } }
            assertEquals("server error", DownloadQueue.items.value["failed"]?.error)
            DownloadQueue.setNetworkWait(DownloadWait.OFFLINE)
            DownloadQueue.retry("failed")
            val waiting = DownloadQueue.items.value.getValue("failed")
            assertEquals(DownloadStatus.QUEUED, waiting.status)
            assertEquals(DownloadWait.OFFLINE, waiting.waitFor)
            assertNull(waiting.error)
            assertEquals(1, calls.get())
            DownloadQueue.setNetworkWait(null)
            withTimeout(5_000L) { DownloadQueue.items.first { it["failed"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(2, calls.get())
        }

    @Test fun networkLossAfterReadFailureKeepsThePrefixAndResumesOnce() =
        runBlocking {
            val returned = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            DownloadQueue.enqueue(item("partial")) { report ->
                if (calls.incrementAndGet() == 1) {
                    report(4, 16, 0.25f)
                    returned.complete(Unit)
                    "network unavailable"
                } else {
                    report(16, 16, 1f)
                    null
                }
            }
            withTimeout(5_000L) { returned.await() }
            // 模拟套接字先报错，过一小段时间才收到系统断网回调。
            delay(100)
            DownloadQueue.setNetworkWait(DownloadWait.OFFLINE)
            val waiting = DownloadQueue.items.value.getValue("partial")
            assertEquals(DownloadStatus.QUEUED, waiting.status)
            assertEquals(DownloadWait.OFFLINE, waiting.waitFor)
            assertEquals(4, waiting.saved)
            assertNull(waiting.error)
            DownloadQueue.setNetworkWait(null)
            withTimeout(5_000L) { DownloadQueue.items.first { it["partial"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(2, calls.get())
            assertEquals(16, DownloadQueue.items.value["partial"]?.saved)
        }

    @Test fun manualPauseSurvivesReconnectionAndOverrideIsPerTask() =
        runBlocking {
            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            val calls = AtomicInteger()
            for (key in listOf("paused", "once", "other")) {
                DownloadQueue.enqueue(item(key)) {
                    calls.incrementAndGet()
                    null
                }
            }
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value["other"]?.waitFor)
            DownloadQueue.pause("paused")
            DownloadQueue.allowMobileOnce("once")
            withTimeout(5_000L) { DownloadQueue.items.first { it["once"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(1, calls.get())
            DownloadQueue.setNetworkWait(null)
            withTimeout(5_000L) { DownloadQueue.items.first { it["other"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(2, calls.get())
            assertEquals(DownloadStatus.PAUSED, DownloadQueue.items.value["paused"]?.status)
        }

    @Test fun processRestartRechecksNetworkAndPreservesManualPause() =
        runBlocking {
            val store = FileDownloadQueueStore(temp.root.resolve("queue.json"))
            val waiting = item("waiting").copy(status = DownloadStatus.RUNNING)
            val paused = item("paused").copy(status = DownloadStatus.PAUSED)
            store.write(PersistedDownloadQueue(items = listOf(waiting, paused)))
            val calls = AtomicInteger()
            val factory: (DownloadQueueItem) -> DownloadExecutor = {
                { _ ->
                    calls.incrementAndGet()
                    null
                }
            }
            DownloadQueue.setNetworkWait(DownloadWait.OFFLINE)
            DownloadQueue.restore(store, executorFactory = factory)
            assertEquals(DownloadWait.OFFLINE, DownloadQueue.items.value["waiting"]?.waitFor)
            DownloadQueue.flushPersistenceForTest()
            DownloadQueue.resetForTest()

            DownloadQueue.setNetworkWait(DownloadWait.WIFI)
            DownloadQueue.restore(store, executorFactory = factory)
            assertEquals(DownloadWait.WIFI, DownloadQueue.items.value["waiting"]?.waitFor)
            assertEquals(0, calls.get())
            DownloadQueue.setNetworkWait(null)
            withTimeout(5_000L) { DownloadQueue.items.first { it["waiting"]?.status == DownloadStatus.COMPLETED } }
            DownloadQueue.flushPersistenceForTest()
            assertEquals(1, calls.get())
            assertEquals(
                DownloadStatus.PAUSED,
                store
                    .read()
                    ?.items
                    ?.single()
                    ?.status,
            )
        }

    @Test fun runningTaskWaitsAndResumesWithoutStaleCancellation() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            DownloadQueue.enqueue(item("a")) {
                if (calls.incrementAndGet() == 1) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                null
            }
            withTimeout(5_000L) { started.await() }
            DownloadQueue.setNetworkWait(DownloadWait.OFFLINE)
            DownloadQueue.allowMobileOnce("a")
            assertEquals(DownloadWait.OFFLINE, DownloadQueue.items.value["a"]?.waitFor)
            DownloadQueue.setNetworkWait(null)
            withTimeout(5_000L) { DownloadQueue.items.first { it["a"]?.status == DownloadStatus.COMPLETED } }
            assertEquals(2, calls.get())
        }

    @Test fun cleanupOnlyTouchesKnownExpiredTemporaryVolumes() {
        val cutoff = System.currentTimeMillis() - 10_000
        for (mode in listOf("legacy", "manual", "active", "transaction", "expired")) {
            val dir = temp.newFolder(mode)
            dir.resolve("volume.txt").writeText("text")
            dir.resolve("volume.json").writeText("{}")
            if (mode != "legacy") {
                val marker = dir.resolve("reading-cache.marker")
                marker.writeText("1")
                if (mode != "active") marker.setLastModified(cutoff - 50_000L)
            }
            if (mode == "manual") dir.resolve("downloaded.marker").writeText("1")
            if (mode == "transaction") dir.resolve("volume.transaction").writeText("1")
            assertEquals(mode, mode == "expired", NovelDownloadStore.pruneExpired(dir, cutoff))
            assertEquals(mode != "expired", dir.resolve("volume.txt").exists())
        }
    }

    @Test fun repairOnlyUsesTheMatchingManifestEntry() {
        val dir = temp.newFolder("book", "chapter")
        val page = dir.resolve("0000.jpg").apply { writeText("damaged") }
        val manifest = dir.resolve("pages.json")
        val row = """{"file":"0000.jpg","url":"https://example.invalid/page"}"""
        manifest.writeText("""{"total":1,"pages":[$row]}""")
        assertNotNull(ComicDownloadStore.repairSource(temp.root, page))
        assertNull(ComicDownloadStore.repairSource(dir, page))
        assertNull(ComicDownloadStore.repairSource(temp.root, manifest))
        manifest.writeText("""{"total":2,"pages":[$row,$row]}""")
        assertNull(ComicDownloadStore.repairSource(temp.root, page))
        assertFalse(page.length() == 0L)
    }

    @Test fun rootAliasStillRecognisesTheOriginalPages() =
        runBlocking {
            val root = temp.newFolder("alias").resolve("..")
            val chapter = temp.newFolder("series", "chapter")
            chapter.resolve("0000.jpg").writeText("image")
            chapter.resolve("pages.json").writeText(
                """{"total":1,"pages":[{"file":"0000.jpg","url":"https://example.invalid/0"}]}""",
            )
            val page = root.resolve("series/chapter/0000.jpg")
            assertEquals(0, ComicDownloadStore.inspect(root) { true }.damaged)
            assertEquals("https://example.invalid/0", ComicDownloadStore.repairSource(root, page))
            assertNull(ComicDownloadStore.repairSource(root, chapter.resolve("../chapter/0000.jpg")))
        }

    @Test fun inspectionReportsMissingAndCorruptPagesWithoutWriting() =
        runBlocking {
            val chapter = temp.newFolder("series", "chapter")
            val good = chapter.resolve("0000.jpg").apply { writeText("good") }
            val bad = chapter.resolve("0001.jpg").apply { writeText("bad") }
            val entries =
                (0..2).joinToString(",") { index ->
                    """{"file":"000$index.jpg","url":"https://example.invalid/$index.jpg"}"""
                }
            chapter.resolve("pages.json").writeText("""{"total":3,"pages":[$entries]}""")
            val report = ComicDownloadStore.inspect(temp.root) { it.readText() == "good" }
            assertEquals(3, report.pages)
            assertEquals(2, report.damaged)
            assertEquals(0, report.invalidManifests)
            assertEquals(2, report.repairable?.page)
            assertEquals("good", good.readText())
            assertEquals("bad", bad.readText())
            val missing = chapter.resolve("0002.jpg")
            assertFalse(missing.exists())
            assertEquals("https://example.invalid/2.jpg", ComicDownloadStore.repairSource(temp.root, missing))
            chapter.resolve("pages.json").writeText("""{"total":1,"pages":[$entries]}""")
            assertEquals(1, ComicDownloadStore.inspect(temp.root) { true }.invalidManifests)
            assertNull(ComicDownloadStore.repairSource(temp.root, missing))
            assertNull(ComicDownloadStore.repairSource(temp.root, bad))
        }
}
