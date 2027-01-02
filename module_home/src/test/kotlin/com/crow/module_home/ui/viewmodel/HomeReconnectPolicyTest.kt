package com.crow.module_home.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeReconnectPolicyTest {
    @Test
    fun retriesOnlyVisibleFailedEmptyHomeOnNewConnection() {
        fun retry(
            active: Boolean = true,
            content: Boolean = false,
            refreshing: Boolean = false,
            failed: Boolean = true,
            connection: Long? = 2,
            last: Long? = 1,
        ) = shouldRetryHomeOnConnection(active, content, refreshing, failed, connection, last)

        assertTrue(retry())
        assertTrue(retry(last = null))
        assertFalse(retry(active = false))
        assertFalse(retry(content = true))
        assertFalse(retry(refreshing = true))
        assertFalse(retry(failed = false))
        assertFalse(retry(connection = null))
        assertFalse(retry(connection = 1))
        assertFalse(retry(connection = 1, last = 2))
    }

    @Test
    fun connectionRestoredDuringRequestRetriesAfterFailureOnlyOnce() {
        assertFalse(shouldRetryHomeOnConnection(true, false, true, false, 2, 1))
        assertTrue(shouldRetryHomeOnConnection(true, false, false, true, 2, 1))
        assertFalse(shouldRetryHomeOnConnection(true, false, false, true, 2, 2))
    }
}
