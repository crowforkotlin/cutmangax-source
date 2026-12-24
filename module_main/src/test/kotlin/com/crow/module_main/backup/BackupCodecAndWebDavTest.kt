package com.crow.module_main.backup

import org.junit.Assert.assertEquals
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
                    ),
                readerPrefs =
                    ReaderPrefsBackup(
                        novelFontSize = 22,
                        novelPaged = true,
                        novelDualColumn = false,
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
        assertEquals(
            null,
            BackupCodec
                .decode(legacy)
                .getOrThrow()
                .chapters
                .single()
                .pathWord,
        )
    }

    @Test
    fun `decode rejects unknown format or newer version`() {
        val wrongFormat = BackupCodec.decode("""{"format":"other","version":1}""")
        assertTrue(wrongFormat.isFailure)

        val newerVersion = BackupCodec.decode("""{"format":"cutmangax-backup","version":99}""")
        assertTrue(newerVersion.isFailure)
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
