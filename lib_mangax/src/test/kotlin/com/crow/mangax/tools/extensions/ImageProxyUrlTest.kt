package com.crow.mangax.tools.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageProxyUrlTest {
    @Test
    fun invalidAddressesReturnEmpty() {
        listOf("", " ", "/covers/a.jpg", "file:///a.jpg", "https://", "not a url").forEach {
            assertEquals("", imageUrlForProxy(it, "proxy.example"))
        }
    }

    @Test
    fun validAddressesKeepEncodedPathAndOmitQuery() {
        assertEquals(
            "https://proxy.example/images.example/images/a.jpg",
            imageUrlForProxy("https://images.example/images/a.jpg", "proxy.example"),
        )
        assertEquals(
            "http://proxy.example/images.example/a%20b/%E5%9B%BE.jpg",
            imageUrlForProxy("http://images.example:8080/a b/%E5%9B%BE.jpg?size=2#part", "proxy.example"),
        )
    }
}
