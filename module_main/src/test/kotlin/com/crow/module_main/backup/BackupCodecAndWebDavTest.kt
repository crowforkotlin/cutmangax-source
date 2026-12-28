package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupCodecAndWebDavTest {
    @Test
    fun malformedBackupDoesNotExposeSourceText() {
        val failure = checkNotNull(BackupCodec.decode("invalid-private-content").exceptionOrNull())
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure.message.orEmpty().isNotBlank())
        assertTrue("private-content" !in failure.message.orEmpty())
    }

    @Test
    fun `encode and decode preserves snapshot fields`() {
        val original =
            BackupSnapshot(
                exportedAtMillis = 1_700_000_000_000L,
                appPrefs =
                    AppPrefsBackup(
                        theme = 2,
                        themeSeed = 0xFF123456.toInt(),
                        customSeed = 0xFF654321.toInt(),
                        gridColumns = 3,
                        chineseConvert = false,
                        comicChapterReverse = true,
                    ),
                readerPrefs =
                    ReaderPrefsBackup(
                        novelFontSize = 22,
                        novelPaged = true,
                        novelDualColumn = false,
                        novelTapZones = "panamanap",
                        novelReverseTap = true,
                    ),
                chapters =
                    listOf(
                        ChapterProgressBackup(
                            bookUuid = "u-1",
                            pathWord = "comic-one",
                            bookName = "测试漫画",
                            chapterType = 1,
                            chapterName = "第1话",
                            chapterCurrentUuid = "c-1",
                            updatedAtMillis = 1_700_000_123_000L,
                        ),
                    ),
                comicPages =
                    listOf(
                        ComicPageProgressBackup(
                            account = "",
                            comicUuid = "u-1",
                            chapterUuid = "c-1",
                            chapterId = 1,
                            chapterPagePosition = 7,
                            chapterPagePositionOffset = 0,
                            updatedAtMillis = 1_700_000_123_000L,
                            createdAtMillis = 1_700_000_000_000L,
                        ),
                    ),
                novelPositions = listOf(NovelPositionBackup("reader", "novel", "vol", 2, 5, 0, 1, 11, 222, 456L)),
                downloadedBooks =
                    listOf(
                        DownloadedBookBackup(
                            isNovel = true,
                            id = "demo-novel",
                            name = "测试轻小说",
                            pathword = "demo-novel",
                            count = 2,
                        ),
                    ),
                importedFonts =
                    listOf(
                        ImportedFontBackup(
                            id = "custom-abc",
                            name = "测试字体",
                            fileName = "demo.ttf",
                            size = 3,
                            importedAt = 1_700_000_000_000L,
                            dataBase64 = "AQID",
                        ),
                    ),
                novelBackground = NovelBackgroundBackup(fileName = "bg", dataBase64 = "BAUG"),
                omittedFonts = 1,
                omittedBackground = true,
            )

        val decoded = BackupCodec.decode(BackupCodec.encode(original)).getOrThrow()
        assertEquals(original, decoded)
    }

    @Test fun oldChapterWithoutPathRemainsReadable() {
        val legacy =
            """
            {"format":"cutmangax-backup","version":1,"chapters":[
                {"bookUuid":"u-1","bookName":"Book","chapterType":1,
                 "chapterName":"One","chapterCurrentUuid":"c-1"}
            ]}
            """.trimIndent()
        val chapter =
            BackupCodec
                .decode(legacy)
                .getOrThrow()
                .chapters
                .single()
        assertEquals(null, chapter.pathWord)
        assertEquals(0L, chapter.updatedAtMillis)
    }

    @Test fun duplicateHistoryKeepsTheMostRecentRecordPerAccount() {
        val latest = ChapterProgressBackup("id", "book", 1, "vol2", "v2", updatedAtMillis = 40, account = "A")
        val older = latest.copy(chapterCurrentUuid = "v1", updatedAtMillis = 20)
        val other = older.copy(account = "B")
        val records = listOf(latest, other, older, latest.copy(updatedAtMillis = -1))
        val merged = records.newestByKey({ Triple(it.account, it.chapterType, it.bookUuid) }, ChapterProgressBackup::updatedAtMillis)
        assertEquals(listOf(latest, other), merged.toList())
    }

    @Test
    fun `decode rejects unknown format or newer version`() {
        val wrongFormat = BackupCodec.decode("""{"format":"other","version":1}""")
        assertTrue(wrongFormat.isFailure)

        val newerVersion = BackupCodec.decode("""{"format":"cutmangax-backup","version":99}""")
        assertTrue(newerVersion.isFailure)
    }

    @Test
    fun `version 1 backup leaves v2 fields at defaults`() {
        val decoded = BackupCodec.decode("""{"format":"cutmangax-backup","version":1,"appPrefs":{"theme":2}}""").getOrThrow()
        assertEquals(2, decoded.appPrefs.theme)
        assertEquals(null, decoded.appPrefs.comicChapterReverse)
        assertTrue(decoded.importedFonts.isEmpty())
        assertEquals(null, decoded.novelBackground)
    }

    @Test
    fun `backup assets base64 roundtrip and reject malformed input`() {
        val bytes = ByteArray(256) { it.toByte() }
        assertEquals(bytes.toList(), BackupAssets.decode(BackupAssets.encode(bytes))?.toList())
        assertEquals(null, BackupAssets.decode("not base64!!"))
        assertEquals(null, BackupAssets.decode(""))
    }

    @Test
    fun `backup assets decode rejects oversized input before decoding`() {
        val bytes = ByteArray(3) { it.toByte() }
        val encoded = BackupAssets.encode(bytes)
        assertEquals(bytes.toList(), BackupAssets.decode(encoded, maxBytes = 3L)?.toList())
        assertEquals(null, BackupAssets.decode(encoded, maxBytes = 2L))
        assertEquals(null, BackupAssets.decode("AQ==", maxBytes = 0L))
        assertEquals(null, BackupAssets.decode("A".repeat(100), maxBytes = 8L))
        assertEquals(null, BackupAssets.decode("not base64!!", maxBytes = 100L))
    }

    @Test
    fun `decode rejects missing markers empty header and invalid shapes`() {
        val invalidInputs =
            listOf(
                "{}",
                "[]",
                """{"version":2,"appPrefs":{}}""",
                """{"format":"cutmangax-backup","appPrefs":{}}""",
                """{"format":"cutmangax-backup","version":2}""",
                """{"format":"cutmangax-backup","version":2,"exportedAtMillis":1}""",
                """{"format":"cutmangax-backup","version":2,"additiveOnly":"x"}""",
                """{"format":123,"version":2,"appPrefs":{}}""",
                """{"format":"cutmangax-backup","version":"2","appPrefs":{}}""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":[]}""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":null}""",
                """{"format":"cutmangax-backup","version":2,"chapters":"bad"}""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":{}""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":{},"appPrefs":{}}""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":{}} trailing""",
                """{"format":"cutmangax-backup","version":2,"appPrefs":{},}""",
            )
        invalidInputs.forEach { raw ->
            val failure = checkNotNull(BackupCodec.decode(raw).exceptionOrNull()) { raw }
            assertTrue(raw, failure is IllegalArgumentException)
            assertTrue(raw, failure.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun `validation errors do not expose raw backup values`() {
        val wrongFormat = """{"format":"private-format-token","version":2,"appPrefs":{}}"""
        val formatFailure = checkNotNull(BackupCodec.decode(wrongFormat).exceptionOrNull())
        assertTrue("private-format-token" !in formatFailure.message.orEmpty())

        val wrongVersion = """{"format":"cutmangax-backup","version":987654321,"appPrefs":{}}"""
        val versionFailure = checkNotNull(BackupCodec.decode(wrongVersion).exceptionOrNull())
        assertTrue("987654321" !in versionFailure.message.orEmpty())
    }

    @Test
    fun `genuine v1 and v2 partial backups and additive fields remain readable`() {
        val v1 =
            """
            {"format":"cutmangax-backup","version":1,"exportedAtMillis":123,
             "appPrefs":{"theme":3,"legacyOnly":true},
             "readerPrefs":{"novelFontSize":20},
             "chapters":[],"comicPages":[],"novelPositions":[],"downloadedBooks":[],
             "futureTopLevel":{"enabled":true}}
            """.trimIndent()
        val decodedV1 = BackupCodec.decode(v1).getOrThrow()
        assertEquals(3, decodedV1.appPrefs.theme)
        assertEquals(20, decodedV1.readerPrefs.novelFontSize)
        assertEquals(null, decodedV1.appPrefs.comicChapterReverse)
        assertTrue(decodedV1.importedFonts.isEmpty())
        assertEquals(null, decodedV1.novelBackground)

        val v2Partial =
            """
            {"format":"cutmangax-backup","version":2,
             "importedFonts":[{"id":"f1","fileName":"a.ttf","dataBase64":"AQID"}],
             "novelBackground":{"fileName":"bg","dataBase64":"BAUG"},
             "additiveField":[1,2,{"nested":true}]}
            """.trimIndent()
        val decodedV2 = BackupCodec.decode(v2Partial).getOrThrow()
        assertEquals("f1", decodedV2.importedFonts.single().id)
        assertEquals("BAUG", decodedV2.novelBackground?.dataBase64)
        assertEquals(BackupSnapshot.FORMAT, decodedV2.format)
        assertEquals(2, decodedV2.version)
    }

    @Test
    fun `legacy chapters only snapshot does not mark preference sections present`() {
        val legacy =
            """
            {"format":"cutmangax-backup","version":1,"chapters":[
                {"bookUuid":"u-1","bookName":"Book","chapterType":1,
                 "chapterName":"One","chapterCurrentUuid":"c-1"}
            ]}
            """.trimIndent()
        val decoded = BackupCodec.decode(legacy).getOrThrow()
        assertFalse(decoded.hasAppPrefs)
        assertFalse(decoded.hasReaderPrefs)
        assertEquals(1, decoded.chapters.size)
    }

    @Test
    fun `preference only sections mark only meaningful sections present`() {
        val appOnly =
            BackupCodec
                .decode("""{"format":"cutmangax-backup","version":2,"appPrefs":{"theme":4}}""")
                .getOrThrow()
        assertTrue(appOnly.hasAppPrefs)
        assertFalse(appOnly.hasReaderPrefs)

        val readerOnly =
            BackupCodec
                .decode("""{"format":"cutmangax-backup","version":2,"readerPrefs":{"novelFontSize":24}}""")
                .getOrThrow()
        assertFalse(readerOnly.hasAppPrefs)
        assertTrue(readerOnly.hasReaderPrefs)
        assertEquals(24, readerOnly.readerPrefs.novelFontSize)

        val emptyAppWithReader =
            BackupCodec
                .decode(
                    """{"format":"cutmangax-backup","version":2,"appPrefs":{},"readerPrefs":{"novelFontSize":20}}""",
                ).getOrThrow()
        assertFalse(emptyAppWithReader.hasAppPrefs)
        assertTrue(emptyAppWithReader.hasReaderPrefs)
    }

    @Test
    fun `empty preference objects and non restorable fields alone are rejected`() {
        val invalidInputs =
            listOf(
                """{"format":"cutmangax-backup","version":2,"appPrefs":{}}""",
                """{"format":"cutmangax-backup","version":2,"readerPrefs":{}}""",
                """{"format":"cutmangax-backup","version":2,"novelBackground":null}""",
                """{"format":"cutmangax-backup","version":2,"omittedFonts":2}""",
                """{"format":"cutmangax-backup","version":2,"omittedBackground":true}""",
                """{"format":"cutmangax-backup","version":2,"chapters":[],"importedFonts":[],"omittedFonts":1}""",
            )
        invalidInputs.forEach { raw ->
            val failure = checkNotNull(BackupCodec.decode(raw).exceptionOrNull()) { raw }
            assertTrue(raw, failure is IllegalArgumentException)
        }
    }

    @Test
    fun `encode keeps explicit format version and default fields`() {
        val encoded = BackupCodec.encode(BackupSnapshot(exportedAtMillis = 1L))
        assertTrue(encoded.contains("\"format\""))
        assertTrue(encoded.contains("\"version\""))
        assertTrue(encoded.contains("\"appPrefs\""))
        assertEquals(1L, BackupCodec.decode(encoded).getOrThrow().exportedAtMillis)
    }

    @Test
    fun `codec enforces utf8 byte limit on encode and decode`() {
        val snapshot =
            BackupSnapshot(exportedAtMillis = 1L).copy(
                downloadedBooks = listOf(DownloadedBookBackup(true, "id", "中文名称")),
            )
        val encoded = BackupCodec.encode(snapshot)
        val byteLength = encoded.toByteArray(Charsets.UTF_8).size.toLong()
        assertTrue(byteLength > encoded.length.toLong())
        val decoded =
            BackupCodec.decode(encoded, maxBytes = byteLength).getOrThrow()
        assertEquals("中文名称", decoded.downloadedBooks.single().name)
        assertTrue(BackupCodec.decode(encoded, maxBytes = byteLength - 1L).exceptionOrNull() is BackupTooLargeException)
        val encodeFailure =
            runCatching { BackupCodec.encode(snapshot, maxBytes = byteLength - 1L) }.exceptionOrNull()
        assertTrue(encodeFailure is BackupTooLargeException)
    }

    @Test
    fun `read text enforces byte limit regardless of declared length`() {
        val text = """{"format":"cutmangax-backup","version":2,"appPrefs":{}}"""
        val bytes = text.toByteArray(Charsets.UTF_8)
        assertEquals(text, BackupCodec.readText(ByteArrayInputStream(bytes)))
        assertEquals(text, BackupCodec.readText(ByteArrayInputStream(bytes), declaredLength = bytes.size.toLong()))
        assertEquals(text, BackupCodec.readText(ByteArrayInputStream(bytes), declaredLength = 0L))
        assertEquals(text, BackupCodec.readText(ByteArrayInputStream(bytes), maxBytes = bytes.size.toLong()))

        val unknownLengthFailure =
            runCatching {
                BackupCodec.readText(ByteArrayInputStream(bytes), maxBytes = bytes.size.toLong() - 1L)
            }.exceptionOrNull()
        assertTrue(unknownLengthFailure is BackupTooLargeException)

        val falseLengthFailure =
            runCatching {
                BackupCodec.readText(
                    ByteArrayInputStream(bytes),
                    declaredLength = 1L,
                    maxBytes = bytes.size.toLong() - 1L,
                )
            }.exceptionOrNull()
        assertTrue(falseLengthFailure is BackupTooLargeException)

        val declaredFailure =
            runCatching {
                BackupCodec.readText(
                    ByteArrayInputStream(bytes),
                    declaredLength = bytes.size.toLong() + 1L,
                    maxBytes = bytes.size.toLong(),
                )
            }.exceptionOrNull()
        assertTrue(declaredFailure is BackupTooLargeException)

        val large = ByteArray(9000) { 'a'.code.toByte() }
        val chunkFailure =
            runCatching {
                BackupCodec.readText(ByteArrayInputStream(large), maxBytes = 8192L)
            }.exceptionOrNull()
        assertTrue(chunkFailure is BackupTooLargeException)
    }

    @Test
    fun `read text rejects malformed utf8`() {
        val valid = "备份"
        assertEquals(valid, BackupCodec.readText(ByteArrayInputStream(valid.toByteArray(Charsets.UTF_8))))
        val invalidInputs =
            listOf(
                byteArrayOf(0xC3.toByte()),
                byteArrayOf(0x80.toByte()),
                byteArrayOf(0xE4.toByte(), 0xB8.toByte()),
                byteArrayOf(0xC0.toByte(), 0xAF.toByte()),
            )
        invalidInputs.forEach { bytes ->
            val failure = runCatching { BackupCodec.readText(ByteArrayInputStream(bytes)) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
        }
    }

    @Test
    fun `font backup targets reject path traversal`() {
        assertTrue(backupFontTargetIsSafe("custom-abc123", "font.ttf"))
        assertFalse(backupFontTargetIsSafe("builtin", "font.ttf"))
        assertFalse(backupFontTargetIsSafe("custom-abc", "../evil.ttf"))
        assertFalse(backupFontTargetIsSafe("custom-abc", "sub/evil.ttf"))
        assertFalse(backupFontTargetIsSafe("custom-abc", "sub\\evil.ttf"))
        assertFalse(backupFontTargetIsSafe("custom-abc", ".."))
        assertFalse(backupFontTargetIsSafe("custom-../x", "font.ttf"))
        assertFalse(backupFontTargetIsSafe("custom-abc", ""))
    }

    @Test
    fun `webdav url normalization and path validation`() {
        assertEquals(
            "https://dav.example.com/dav/app/",
            WebDavClient.normalizeDirectoryUrl(" https://dav.example.com/dav/app ").getOrThrow(),
        )
        assertEquals(
            "https://dav.example.com/dav/app/cutmangax-backup.json",
            WebDavClient.resolveFileUrl("https://dav.example.com/dav/app/", "").getOrThrow(),
        )
        assertTrue(WebDavClient.normalizeDirectoryUrl("http://dav.example.com/").isFailure)
        assertTrue(WebDavClient.normalizeDirectoryUrl("ftp://dav.example.com/").isFailure)
        assertTrue(WebDavClient.resolveFileUrl("https://dav.example.com/dav/", "../secret.json").isFailure)
        assertTrue(WebDavClient.resolveFileUrl("https://dav.example.com/dav/", "sub/a.json").isFailure)
    }
}
