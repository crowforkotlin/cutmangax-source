package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BookshelfAnnotationsTest {
    @Test
    fun normalizesTagsAndDeletesEmptyRecords() {
        val value = annotationEdit("  private  ", listOf(" Sci   Fi ", "sci fi", " ", "e\u0301", "é"))
        assertEquals(BookshelfAnnotation("private", listOf("Sci Fi", "é")), value)
        val records = emptyMap<String, BookshelfAnnotation>().withAnnotation("comic:uuid:book", value)
        assertTrue(records.withAnnotation("comic:uuid:book", annotationEdit("  ", emptyList())).isEmpty())
    }

    @Test
    fun rejectsOversizedInputAndBlankKeys() {
        expectInvalid { annotationEdit("x".repeat(ANNOTATION_NOTE_LIMIT + 1), emptyList()) }
        expectInvalid { annotationEdit("", listOf("x".repeat(ANNOTATION_TAG_LIMIT + 1))) }
        expectInvalid { annotationEdit("", (0..ANNOTATION_TAG_COUNT).map { "$it" }) }
        expectInvalid { emptyMap<String, BookshelfAnnotation>().withAnnotation(" ", BookshelfAnnotation("note")) }
    }

    @Test
    fun batchChangesOnlyRequestedTagsAndPreservesNotes() {
        val original =
            mapOf(
                "comic:uuid:a" to BookshelfAnnotation("secret", listOf("Fantasy")),
                "comic:uuid:b" to BookshelfAnnotation("other", listOf("History")),
                "comic:uuid:c" to BookshelfAnnotation("untouched", listOf("Sci Fi")),
            )
        val added =
            original.withAnnotationTags(
                setOf("comic:uuid:a", "comic:uuid:b", "comic:uuid:d"),
                listOf("fantasy", "New"),
                AnnotationTagAction.ADD,
            )
        assertEquals(BookshelfAnnotation("secret", listOf("Fantasy", "New")), added["comic:uuid:a"])
        assertEquals(BookshelfAnnotation("other", listOf("History", "fantasy", "New")), added["comic:uuid:b"])
        assertEquals(original["comic:uuid:c"], added["comic:uuid:c"])
        val removed =
            added.withAnnotationTags(
                setOf("comic:uuid:a", "comic:uuid:d"),
                listOf("NEW", "FANTASY"),
                AnnotationTagAction.REMOVE,
            )
        assertEquals(BookshelfAnnotation("secret"), removed["comic:uuid:a"])
        assertFalse(removed.containsKey("comic:uuid:d"))
        assertEquals(added["comic:uuid:b"], removed["comic:uuid:b"])
        assertEquals(original["comic:uuid:c"], removed["comic:uuid:c"])
    }

    @Test
    fun batchOverflowRejectsEntireOperation() {
        val original =
            mapOf(
                "comic:uuid:a" to BookshelfAnnotation("note", (0 until ANNOTATION_TAG_COUNT).map { "$it" }),
            )
        expectInvalid {
            original.withAnnotationTags(
                setOf("comic:uuid:new", "comic:uuid:a"),
                listOf("extra"),
                AnnotationTagAction.ADD,
            )
        }
        assertEquals(1, original.size)
        assertEquals(ANNOTATION_TAG_COUNT, original.getValue("comic:uuid:a").tags.size)
    }

    @Test
    fun malformedStoredDataIsRejected() {
        assertEquals(emptyMap<String, BookshelfAnnotation>(), decodeBookshelfAnnotations(null))
        expectInvalid { decodeBookshelfAnnotations("not json") }
        expectInvalid { decodeBookshelfAnnotations("""{"comic:uuid:book":{"note":"","tags":[]}}""") }
        expectInvalid { decodeBookshelfAnnotations("""{"comic:uuid:book":{"note":"ok","tags":["a","A"]}}""") }
        expectInvalid { decodeBookshelfAnnotations("""{" ":{"note":"ok","tags":[]}}""") }
    }

    @Test
    fun roundTripPreservesNotesTagsAndBookIdentity() {
        val records =
            mapOf(
                "comic:uuid:one" to annotationEdit("private note", listOf("Sci Fi", "Drama")),
                "novel:uuid:one" to annotationEdit("another note", listOf("History")),
            )
        assertEquals(records, decodeBookshelfAnnotations(encodeBookshelfAnnotations(records)))
        assertEquals(
            emptyMap<String, BookshelfAnnotation>(),
            decodeBookshelfAnnotations(encodeBookshelfAnnotations(emptyMap())),
        )
    }

    @Test
    fun tagOptionsDeduplicateAcrossBooksAndSort() {
        val records =
            mapOf(
                "comic:uuid:one" to annotationEdit("", listOf("Sci Fi", "Drama")),
                "novel:uuid:one" to annotationEdit("", listOf("sci fi", "History")),
            )
        assertEquals(listOf("Drama", "History", "Sci Fi"), records.annotationTagOptions())
    }

    @Test
    fun filtersLoadedItemsByStableKeyAndNormalizedTag() {
        val comic = MangaAdapterBean(mUuid = "a", mIsComic = true)
        val novel = MangaAdapterBean(mUuid = "a", mIsComic = false)
        val key = requireNotNull(bookshelfLocalKey(comic))
        val records = mapOf(key to BookshelfAnnotation("private", listOf("Sci Fi")))
        val items = listOf(novel, comic)
        assertEquals(items, filterBookshelfAnnotationTag(items, records, null))
        assertEquals(listOf(comic), filterBookshelfAnnotationTag(items, records, " sci   fi "))
        assertTrue(filterBookshelfAnnotationTag(items, records, "missing").isEmpty())
    }

    @Test
    fun groupedTagSelectionChangesOnlyMatchingLoadedBooks() {
        val comic = MangaAdapterBean(mUuid = "same", mIsComic = true)
        val novel = MangaAdapterBean(mUuid = "same", mIsComic = false)
        val other = MangaAdapterBean(mUuid = "other", mIsComic = true)
        val outside = MangaAdapterBean(mUuid = "outside", mIsComic = true)
        val comicKey = requireNotNull(bookshelfLocalKey(comic))
        val novelKey = requireNotNull(bookshelfLocalKey(novel))
        val otherKey = requireNotNull(bookshelfLocalKey(other))
        val outsideKey = requireNotNull(bookshelfLocalKey(outside))
        val groups = BookshelfGroups(assignments = mapOf(comicKey to "g", novelKey to "g", otherKey to "g"))
        val records =
            mapOf(
                comicKey to BookshelfAnnotation("comic note", listOf("Drama")),
                novelKey to BookshelfAnnotation("novel note", listOf("History")),
                otherKey to BookshelfAnnotation("other note", listOf("History")),
                outsideKey to BookshelfAnnotation("outside note", listOf("Drama")),
            )
        val loaded = listOf(other, outside, comic, novel)
        val grouped = loaded.filter { matchesBookshelfGroup(bookshelfLocalKey(it), BookshelfGroupSelection.Group("g"), groups) }
        val matching = filterBookshelfAnnotationTag(grouped, records, "drama")
        assertEquals(listOf(comic), matching)
        val keys = bookshelfSelectionKeys(matching, ::bookshelfLocalKey)
        val selected = BookshelfSelectionState().selectAll(keys)
        val updated = records.withAnnotationTags(selected.keys, listOf("New"), AnnotationTagAction.ADD)
        assertEquals(records[novelKey], updated[novelKey])
        assertEquals(records[otherKey], updated[otherKey])
        assertEquals(records[outsideKey], updated[outsideKey])
        assertEquals(listOf("Drama", "New"), updated[comicKey]?.tags)
        assertEquals(listOf(other, comic, novel), grouped)
    }

    private fun expectInvalid(block: () -> Unit) {
        try {
            block()
            fail("Expected invalid input")
        } catch (_: IllegalArgumentException) {
            // 无效数据必须拒绝，避免覆盖原记录。
        }
    }
}
