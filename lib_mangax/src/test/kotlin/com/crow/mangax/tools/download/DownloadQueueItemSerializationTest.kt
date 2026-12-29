package com.crow.mangax.tools.download

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DownloadQueueItemSerializationTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private fun sampleItem(): DownloadQueueItem =
        DownloadQueueItem(
            key = "comic:book:chapter",
            kind = DownloadKind.COMIC,
            bookKey = "book",
            bookName = "漫画",
            itemId = "chapter",
            itemName = "第1话",
            status = DownloadStatus.RUNNING,
            saved = 2,
            total = 5,
            fraction = 0.4f,
            averageBytesPerSecond = 2_048L,
            estimatedRemainingSeconds = 30L,
        )

    @Test
    fun transientRateFieldsAreNotPersistedAndRestoreAsNull() {
        val encoded = json.encodeToString(sampleItem())
        assertFalse(encoded.contains("averageBytesPerSecond"))
        assertFalse(encoded.contains("estimatedRemainingSeconds"))
        assertFalse(encoded.contains("waitFor"))

        val decoded = json.decodeFromString(DownloadQueueItem.serializer(), encoded)
        assertNull(decoded.averageBytesPerSecond)
        assertNull(decoded.estimatedRemainingSeconds)
        assertEquals(2, decoded.saved)
        assertEquals(5, decoded.total)
        assertEquals(DownloadStatus.RUNNING, decoded.status)
    }

    @Test
    fun fileStoreRoundTripDropsTransientRateFields() {
        val dir = File(System.getProperty("java.io.tmpdir"), "mangax-queue-test-${System.nanoTime()}")
        assertTrue(dir.mkdirs())
        try {
            val file = File(dir, "queue.json")
            val store = FileDownloadQueueStore(file)
            store.write(PersistedDownloadQueue(items = listOf(sampleItem())))
            val raw = file.readText()
            assertFalse(raw.contains("averageBytesPerSecond"))
            assertFalse(raw.contains("estimatedRemainingSeconds"))

            val restored = requireNotNull(store.read())
            assertEquals(1, restored.items.size)
            assertNull(restored.items.single().averageBytesPerSecond)
            assertNull(restored.items.single().estimatedRemainingSeconds)
        } finally {
            dir.deleteRecursively()
        }
    }
}
