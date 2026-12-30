package com.crow.mangax.ui.compose

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadingSkeletonRulesTest {
    @Test
    fun onlyInitialLoadingShowsSkeleton() {
        assertTrue(shouldShowLoadingSkeleton(hasContent = false, loading = true, failed = false))
        assertFalse(shouldShowLoadingSkeleton(hasContent = true, loading = true, failed = false))
        assertFalse(shouldShowLoadingSkeleton(hasContent = false, loading = false, failed = false))
        assertFalse(shouldShowLoadingSkeleton(hasContent = false, loading = true, failed = true))
    }
}
