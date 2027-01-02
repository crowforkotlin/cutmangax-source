package com.crow.module_home.ui.compose

import androidx.paging.LoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRoutePolicyTest {
    private val request = SearchRequest(account = "a", tab = 0, keyword = "k", filter = "name")

    @Test
    fun onlyANewSearchResetsTheViewport() {
        assertTrue(request.startsNewSearch(null))
        assertTrue(request.startsNewSearch(request.copy(account = "b")))
        assertTrue(request.startsNewSearch(request.copy(tab = 1)))
        assertTrue(request.startsNewSearch(request.copy(keyword = "different")))
        assertFalse(request.startsNewSearch(request.copy(filter = "author")))
        assertFalse(request.startsNewSearch(request))
    }

    @Test
    fun sameRequestUsesRefreshWhenIdle() {
        val action =
            decideSearchSubmit(
                submitted = request,
                request = request.copy(),
                hasPagingItems = true,
                refreshLoading = false,
                refreshFailed = false,
            )
        assertEquals(SearchSubmitAction.Refresh, action)
    }

    @Test
    fun sameRequestIgnoresWhileRefreshing() {
        val action =
            decideSearchSubmit(
                submitted = request,
                request = request,
                hasPagingItems = true,
                refreshLoading = true,
                refreshFailed = false,
            )
        assertEquals(SearchSubmitAction.Ignore, action)
    }

    @Test
    fun sameRequestRetriesAfterRefreshFailure() {
        val action =
            decideSearchSubmit(
                submitted = request,
                request = request,
                hasPagingItems = true,
                refreshLoading = false,
                refreshFailed = true,
            )
        assertEquals(SearchSubmitAction.Retry, action)
    }

    @Test
    fun differentIdentityStartsNewStream() {
        val cases =
            listOf(
                request.copy(account = "b"),
                request.copy(tab = 1),
                request.copy(keyword = "other"),
                request.copy(filter = "author"),
            )
        cases.forEach { changed ->
            val action =
                decideSearchSubmit(
                    submitted = request,
                    request = changed,
                    hasPagingItems = true,
                    refreshLoading = false,
                    refreshFailed = false,
                )
            assertEquals(SearchSubmitAction.NewStream, action)
        }
    }

    @Test
    fun missingSubmittedOrPagingItemsStartsNewStream() {
        assertEquals(
            SearchSubmitAction.NewStream,
            decideSearchSubmit(
                submitted = null,
                request = request,
                hasPagingItems = true,
                refreshLoading = false,
                refreshFailed = false,
            ),
        )
        assertEquals(
            SearchSubmitAction.NewStream,
            decideSearchSubmit(
                submitted = request,
                request = request,
                hasPagingItems = false,
                refreshLoading = false,
                refreshFailed = false,
            ),
        )
    }

    @Test
    fun refreshErrorWithContentKeepsListAndShowsHint() {
        val state = resolveSearchPagingUiState(itemCount = 8, refreshLoading = false, refreshFailed = true)
        assertTrue(state.refreshErrorWithContent)
        assertFalse(state.firstError)
        assertFalse(state.firstLoading)
        assertFalse(state.refreshingWithContent)
    }

    @Test
    fun refreshLoadingWithContentShowsThinProgressWithoutHidingList() {
        val state = resolveSearchPagingUiState(itemCount = 8, refreshLoading = true, refreshFailed = false)
        assertTrue(state.refreshingWithContent)
        assertFalse(state.firstLoading)
        assertFalse(state.firstError)
        assertFalse(state.refreshErrorWithContent)
    }

    @Test
    fun firstScreenStatesOnlyApplyWithoutContent() {
        val loading = resolveSearchPagingUiState(itemCount = 0, refreshLoading = true, refreshFailed = false)
        assertTrue(loading.firstLoading)
        assertFalse(loading.refreshingWithContent)
        val failed = resolveSearchPagingUiState(itemCount = 0, refreshLoading = false, refreshFailed = true)
        assertTrue(failed.firstError)
        assertFalse(failed.refreshErrorWithContent)
    }

    @Test
    fun emptyResultRequiresFinishedRefreshAndEndOfPaginationWithoutItems() {
        val idle = LoadState.NotLoading(endOfPaginationReached = false)
        val endOfPagination = LoadState.NotLoading(endOfPaginationReached = true)
        val error = LoadState.Error(IllegalStateException())
        assertTrue(shouldShowEmptyResult(itemCount = 0, refresh = idle, append = endOfPagination))
        assertFalse(shouldShowEmptyResult(itemCount = 3, refresh = idle, append = endOfPagination))
        assertFalse(shouldShowEmptyResult(itemCount = 0, refresh = LoadState.Loading, append = endOfPagination))
        assertFalse(shouldShowEmptyResult(itemCount = 0, refresh = error, append = endOfPagination))
        assertFalse(shouldShowEmptyResult(itemCount = 0, refresh = idle, append = idle))
        assertFalse(shouldShowEmptyResult(itemCount = 0, refresh = idle, append = error))
    }

    @Test
    fun throttleComparesFullRequestIdentityIncludingAccount() {
        assertTrue(shouldThrottleSearch(request, request.copy(), lastSubmitAt = 1_000L, now = 1_800L))
        assertFalse(
            shouldThrottleSearch(
                lastSubmitted = request,
                request = request.copy(account = "b"),
                lastSubmitAt = 1_000L,
                now = 1_100L,
            ),
        )
        assertFalse(shouldThrottleSearch(request, request, lastSubmitAt = 1_000L, now = 1_801L))
    }
}
