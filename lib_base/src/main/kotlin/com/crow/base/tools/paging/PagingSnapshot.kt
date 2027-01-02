package com.crow.base.tools.paging

import androidx.paging.ItemSnapshotList
import androidx.paging.LoadState
import androidx.paging.LoadStates

/** 尾部按需追加时可能没有占位，只有两端都到底才是完整列表。 */
fun ItemSnapshotList<*>.isFullyLoaded(states: LoadStates): Boolean =
    placeholdersBefore == 0 && placeholdersAfter == 0 &&
        states.refresh is LoadState.NotLoading &&
        states.prepend.endOfPaginationReached && states.append.endOfPaginationReached

/** 服务端排序字段仅以负号区分降序，字段不同不可反转复用。 */
fun String.isOppositeOrderOf(other: String): Boolean =
    isNotEmpty() && other.isNotEmpty() &&
        startsWith('-') != other.startsWith('-') &&
        removePrefix("-") == other.removePrefix("-")
