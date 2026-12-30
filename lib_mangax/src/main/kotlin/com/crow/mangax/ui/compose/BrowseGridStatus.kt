package com.crow.mangax.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import com.crow.base.application.networkHint
import com.crow.mangax.R

/**
 * 仅成功刷新且没有显式加载或失败标记时进入空结果，避免优先级被空态覆盖。
 */
internal fun isBrowseGridEmpty(
    refresh: LoadState?,
    loading: Boolean,
    failed: Boolean,
): Boolean = !loading && !failed && refresh is LoadState.NotLoading

/**
 * 整行展示刷新状态；优先级为加载、失败、分页器未建默认加载、成功空结果。
 */
@Composable
public fun BrowseGridStatus(
    refresh: LoadState?,
    loading: Boolean = false,
    failed: Boolean = false,
    onRetry: () -> Unit,
) {
    when {
        // 加载优先级最高，可覆盖同时出现的失败标记或旧错误刷新态。
        loading || refresh is LoadState.Loading -> BrowseLoading()
        // 其次展示失败；显式失败没有异常对象时退回通用文案。
        failed || refresh is LoadState.Error ->
            BrowseMessage(
                icon = Icons.Outlined.Warning,
                message = browseErrorMessage((refresh as? LoadState.Error)?.error),
                onRetry = onRetry,
            )
        // 分页器尚未创建时按默认加载展示，避免闪现空结果。
        refresh == null -> BrowseLoading()
        // 到达此处仅剩成功空结果，因此不提供重试入口。
        isBrowseGridEmpty(refresh, loading, failed) ->
            BrowseMessage(
                icon = Icons.Outlined.Search,
                message = stringResource(R.string.mangax_no_result),
            )
    }
}

/**
 * 页脚只在追加加载或追加失败时占一个整行项，其余追加状态不插入内容。
 */
public fun LazyGridScope.browseGridFooter(
    append: LoadState,
    onRetry: () -> Unit,
) {
    if (append !is LoadState.Loading && append !is LoadState.Error) return
    item(span = { GridItemSpan(maxLineSpan) }) {
        if (append is LoadState.Loading) {
            BrowseLoading()
        } else if (append is LoadState.Error) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = browseErrorMessage(append.error),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                BrowsePageRetry(onRetry = onRetry)
            }
        }
    }
}

/**
 * 紧凑重试按钮供整行失败态与追加重试共用，并保留足够的触控高度。
 */
@Composable
public fun BrowsePageRetry(onRetry: () -> Unit) {
    TextButton(
        onClick = onRetry,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.mangax_retry),
            textAlign = TextAlign.Center,
        )
    }
}

/** 共用轻量加载图标，供状态项与分页流尚未建立时的整页占位复用，并附带读屏文案。 */
@Composable
public fun BrowseLoading() {
    val loadingText = stringResource(com.crow.base.R.string.base_ui_loading)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier =
                Modifier
                    .size(24.dp)
                    .semantics { contentDescription = loadingText },
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp,
        )
    }
}

@Composable
public fun BrowseMessage(
    icon: ImageVector,
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(4.dp))
            BrowsePageRetry(onRetry = onRetry)
        }
    }
}

// 复用已有网络提示，缺失时只显示通用文案，不暴露异常原文。
@Composable
private fun browseErrorMessage(error: Throwable?): String = error?.networkHint() ?: stringResource(R.string.mangax_loading_error)

/** 已有内容时在列表上方保留小型重试入口。 */
@Composable
public fun BrowseInlineError(
    onRetry: () -> Unit,
    message: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message ?: stringResource(R.string.mangax_loading_error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        BrowsePageRetry(onRetry)
    }
}
