package com.crow.module_home.model.resp.homepage.results

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class PopularComicItemTest {
    @Test
    fun mapsAuthorsFromPopularResponse() {
        val item =
            Json.decodeFromString(
                PopularComicItem.serializer(),
                """{"name":"Work","path_word":"work","author":[{"name":"A","path_word":"a"},{"name":"B"}]}""",
            )
        assertEquals(listOf("A", "B"), item.toRecommendationComic().mAuthorResult.map { it.name })
        assertEquals(emptyList<AuthorResult>(), PopularComicItem().toRecommendationComic().mAuthorResult)
    }
}
