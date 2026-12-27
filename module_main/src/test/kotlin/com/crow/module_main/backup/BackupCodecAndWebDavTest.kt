package com.crow.module_main.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
