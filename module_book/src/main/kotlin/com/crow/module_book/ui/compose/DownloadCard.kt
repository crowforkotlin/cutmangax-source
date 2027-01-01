package com.crow.module_book.ui.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.crow.mangax.ui.compose.card.WorkGridCover
import com.crow.mangax.ui.compose.card.WorkGridLabels
import com.crow.mangax.ui.compose.card.WorkListCard
import com.crow.mangax.ui.compose.card.workGridCoverMaxWidth
import com.crow.module_book.R

/** 下载封面来自本地缓存路径，缺失时由共用封面显示占位。 */
data class DownloadCardUiState(
    val title: String = "",
    val subtitle: String? = null,
    val cover: String? = null,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DownloadCard(
    state: DownloadCardUiState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    grid: Boolean = true,
) {
    val deleteLabel = stringResource(R.string.book_download_delete)
    if (!grid) {
        WorkListCard(
            title = state.title,
            cover = state.cover.orEmpty(),
            details = listOfNotNull(state.subtitle),
            onClick = onClick,
            modifier = modifier,
            onLongClick = onLongClick,
            onLongClickLabel = deleteLabel,
            allowOriginal = false,
        )
        return
    }
    Column(
        modifier =
            Modifier
                .wrapContentWidth()
                .widthIn(
                    max = workGridCoverMaxWidth(),
                ).then(modifier)
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = deleteLabel),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WorkGridCover(
            title = state.title,
            cover = state.cover.orEmpty(),
            subtitle = state.subtitle.orEmpty(),
            allowOriginal = false,
        )
        WorkGridLabels(title = state.title, subtitle = state.subtitle.orEmpty())
    }
}
