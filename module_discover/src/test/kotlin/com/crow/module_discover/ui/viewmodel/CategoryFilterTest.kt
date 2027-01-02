package com.crow.module_discover.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryFilterTest {
    @Test
    fun authorAndThemeHaveSeparatePagingKeys() {
        val author = CategoryFilter(false, "", "-popular", author = "a|b")
        assertNotEquals(author, CategoryFilter(false, "a|b", "-popular"))
        assertNotEquals(author, author.copy(ordering = "popular"))
        assertNotEquals(author, author.copy(novel = true))
        assertNotEquals(author, author.copy(region = "region"))
        assertEquals(CategoryFilter(false, "", "-popular"), CategoryFilter(false, "", "-popular", author = ""))
    }

    @Test
    fun authorRouteEncodesEachArgumentAndRejectsMissingIds() {
        assertNull(authorCategoryRoute("category/comic", "name", " "))
        assertNull(authorCategoryRoute("category/comic", "", "id"))
        assertEquals(
            "category/comic?theme=&title=A%20%26%20B&author=x%2Fy%2B%23%3F",
            authorCategoryRoute("category/comic", "A & B", "x/y+#?"),
        )
    }
}
