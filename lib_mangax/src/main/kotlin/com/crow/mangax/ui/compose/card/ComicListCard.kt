package com.crow.mangax.ui.compose.card

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.crow.mangax.R as mangaR

/** 漫画、小说和番剧的网格与列表使用同一份封面数据。 */
public data class ComicCardUiState(
    val name: String = "",
    val hot: String = "",
    val time: String = "",
    val cover: String = "",
    val timeLabel: Int? = mangaR.string.mangax_update_time,
    val author: String = "",
    val categories: String = "",
)

@Composable
public fun ComicListCard(
    state: ComicCardUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    grid: Boolean = true,
) {
    if (!grid) {
        val hot = if (state.hot.isNotBlank()) stringResource(mangaR.string.mangax_hot) + " · " + state.hot else ""
        val time =
            if (state.time.isNotBlank() &&
                state.timeLabel != null
            ) {
                stringResource(state.timeLabel) + " · " + state.time
            } else {
                state.time
            }
        val author = if (state.author.isNotBlank()) stringResource(mangaR.string.mangax_author) + " · " + state.author else ""
        val categories =
            if (state.categories.isNotBlank()) {
                stringResource(
                    mangaR.string.mangax_categories,
                ) + " · " + state.categories
            } else {
                ""
            }
        val details = listOf(author, hot, time, categories).filter { it.isNotBlank() }
        WorkListCard(title = state.name, cover = state.cover, details = details, onClick = onClick, modifier = modifier)
        return
    }
    val subtitle = listOf(state.hot, state.time).filter { it.isNotBlank() }.joinToString(" · ")
    Column(
        Modifier
            .wrapContentWidth()
            .widthIn(
                max = workGridCoverMaxWidth(),
            ).then(modifier)
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WorkGridCover(title = state.name, cover = state.cover, subtitle = subtitle, author = state.author)
        WorkGridLabels(title = state.name, subtitle = subtitle, author = state.author)
    }
}
