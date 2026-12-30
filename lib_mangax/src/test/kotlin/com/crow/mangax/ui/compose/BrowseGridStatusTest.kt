package com.crow.mangax.ui.compose

import androidx.paging.LoadState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseGridStatusTest {
    @Test
    fun successfulEmptyRefreshShowsEmptyState() {
        assertTrue(isBrowseGridEmpty(LoadState.NotLoading(endOfPaginationReached = false), false, false))
        assertTrue(isBrowseGridEmpty(LoadState.NotLoading(endOfPaginationReached = true), false, false))
    }

    @Test
    fun explicitLoadingOverridesSuccessfulEmptyRefresh() {
        assertFalse(isBrowseGridEmpty(LoadState.NotLoading(false), loading = true, failed = false))
    }

    @Test
    fun explicitFailureOverridesSuccessfulEmptyRefresh() {
        assertFalse(isBrowseGridEmpty(LoadState.NotLoading(false), loading = false, failed = true))
    }

    @Test
    fun loadingAndErrorRefreshNeverResolveToEmpty() {
        assertFalse(isBrowseGridEmpty(LoadState.Loading, loading = false, failed = false))
        assertFalse(
            isBrowseGridEmpty(
                LoadState.Error(IllegalStateException("不应展示异常原文")),
                loading = false,
                failed = false,
            ),
        )
    }

    @Test
    fun unbuiltPagerNeverResolvesToEmpty() {
        assertFalse(isBrowseGridEmpty(refresh = null, loading = false, failed = false))
        assertFalse(isBrowseGridEmpty(refresh = null, loading = true, failed = false))
        assertFalse(isBrowseGridEmpty(refresh = null, loading = false, failed = true))
    }
}
