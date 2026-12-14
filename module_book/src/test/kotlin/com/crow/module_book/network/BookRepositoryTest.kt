package com.crow.module_book.network

import org.junit.Assert.assertEquals
import org.junit.Test

class BookRepositoryTest {
    @Test
    fun backgroundFetchPreservesRoutingWithoutModifyingReaderHeaders() {
        val reader = mapOf("Authorization" to "test", "authorization" to "test", "region" to "1")
        assertEquals(mapOf("region" to "1"), backgroundHeaders(reader))
        assertEquals(3, reader.size)
    }
}
