package com.crow.module_home.ui.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationLoadPolicyTest {
    @Test
    fun automaticLoadingStopsAfterFailureOrExhaustion() {
        assertTrue(canLoadRecommendation(loading = false, exhausted = false, failed = false))
        assertFalse(canLoadRecommendation(loading = true, exhausted = false, failed = false))
        assertFalse(canLoadRecommendation(loading = false, exhausted = true, failed = false))
        assertFalse(canLoadRecommendation(loading = false, exhausted = false, failed = true))
    }

    @Test
    fun explicitRetryRequiresFailureAndNoActiveRequest() {
        assertTrue(canRetryRecommendation(loading = false, failed = true))
        assertFalse(canRetryRecommendation(loading = true, failed = true))
        assertFalse(canRetryRecommendation(loading = false, failed = false))
    }
}
