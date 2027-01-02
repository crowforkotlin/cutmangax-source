package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.paging.ItemSnapshotList
import androidx.paging.LoadState
import com.crow.mangax.R
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import kotlinx.coroutines.delay

/** 切换排序时最多暂存一份已呈现的快照，不持有旧请求或分页作用域。 */
public class BrowseGridRows<T : Any> internal constructor(
    internal val snapshot: ItemSnapshotList<T>,
    internal val reverse: Boolean,
    internal val retained: LoadState? = null,
) {
    public val size: Int get() = snapshot.size
    public val waiting: Boolean get() = retained is LoadState.Loading
    public val failed: Boolean get() = retained is LoadState.Error

    private fun sourceIndex(index: Int): Int = if (reverse) snapshot.lastIndex - index else index

    public fun keys(key: (T) -> Any): (Int) -> Any = { index -> snapshot[sourceIndex(index)]?.let(key) ?: "browse-placeholder-$index" }

    /** 旧快照只提供展示，不能用旧下标预取新查询的数据。 */
    public fun read(
        index: Int,
        current: ItemSnapshotList<T>,
        load: (Int) -> T?,
    ): T? {
        val source = sourceIndex(index)
        return if (retained != null || current !== snapshot) snapshot[source] else load(source)
    }
}

internal fun <T : Any> browseGridRows(
    previous: BrowseGridRows<T>?,
    snapshot: ItemSnapshotList<T>,
    refresh: LoadState,
    reverse: Boolean?,
): BrowseGridRows<T> {
    if (snapshot.isEmpty() && refresh !is LoadState.NotLoading && previous != null && previous.size > 0) {
        return if (previous.retained == refresh) previous else BrowseGridRows(previous.snapshot, previous.reverse, refresh)
    }
    // 新字段尚未创建分页源时，保持上帧方向，避免旧结果先翻回正序。
    val displayReverse = reverse ?: previous?.reverse ?: false
    if (previous != null && previous.snapshot === snapshot && previous.reverse == displayReverse && previous.retained == null) {
        return previous
    }
    return BrowseGridRows(snapshot, displayReverse)
}

private class LastBrowseGrid<T : Any> {
    var rows: BrowseGridRows<T>? = null
}

@Composable
public fun <T : Any> rememberBrowseGridRows(
    filterKey: Any?,
    snapshot: ItemSnapshotList<T>,
    refresh: LoadState,
    reverse: Boolean?,
    gridState: LazyGridState,
): BrowseGridRows<T> {
    // 切题材、地区或作者时绝不把上个筛选的作品误作当前结果。
    val last = remember(filterKey) { LastBrowseGrid<T>() }
    val rows = browseGridRows(last.rows, snapshot, refresh, reverse)
    SideEffect {
        if (last.rows?.retained != null && rows.retained == null && rows.size > 0) gridState.retainVisiblePosition()
        last.rows = rows
    }
    return rows
}

@Composable
public fun BrowseGridContainer(
    waiting: Boolean,
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content()
            if (waiting) {
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(180)
                    visible = true
                }
                if (visible) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        if (onRetry != null) {
            BrowseInlineError(onRetry, message = stringResource(R.string.mangax_sort_failed))
        }
    }
}
