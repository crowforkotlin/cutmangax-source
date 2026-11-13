package com.crow.module_book.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.crow.base.R as baseR

/**
 * 主题标签与简介的显示内容。
 *
 * 标签数量由服务端决定（可能一个都没有），所以用列表而不是几个固定字段：
 * 旧实现是在代码里 `ChipGroup.addView(Chip(...))` 一个个造，造的时候还要手工设字号和描边。
 */
data class BookDescState(
    val desc: String = "",
    val themes: List<String> = emptyList(),
)

/**
 * 详情页的简介块（Compose 版），对应原来的 `book_info_theme_chip` + `desc`。
 *
 * 主题标签原来是 Material ChipGroup，这里用 [FlowRow] 换行：ChipGroup 的换行是它自己的布局逻辑，
 * Compose 里没有对应控件，FlowRow 是同一套语义的最小替代。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookDescBlock(
    state: BookDescState,
    modifier: Modifier = Modifier,
    /** 详情页字号倍率，见 BookCoverCard 的同名参数 */
    fontScale: Float = 1f,
    /** 点标签：传标签显示名，由调用方决定跳分类页还是不做处理 */
    onThemeClick: ((String) -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        // 标签行与简介之间、标签行之间都是 5dp，沿用旧布局的 marginTop
        verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        if (state.themes.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
            ) {
                state.themes.forEach { theme ->
                        ThemeChip(
                            text = theme,
                            fontScale = fontScale,
                            onClick = onThemeClick?.let { click -> { click(theme) } },
                        )
                    }
            }
        }

        if (state.desc.isNotEmpty()) {
            // 旧布局给了 textIsSelectable，长按可复制简介；Compose 里要 SelectionContainer 才有同样能力
            SelectionContainer {
                Text(
                    text = state.desc,
                    fontSize = detailScreenMatchedSp(baseR.dimen.base_sp12),
                    fontWeight = FontWeight.Bold,
                    // 简介用正文默认色（跟随深浅主题的黑/白），不套主题强调色：
                    // 强调色是给书名和可点元素用的，简介跟上去会和书名抢主次
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 一个不可点的主题标签。
 *
 * 旧 Chip 的 `isClickable = false`，这里用 Box 画一个同样观感的圆角块：
 * Material3 的 AssistChip/SuggestionChip 都带点击语义与水波纹，反而不对。
 */
@Composable
private fun ThemeChip(text: String, fontScale: Float, onClick: (() -> Unit)? = null) {
    // 配色参照 Animeko 详情页的 OutlinedTag：透明底 + 1dp outline 描边 + onSurfaceVariant 文字，
    // 标签是"读一眼"的辅助信息，不该用填充色抢简介和书名的注意力
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = Modifier
            .clip(shape)
            // 传了 onClick 才可点：详情页的 tag 现在用来钻取到分类结果页
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .border(
                width = dimensionResource(baseR.dimen.base_dp1),
                color = MaterialTheme.colorScheme.outline,
                shape = shape,
            )
            .padding(
                horizontal = dimensionResource(baseR.dimen.base_dp10),
                vertical = dimensionResource(baseR.dimen.base_dp5),
            ),
    ) {
        Text(
            text = text,
            fontSize = detailScreenMatchedSp(baseR.dimen.base_sp12_5),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
