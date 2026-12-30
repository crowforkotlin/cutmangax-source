package com.crow.module_book.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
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
    val author: String = "",
    val hot: String = "",
    val update: String = "",
    val chapter: String = "",
)

@Composable
fun BookMetaBlock(state: BookMetaState) {
    // 旧布局给这几行加了 textIsSelectable，长按可复制；Compose 里要用 SelectionContainer 才有同样能力
    SelectionContainer {
        Column(
            modifier = Modifier.fillMaxWidth(),
            // 行距沿用旧布局的 marginTop = base_dp10
            verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
        ) {
            MetaLine(state.status)
            MetaLine(state.author, maxLines = 2)
            MetaLine(state.hot)
            MetaLine(state.update)
            MetaLine(state.chapter, maxLines = 2)
        }
    }
}

@Composable
private fun MetaLine(
    text: String,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        fontSize = screenMatchedSp(baseR.dimen.base_sp12_5),
        fontWeight = FontWeight.Bold,
        // 中级强调色：作者 / 热度 / 更新这类"读一眼即可"的信息不该抢书名的主色
        color = MaterialTheme.colorScheme.secondary,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算回 Compose 的 sp。
 *
 * screenMatch 会按屏幕宽度生成 `values-swXXXdp`：同一份 `base_sp12_5` 在 411dp 宽的手机上
 * 实际是 14.3sp。这里直接写 `12.5.sp` 会比旁边仍是 XML 的简介（base_sp12）小一圈，
 * 所以读资源再按当前 density 反算，保证与未迁移的控件同尺寸。
 */
@Composable
private fun screenMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    // toSp() 按当前 density 与 fontScale 反算，等价于 XML 侧 sp 的渲染尺寸
    return with(density) { px.toSp() }
}
