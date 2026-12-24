package com.crow.base.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class AppMessageTest {
    @Test
    fun networkFailuresUseSpecificHintsWithoutLeakingAddresses() {
        val host = "private.example"
        assertEquals(AppMessage.DNS(), UnknownHostException(host).networkHint())
        assertEquals(AppMessage.TIMEOUT(), SocketTimeoutException(host).networkHint())
        assertEquals(AppMessage.TLS(), SSLHandshakeException(host).networkHint())
        assertNull(IllegalStateException(host).networkHint())
    }
}
