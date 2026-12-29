package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.crow.base.R as baseR
import com.crow.module_book.R as bookR

internal enum class NovelBodySearchScope {
    Chapters,
    Body,
}

/** 紧凑的搜索范围切换，复用主题色区分选中项并适配深浅色与大字号。 */
@Composable
internal fun NovelBodySearchScopeToggle(
    scope: NovelBodySearchScope,
    onScopeChange: (NovelBodySearchScope) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(dimensionResource(baseR.dimen.base_dp2_5))
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NovelBodySearchScopeItem(
            label = stringResource(bookR.string.book_body_search_scope_chapters),
            selected = scope == NovelBodySearchScope.Chapters,
            onClick = { onScopeChange(NovelBodySearchScope.Chapters) },
        )
        NovelBodySearchScopeItem(
            label = stringResource(bookR.string.book_body_search_scope_body),
            selected = scope == NovelBodySearchScope.Body,
            onClick = { onScopeChange(NovelBodySearchScope.Body) },
        )
    }
}

@Composable
private fun NovelBodySearchScopeItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10))
    Box(
        modifier =
            Modifier
                .clip(shape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp10),
                    vertical = dimensionResource(baseR.dimen.base_dp5),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 正文搜索结果区：按加载、空输入、搜索中、无结果与命中列表给出对应提示。 */
@Composable
internal fun NovelBodySearchContent(
    query: String,
    loading: Boolean,
    searching: Boolean,
    result: NovelBodySearchResult?,
    onHitClick: (NovelBodySearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hits = result?.hits.orEmpty()
    val truncated = result?.truncated == true
    when {
        loading -> {
            NovelBodySearchMessage(
                text = stringResource(bookR.string.book_body_search_loading),
                modifier = modifier,
            )
        }
        query.isBlank() -> {
            NovelBodySearchMessage(
                text = stringResource(bookR.string.book_body_search_empty_query),
                modifier = modifier,
            )
        }
        searching || result == null -> {
            NovelBodySearchMessage(
                text = stringResource(bookR.string.book_body_search_searching),
                modifier = modifier,
            )
        }
        hits.isEmpty() -> {
            NovelBodySearchMessage(
                text = stringResource(bookR.string.book_body_search_no_result),
                modifier = modifier,
            )
        }
        else -> {
            LazyColumn(
                modifier = modifier.fillMaxWidth(),
            ) {
                if (truncated) {
                    item(key = "truncated") {
                        Text(
                            text = stringResource(bookR.string.book_body_search_truncated, NOVEL_BODY_SEARCH_LIMIT),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = dimensionResource(baseR.dimen.base_dp15),
                                        vertical = dimensionResource(baseR.dimen.base_dp10),
                                    ),
                        )
                    }
                }
                items(
                    items = hits,
                    key = { hit -> "${hit.chapterIndex}:${hit.paragraphIndex}:${hit.charOffset}" },
                ) { hit ->
                    NovelBodySearchHitRow(hit = hit, onClick = { onHitClick(hit) })
                }
            }
        }
    }
}

@Composable
private fun NovelBodySearchMessage(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp15),
                    vertical = dimensionResource(baseR.dimen.base_dp15),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun NovelBodySearchHitRow(
    hit: NovelBodySearchHit,
    onClick: () -> Unit,
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightBackground = highlightColor.copy(alpha = 0.12f)
    val highlighted =
        remember(hit, highlightColor, highlightBackground) {
            buildBodyHitText(hit, highlightColor, highlightBackground)
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(
                    horizontal = dimensionResource(baseR.dimen.base_dp15),
                    vertical = dimensionResource(baseR.dimen.base_dp10),
                ),
    ) {
        Text(
            text = hit.chapterName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(dimensionResource(baseR.dimen.base_dp4)))
        Text(
            text = highlighted,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun buildBodyHitText(
    hit: NovelBodySearchHit,
    highlightColor: Color,
    highlightBackground: Color,
): AnnotatedString {
    val start = hit.highlightStart.coerceIn(0, hit.snippet.length)
    val end = (hit.highlightStart + hit.highlightLength).coerceIn(start, hit.snippet.length)
    return buildAnnotatedString {
        append(hit.snippet.substring(0, start))
        if (end > start) {
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    background = highlightBackground,
                    fontWeight = FontWeight.Bold,
                ),
            ) {
                append(hit.snippet.substring(start, end))
            }
        }
        append(hit.snippet.substring(end))
    }
}
