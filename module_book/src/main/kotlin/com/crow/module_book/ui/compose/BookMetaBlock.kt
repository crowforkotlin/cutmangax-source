package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.crow.mangax.ui.compose.resourceTextSize
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 详情页封面右侧的元信息块。
 *
 * 这 5 行原先在漫画 / 小说两份布局里各写 5 个 TextView，颜色原先由 `applyInfoTextColors()`（已随顶栏迁移删除）
 * 逐个 `setTextColor`，字号取 screenMatch 生成的 `base_sp12_5`，两页各维护一份。
 * 收敛到这里之后只有一份渲染逻辑，颜色改从 [MaterialTheme] 取：换主题色时 Compose
 * 会直接重组，不需要 recreate，也不会出现两页颜色不一致。
 */
data class BookMetaState(
    /** 形如「状态：连载中」，文案由调用方拼好，这里只负责显示 */
    val status: String = "",
    val authors: List<BookAuthor> = emptyList(),
    val hot: String = "",
    val update: String = "",
    val chapter: String = "",
)

val LocalBookAuthorClick = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

@Composable
fun BookMetaBlock(state: BookMetaState) {
    // 旧布局给这几行加了 textIsSelectable，长按可复制；Compose 里要用 SelectionContainer 才有同样能力
    SelectionContainer {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
        ) {
            if (state.status.isNotBlank()) MetaLine(state.status)
            if (state.authors.isNotEmpty()) AuthorMetaLine(state.authors)
            listOf(state.hot, state.update, state.chapter)
                .filter { it.isNotBlank() }
                .forEach { MetaLine(it) }
        }
    }
}

@Composable
private fun MetaLine(text: String) {
    Text(
        text = text,
        fontSize = resourceTextSize(baseR.dimen.base_sp12_5),
        fontWeight = FontWeight.Bold,
        // 中级强调色：作者 / 热度 / 更新这类"读一眼即可"的信息不该抢书名的主色
        color = MaterialTheme.colorScheme.secondary,
    )
}

@Composable
private fun AuthorMetaLine(authors: List<BookAuthor>) {
    val onAuthorClick = LocalBookAuthorClick.current
    val prefix = stringResource(R.string.book_author, "")
    val linkColor = MaterialTheme.colorScheme.primary.textOn(MangaXThemeDefaults.pageBackground)
    val linkBackground = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val linkStyle = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
    val interactionStyle = linkStyle.copy(background = linkBackground)
    val styles =
        TextLinkStyles(
            style = linkStyle,
            focusedStyle = interactionStyle,
            hoveredStyle = interactionStyle,
            pressedStyle = interactionStyle,
        )
    val text =
        buildAnnotatedString {
            append(prefix)
            authors.forEachIndexed { index, author ->
                if (index > 0) append(", ")
                val path = author.pathWord
                if (path != null && onAuthorClick != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "author-$index",
                            styles = styles,
                            linkInteractionListener = { onAuthorClick(author.name, path) },
                        ),
                    ) { append(author.name) }
                } else {
                    append(author.name)
                }
            }
        }
    Text(
        text = text,
        fontSize = resourceTextSize(baseR.dimen.base_sp12_5),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary,
    )
}
