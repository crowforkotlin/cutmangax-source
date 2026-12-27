package com.crow.module_book.ui.compose

import com.crow.module_book.model.resp.novel_chapter.NovelChapterResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovelVolumeSelectionTest {
    @Test fun lastGroupContainsOnlyRealVolumesAndRefreshClampsOldTab() {
        val volumes = (1..101).map { NovelChapterResult(id = it.toString()) }
        val directory = NovelVolumeDirectory(volumes)
        assertEquals(listOf("1-100", "101-101"), directory.labels)
        assertEquals(volumes.take(100), directory.entries(0))
        assertEquals(listOf(volumes.last()), directory.entries(1))
        val shorter = NovelVolumeDirectory(volumes.take(100))
        assertEquals(emptyList<String>(), shorter.labels)
        assertEquals(0, shorter.selectedIndex(1))
        assertEquals(100, shorter.entries(1).size)
        assertEquals(emptyList<NovelChapterResult>(), NovelVolumeDirectory(emptyList()).entries(2))
    }

    @Test fun resumeUsesIdAndNeverGuessesBetweenDuplicateTitles() {
        val volumes =
            listOf(
                NovelChapterResult(id = "a", name = "卷一"),
                NovelChapterResult(id = "b", name = "番外"),
                NovelChapterResult(id = "c", name = "番外"),
            )
        assertEquals("a", resolveNovelVolume(volumes, null, null)?.id)
        assertEquals("c", resolveNovelVolume(volumes, "c", "旧标题")?.id)
        assertEquals("a", resolveNovelVolume(volumes, null, "卷一")?.id)
        assertNull(resolveNovelVolume(volumes, null, "番外"))
        assertNull(resolveNovelVolume(volumes, "removed", "卷一"))
        assertNull(resolveNovelVolume(emptyList(), null, null))
    }
}
