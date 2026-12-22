package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 详情页顶栏：返回按钮 + 书名。
 *
 * 原来是一个 MaterialButton 加一个 TextView，两份布局各写一遍约束、字号、颜色，
 * 书名颜色还得在代码里 `setTextColor` 补一次。现在只有这一份排版，
 * 颜色直接取配色方案的主色，与"标题/可点元素用最高级强调色"的约定一致。
 */
@Composable
fun BookInfoTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            // 返回图标与搜索页统一：Material 的 ArrowBack，不再用旧的自绘资源
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription =
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_back),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp),
            )
        }
        // 书名原本 textIsSelectable，可复制；Compose 用 SelectionContainer 保留这个能力
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = dimensionResource(baseR.dimen.base_sp17).value.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 详情或目录加载失败时提供明确的重试入口。 */
@Composable
fun BookInfoErrorTips(
    text: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = dimensionResource(baseR.dimen.base_sp14).value.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(com.crow.module_book.R.string.book_download_retry))
            }
        }
    }
}
