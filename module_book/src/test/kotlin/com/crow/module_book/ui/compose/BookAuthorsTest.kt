package com.crow.module_book.ui.compose

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import com.crow.module_book.model.resp.comic_info.Author as ComicAuthor
import com.crow.module_book.model.resp.novel_info.Author as NovelAuthor

class BookAuthorsTest {
    @Test
    fun retainsDistinctIdsAndNamesWithoutIds() {
        assertEquals(
            listOf(BookAuthor("A", "one"), BookAuthor("A", "two"), BookAuthor("B", null)),
            normalizeBookAuthors(
                listOf(
                    BookAuthor(" A ", "one"),
                    BookAuthor("A", "one"),
                    BookAuthor("A", "two"),
                    BookAuthor("B", ""),
                    BookAuthor(" ", "id"),
                    BookAuthor("B", null),
                ),
            ),
        )
    }

    @Test
    fun detailAuthorsKeepTheServerIdentifier() {
        val comic = Json.decodeFromString(ComicAuthor.serializer(), """{"name":"A","path_word":"id/1"}""")
        val novel = Json.decodeFromString(NovelAuthor.serializer(), """{"name":"B"}""")
        assertEquals(BookAuthor("A", "id/1"), BookAuthor(comic.mName, comic.mPathWord))
        assertEquals(BookAuthor("B", null), BookAuthor(novel.mName, novel.mPathWord))
    }
}
