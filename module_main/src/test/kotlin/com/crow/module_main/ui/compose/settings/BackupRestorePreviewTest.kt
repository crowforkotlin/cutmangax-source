package com.crow.module_main.ui.compose.settings

import com.crow.module_main.backup.BackupSnapshot
import com.crow.module_main.backup.ChapterProgressBackup
import com.crow.module_main.backup.ComicPageProgressBackup
import com.crow.module_main.backup.DownloadedBookBackup
import com.crow.module_main.backup.ImportedFontBackup
import com.crow.module_main.backup.NovelBackgroundBackup
import com.crow.module_main.backup.NovelPositionBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRestorePreviewTest {
    @Test
    fun previewLimitsSamplesAndKeepsPrivateFieldsOut() {
        val snapshot =
            BackupSnapshot(
                version = 2,
                chapters =
                    listOf(
                        chapter("可见书一", "可见章一"),
                        chapter("可见书二", "可见章二"),
                        chapter("可见书三", "可见章三"),
                        chapter("可见书四", "可见章四"),
                    ),
                comicPages =
                    listOf(
                        ComicPageProgressBackup(
                            "私有值甲",
                            "comic-1",
                            "chapter-1",
                            1,
                            2,
                            3,
                        ),
                    ),
                novelPositions =
                    listOf(
                        NovelPositionBackup(
                            "私有值甲",
                            "私有值乙",
                            "volume-1",
                            1,
                            2,
                            3,
                            4,
                            updatedAtMillis = 0L,
                        ),
                    ),
                downloadedBooks =
                    listOf(
                        DownloadedBookBackup(false, "book-1", "可见下载书一", "私有值乙", 1),
                        DownloadedBookBackup(true, "book-2", "可见下载书二", "私有值乙", 1),
                        DownloadedBookBackup(false, "book-3", "可见下载书三", "私有值乙", 1),
                        DownloadedBookBackup(true, "book-4", "可见下载书四", "私有值乙", 1),
                    ),
                importedFonts =
                    listOf(
                        font("可见字体一"),
                        font("可见字体二"),
                        font("可见字体三"),
                        font("可见字体四"),
                    ),
                novelBackground = NovelBackgroundBackup("私有值丙", "私有值丁"),
                omittedFonts = 2,
                omittedBackground = true,
            )
        val model =
            buildBackupRestorePreviewModel(
                snapshot = snapshot,
                restorePrefs = true,
                restoreHistory = false,
            )

        assertEquals(2, model.version)
        assertEquals(4, model.chapterCount)
        assertEquals(1, model.comicPageCount)
        assertEquals(1, model.novelPositionCount)
        assertEquals(4, model.downloadedBookCount)
        assertEquals(4, model.fontCount)
        assertTrue(model.backgroundPresent)
        assertEquals(2, model.omittedFontCount)
        assertTrue(model.omittedBackground)
        assertTrue(model.restorePrefs)
        assertFalse(model.restoreHistory)
        assertEquals(listOf("可见书一", "可见书二", "可见书三"), model.chapterSamples.map { it.bookName })
        assertEquals(
            listOf("可见下载书一", "可见下载书二", "可见下载书三"),
            model.downloadedBookSamples,
        )
        assertEquals(listOf("可见字体一", "可见字体二", "可见字体三"), model.fontSamples)

        val text = model.toString()
        assertFalse(text.contains("私有值甲"))
        assertFalse(text.contains("私有值乙"))
        assertFalse(text.contains("私有值丙"))
        assertFalse(text.contains("私有值丁"))
    }

    @Test
    fun previewHandlesMissingAssetsAndBlankNames() {
        val snapshot =
            BackupSnapshot(
                downloadedBooks = listOf(DownloadedBookBackup(true, "book-1", "  ", "", 0)),
                importedFonts = listOf(font("  ")),
            )
        val model =
            buildBackupRestorePreviewModel(
                snapshot = snapshot,
                restorePrefs = false,
                restoreHistory = true,
            )

        assertFalse(model.backgroundPresent)
        assertEquals(0, model.omittedFontCount)
        assertFalse(model.omittedBackground)
        assertFalse(model.restorePrefs)
        assertTrue(model.restoreHistory)
        assertEquals("未命名", previewDisplayName(model.downloadedBookSamples.single(), "未命名"))
        assertEquals("未命名", previewDisplayName(model.fontSamples.single(), "未命名"))
        assertEquals("书名", previewDisplayName(" 书名 ", "回退"))
    }

    private fun chapter(
        bookName: String,
        chapterName: String,
    ): ChapterProgressBackup =
        ChapterProgressBackup(
            "book-id",
            bookName,
            0,
            chapterName,
            "current-id",
            null,
            null,
            0L,
            "私有值甲",
            "私有值乙",
        )

    private fun font(name: String): ImportedFontBackup =
        ImportedFontBackup(
            "font-id",
            name,
            "私有值丙",
            1L,
            0L,
            "私有值丁",
        )
}
