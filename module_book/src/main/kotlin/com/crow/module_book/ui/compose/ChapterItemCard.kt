package com.crow.module_book.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 章节列表条目的显示内容。
 *
 * [isRead] 是"最近读到的这一话"，不是"读过"：原实现只在当前阅读进度那一行上标强调色，
 * 其余章节即使读过也不标记，这里保持同一语义。
 */
data class ChapterItemState(
    val name: String = "",
    val time: String = "",
    val isRead: Boolean = false,
    /** 本地磁盘存在可用缓存时在时间行尾显示「已缓存」标识，便于断网前确认离线可读章节 */
    val isCached: Boolean = false,
    /** 仅最后一项画下分隔线；其余靠上分隔线分隔，与旧布局一致 */
    val showBottomDivider: Boolean = false,
)

/**
 * 章节列表条目（Compose 版），对应原来的 `book_fragment_chapter_rv.xml`。
 *
 * 条目本身没有交互以外的状态：列表仍由 RecyclerView 承载，这里只负责一行的排版，
 * 所以字号与颜色都能直接从主题取，不必再在 ViewHolder 里逐个 setTextColor。
 */
@Composable
fun ChapterItemCard(
    state: ChapterItemState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 章节名可能是繁体：转换是 suspend 的（走 native 词典），只能放协程里做，
    // 组合期直接调用会把主线程卡在 JNI 上。
    var name by remember(state.name) { mutableStateOf(state.name) }
    LaunchedEffect(state.name) {
        name =
            if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(state.name)
            } else {
                state.name
            }
    }

    // 当前阅读进度那一行用强调色，其余用正文色；旧实现从主题属性里取这两个值，
    // 换成 Compose 后直接用配色方案，省掉一次 theme.resolveAttribute。
    val textColor = if (state.isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // 先 clickable 再加左右内边距：水波纹要铺满整行，而旧布局的 10dp 边距只让内容缩进
                .clickable(onClick = onClick)
                .padding(horizontal = dimensionResource(baseR.dimen.base_dp10)),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = name,
            fontSize = detailScreenMatchedSp(baseR.dimen.base_sp15),
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp10)),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = dimensionResource(baseR.dimen.base_dp2_5)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = state.time,
                fontSize = detailScreenMatchedSp(baseR.dimen.base_sp14),
                fontWeight = FontWeight.Bold,
                // 旧布局用 android:alpha="0.5" 把时间压暗一档，突出章节名
                color = textColor.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.isCached) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.book_download_cached),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }

        if (state.showBottomDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = dimensionResource(baseR.dimen.base_dp10)),
            )
        }
    }
}
