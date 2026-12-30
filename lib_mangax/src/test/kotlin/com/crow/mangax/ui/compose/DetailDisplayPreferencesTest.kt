package com.crow.mangax.ui.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val COMIC_GRID_KEY = "detail_display_comic_grid"
private const val NOVEL_DESCENDING_KEY = "detail_display_novel_descending"
private const val NOVEL_GRID_KEY = "detail_display_novel_grid"
private const val ANIME_DESCENDING_KEY = "detail_display_anime_descending"
private const val ANIME_GRID_KEY = "detail_display_anime_grid"
private const val COMIC_LEGACY_KEY = "MangaXPreferencesConfig.mComicChapterReverse"

private data class BooleanWrite(
    val key: String,
    val value: Boolean,
)

private class FakeDetailPreferenceStore(
    initialValues: Map<String, Boolean> = emptyMap(),
    initialComicChapterReverse: Boolean = false,
) : DetailPreferenceStore {
    val values: MutableMap<String, Boolean> = initialValues.toMutableMap()

    // 避免属性生成的 getter 与接口方法同名而触发 JVM 签名冲突。
    var storedComicReverse: Boolean = initialComicChapterReverse
    val reads: MutableList<String> = mutableListOf()
    val writes: MutableList<BooleanWrite> = mutableListOf()

    override fun getBoolean(key: String): Boolean {
        reads += key
        return values[key] ?: false
    }

    override fun putBoolean(
        key: String,
        value: Boolean,
    ) {
        writes += BooleanWrite(key, value)
        values[key] = value
    }

    override fun getComicChapterReverse(): Boolean {
        reads += COMIC_LEGACY_KEY
        return storedComicReverse
    }

    override fun saveComicChapterReverse(value: Boolean) {
        writes += BooleanWrite(COMIC_LEGACY_KEY, value)
        storedComicReverse = value
    }
}

class DetailDisplayPreferencesTest {
    @Test
    fun defaultsAreAscendingAndListWithNoWritesUntilClicked() {
        val store = FakeDetailPreferenceStore()

        val state = DetailDisplayState(DetailKind.COMIC, store)

        assertFalse(state.descending)
        assertFalse(state.grid)
        assertEquals(listOf(COMIC_LEGACY_KEY, COMIC_GRID_KEY), store.reads)
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun legacyComicReverseValueIsLoadedAndComicSortOnlyWritesLegacyPreference() {
        val store = FakeDetailPreferenceStore(initialComicChapterReverse = true)

        val state = DetailDisplayState(DetailKind.COMIC, store)
        assertTrue(state.descending)
        assertFalse(state.grid)
        assertEquals(listOf(COMIC_LEGACY_KEY, COMIC_GRID_KEY), store.reads)
        assertTrue(store.writes.isEmpty())

        state.toggleSort()

        assertFalse(state.descending)
        assertEquals(listOf(BooleanWrite(COMIC_LEGACY_KEY, false)), store.writes)
        assertFalse(store.storedComicReverse)

        val reopened = DetailDisplayState(DetailKind.COMIC, store)
        assertFalse(reopened.descending)
        assertFalse(reopened.grid)
        assertEquals(listOf(BooleanWrite(COMIC_LEGACY_KEY, false)), store.writes)
    }

    @Test
    fun togglesPersistOnlyTargetKeyAndReopenRestoresValues() {
        val store = FakeDetailPreferenceStore()
        val state = DetailDisplayState(DetailKind.NOVEL, store)

        state.toggleSort()
        assertEquals(listOf(BooleanWrite(NOVEL_DESCENDING_KEY, true)), store.writes)
        assertTrue(state.descending)
        assertFalse(state.grid)

        state.toggleGrid()
        assertEquals(
            listOf(
                BooleanWrite(NOVEL_DESCENDING_KEY, true),
                BooleanWrite(NOVEL_GRID_KEY, true),
            ),
            store.writes,
        )
        assertTrue(state.grid)

        val reopened = DetailDisplayState(DetailKind.NOVEL, store)
        assertTrue(reopened.descending)
        assertTrue(reopened.grid)
        assertEquals(2, store.writes.size)
    }

    @Test
    fun togglingBackAndForthWritesEachTransition() {
        val store = FakeDetailPreferenceStore()
        val state = DetailDisplayState(DetailKind.ANIME, store)

        state.toggleSort()
        state.toggleSort()
        state.toggleGrid()
        state.toggleGrid()

        assertFalse(state.descending)
        assertFalse(state.grid)
        assertEquals(
            listOf(
                BooleanWrite(ANIME_DESCENDING_KEY, true),
                BooleanWrite(ANIME_DESCENDING_KEY, false),
                BooleanWrite(ANIME_GRID_KEY, true),
                BooleanWrite(ANIME_GRID_KEY, false),
            ),
            store.writes,
        )
        assertFalse(store.values.getValue(ANIME_DESCENDING_KEY))
        assertFalse(store.values.getValue(ANIME_GRID_KEY))
    }

    @Test
    fun kindsUseIndependentKeysAndDoNotAffectEachOther() {
        val store = FakeDetailPreferenceStore()
        val comic = DetailDisplayState(DetailKind.COMIC, store)
        val novel = DetailDisplayState(DetailKind.NOVEL, store)
        val anime = DetailDisplayState(DetailKind.ANIME, store)

        novel.toggleSort()
        novel.toggleGrid()
        assertTrue(novel.descending)
        assertTrue(novel.grid)
        assertFalse(comic.descending)
        assertFalse(comic.grid)
        assertFalse(anime.descending)
        assertFalse(anime.grid)

        anime.toggleSort()
        anime.toggleGrid()
        assertTrue(anime.descending)
        assertTrue(anime.grid)
        assertFalse(comic.descending)
        assertFalse(comic.grid)

        comic.toggleGrid()
        comic.toggleSort()
        assertTrue(comic.descending)
        assertTrue(comic.grid)
        assertEquals(
            listOf(
                BooleanWrite(NOVEL_DESCENDING_KEY, true),
                BooleanWrite(NOVEL_GRID_KEY, true),
                BooleanWrite(ANIME_DESCENDING_KEY, true),
                BooleanWrite(ANIME_GRID_KEY, true),
                BooleanWrite(COMIC_GRID_KEY, true),
                BooleanWrite(COMIC_LEGACY_KEY, true),
            ),
            store.writes,
        )

        val reopenedComic = DetailDisplayState(DetailKind.COMIC, store)
        val reopenedNovel = DetailDisplayState(DetailKind.NOVEL, store)
        val reopenedAnime = DetailDisplayState(DetailKind.ANIME, store)
        assertTrue(reopenedComic.descending)
        assertTrue(reopenedComic.grid)
        assertTrue(reopenedNovel.descending)
        assertTrue(reopenedNovel.grid)
        assertTrue(reopenedAnime.descending)
        assertTrue(reopenedAnime.grid)
        assertEquals(6, store.writes.size)
    }
}
