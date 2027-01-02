package com.crow.module_home.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.crow.mangax.ui.compose.card.WorkGridCover
import com.crow.mangax.ui.compose.card.WorkGridLabels
import com.crow.mangax.ui.compose.card.workGridCoverMaxWidth

/** 首页推荐封面保留代理图地址参数，布局与其他作品网格一致。 */
@Composable
fun PosterCover(
    title: String,
    cover: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    allowOriginal: Boolean = true,
    author: String = "",
) {
    Column(
        Modifier.wrapContentWidth().widthIn(max = workGridCoverMaxWidth()).then(modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WorkGridCover(title = title, cover = cover, subtitle = subtitle, allowOriginal = allowOriginal, author = author)
        WorkGridLabels(title = title, subtitle = subtitle, author = author)
    }
}
